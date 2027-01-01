"""Runs one Minecraft server without network access and talks to its console."""
import contextlib
import fcntl
import os
import pathlib
import re
import shutil
import signal
import subprocess
import threading
import time

from .settings import HOME, SETTINGS, setting_path

READY = re.compile(r"Done \([0-9.]+s\)! For help")


class ServerProblem(Exception):
    pass


def server_slot():
    """Waits until fewer than `parallel_servers` test servers run on this machine. Closing the file gives the place back."""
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
            return file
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


def free_gigabytes():
    kilobytes = re.search(r"^MemAvailable:\s+(\d+)", pathlib.Path("/proc/meminfo").read_text(), re.M).group(1)
    return int(kilobytes) / 1024 ** 2


def reason_to_stop():
    """Why no test may run on this machine now, or None. The guard protects whatever else the machine does."""
    if free_gigabytes() < SETTINGS["keep_free_gb"]:
        return f"less than {SETTINGS['keep_free_gb']} GB of memory left"
    if SETTINGS["guard"]:
        for last_try in (False, True):
            try:
                done = subprocess.run(SETTINGS["guard"], shell=True, stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=20)
                break
            except subprocess.TimeoutExpired:
                if last_try:
                    return "the guard command did not answer twice"
        if done.returncode:
            return (done.stdout + done.stderr).strip() or f"the guard command ended with {done.returncode}"
    return None


class Server:
    """Use as a context manager: the server is always gone when the block ends."""

    def __init__(self, folder, arm, *, flags=(), heap=None, jdk=None, read_only=()):
        self.folder = pathlib.Path(folder)
        self.arm = arm
        self.jdk = pathlib.Path(jdk or setting_path("jdk"))
        heap = heap or SETTINGS["heap"]
        java = [str(self.jdk / "bin/java"), f"-Xms{heap}", f"-Xmx{heap}", *arm.flags, *flags, "-jar", arm.jar, "nogui"]
        self.command = [*SETTINGS["prefix"], *sandbox_command(self.folder, self.jdk, read_only), *java]
        self.console = self.folder / "console.log"
        self.process = None
        self.stopped_because = None
        self.position = 0
        self._slot = None

    def __enter__(self):
        self._slot = server_slot()
        try:
            reason = reason_to_stop()
            if reason:
                raise ServerProblem(f"not started: {reason}")
            output = self.console.open("wb")
            self.process = subprocess.Popen(self.command, cwd=self.folder, stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT, start_new_session=True)
            output.close()
        except BaseException:
            self._slot.close()
            raise
        self.started = time.monotonic()
        threading.Thread(target=self._guard, daemon=True).start()
        return self

    def _guard(self):
        while self.process.poll() is None:
            reason = reason_to_stop()
            if reason:
                self.stopped_because = reason
                self.kill()
                break
            time.sleep(3)
        self._slot.close()  # another server can start while this one's results are read

    def __exit__(self, kind, value, trace):
        try:
            if self.process.poll() is None:
                with contextlib.suppress(ServerProblem, OSError):
                    self.stop(timeout=60 if kind is None else 20)
            if self.process.poll() is None:
                self.kill()
        finally:
            self._slot.close()

    def say(self, command):
        try:
            self.process.stdin.write(command.encode() + b"\n")
            self.process.stdin.flush()
        except OSError:
            raise ServerProblem(f"stopped the test: {self.stopped_because}" if self.stopped_because else f"the server is gone\n{self.tail()}") from None

    def text(self):
        return self.console.read_text(encoding="utf-8", errors="replace")

    def verified(self):
        """What the features in verify mode counted: a list of (feature, compared, different). Complete once the server has stopped."""
        return [(feature, int(compared), int(different)) for feature, compared, different in
                re.findall(r"^\[weft-fabric verify\] (\S+): (\d+) compared, (\d+) different$", self.text(), re.M)]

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
            if not alive and self.stopped_because:
                raise ServerProblem(f"stopped the test: {self.stopped_because}")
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

    def thread_seconds(self, name="Server thread"):
        """CPU time of one thread and the time it had to wait for a CPU. Other work on the machine hardly changes the first."""
        for task in pathlib.Path("/proc").glob("[0-9]*/task/*"):
            with contextlib.suppress(OSError):
                if (task / "comm").read_text().strip() == name and os.getsid(int(task.parts[2])) == self.process.pid:
                    used, waited = (task / "schedstat").read_text().split()[:2]
                    return int(used) / 1e9, int(waited) / 1e9
        raise ServerProblem(f"no thread '{name}'")

    def stop(self, timeout=120):
        """LuckPerms waits a minute for its own work if a player has joined right before."""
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
