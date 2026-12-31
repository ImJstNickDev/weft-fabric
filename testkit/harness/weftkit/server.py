"""Runs one Minecraft server without network access and talks to its console."""
import contextlib
import fcntl
import os
import pathlib
import re
import shutil
import signal
import subprocess
import time

from .settings import HOME, SETTINGS, setting_path

READY = re.compile(r"Done \([0-9.]+s\)! For help")


class ServerProblem(Exception):
    pass


@contextlib.contextmanager
def server_slot():
    """Waits until fewer than `parallel_servers` test servers run on this machine."""
    slots = HOME / "slots"
    slots.mkdir(parents=True, exist_ok=True)
    while True:
        for number in range(int(SETTINGS["parallel_servers"])):
            file = open(slots / str(number), "w")
            try:
                fcntl.flock(file, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                file.close()
                continue
            with file:
                yield number
            return
        time.sleep(0.5)


def sandbox_command(folder, jdk, extra_read_only=()):
    """The command in front of java: own network with nothing but loopback, and only the run folder is writable."""
    kind = SETTINGS["sandbox"]
    if kind == "auto":
        kind = "bwrap" if shutil.which("bwrap") else "unshare"
    if kind == "bwrap":
        command = ["bwrap", "--unshare-net", "--unshare-pid", "--unshare-ipc", "--unshare-uts", "--hostname", "testbox", "--die-with-parent",
                   "--ro-bind", "/usr", "/usr", "--symlink", "usr/lib", "/lib", "--symlink", "usr/lib64", "/lib64", "--symlink", "usr/bin", "/bin",
                   "--ro-bind", "/etc", "/etc", "--proc", "/proc", "--dev", "/dev", "--tmpfs", "/tmp", "--tmpfs", "/home", "--ro-bind", str(jdk), str(jdk)]
        for path in extra_read_only:
            command += ["--ro-bind", str(path), str(path)]
        return [*command, "--bind", str(folder), str(folder), "--chdir", str(folder), "--clearenv", "--setenv", "PATH", "/usr/bin",
                "--setenv", "HOME", str(folder), "--setenv", "LANG", "C.UTF-8", "--setenv", "TZ", "UTC"]
    if kind == "unshare":
        return ["unshare", "--user", "--map-root-user", "--net", "--kill-child", "sh", "-c", 'ip link set lo up && exec "$@"', "sh"]
    if kind == "none":
        return []
    raise SystemExit(f"unknown sandbox '{kind}'")


class Server:
    """Use as a context manager: the server is always gone when the block ends."""

    def __init__(self, folder, arm, *, flags=(), heap=None, jdk=None, read_only=()):
        self.folder = pathlib.Path(folder)
        self.arm = arm
        self.jdk = pathlib.Path(jdk or setting_path("jdk"))
        heap = heap or SETTINGS["heap"]
        java = [str(self.jdk / "bin/java"), f"-Xms{heap}", f"-Xmx{heap}", *arm.flags, *flags, "-jar", arm.jar, "nogui"]
        self.command = [*sandbox_command(self.folder, self.jdk, read_only), *java]
        self.console = self.folder / "console.log"
        self.process = None
        self.position = 0
        self._slot = None

    def __enter__(self):
        self._slot = server_slot()
        self._slot.__enter__()
        try:
            output = self.console.open("wb")
            self.process = subprocess.Popen(self.command, cwd=self.folder, stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT, start_new_session=True)
            output.close()
        except BaseException:
            self._slot.__exit__(None, None, None)
            raise
        self.started = time.monotonic()
        return self

    def __exit__(self, kind, value, trace):
        try:
            if self.process.poll() is None:
                with contextlib.suppress(ServerProblem, OSError):
                    self.stop(timeout=60 if kind is None else 20)
            if self.process.poll() is None:
                self.kill()
        finally:
            self._slot.__exit__(None, None, None)

    def say(self, command):
        self.process.stdin.write(command.encode() + b"\n")
        self.process.stdin.flush()

    def text(self):
        return self.console.read_text(encoding="utf-8", errors="replace")

    def wait_for(self, pattern, timeout, *, since=None):
        """Returns the match of the first new console line that fits. Fails at once if the server dies."""
        rule = re.compile(pattern) if isinstance(pattern, str) else pattern
        start = self.position if since is None else since
        deadline = time.monotonic() + timeout
        while True:
            alive = self.process.poll() is None
            with self.console.open("rb") as file:
                file.seek(start)
                new = file.read()
            complete = new[:new.rfind(b"\n") + 1].decode("utf-8", errors="replace")
            match = rule.search(complete)
            if match:
                self.position = start + len(complete[:match.end()].encode("utf-8", errors="replace"))
                return match
            if not alive:
                raise ServerProblem(f"the server ended with code {self.process.returncode} while waiting for '{rule.pattern}'\n{self.tail()}")
            if time.monotonic() > deadline:
                raise ServerProblem(f"no '{rule.pattern}' within {timeout} s\n{self.tail()}")
            time.sleep(0.1)

    def wait_ready(self, timeout=180):
        self.wait_for(READY, timeout)
        return time.monotonic() - self.started

    def ask(self, command, pattern, timeout=15):
        """Sends a console command and waits for its answer."""
        start = self.console.stat().st_size
        self.say(command)
        return self.wait_for(pattern, timeout, since=start)

    def sprint(self, ticks, timeout):
        """Runs ticks as fast as possible and returns the mean milliseconds per tick."""
        return float(self.ask(f"tick sprint {ticks}", r"Sprint completed with .* or ([0-9.]+) ms per tick", timeout).group(1))

    def stop(self, timeout=60):
        self.say("stop")
        try:
            self.process.wait(timeout)
        except subprocess.TimeoutExpired:
            raise ServerProblem(f"the server did not stop within {timeout} s") from None
        return self.process.returncode

    def kill(self):
        with contextlib.suppress(ProcessLookupError):
            os.killpg(self.process.pid, signal.SIGKILL)
        self.process.wait()

    def tail(self, lines=25):
        kept = [line for line in self.text().splitlines() if not re.match(r"^\s+(at |\.\.\. )", line)]
        return "\n".join(kept[-lines:])
