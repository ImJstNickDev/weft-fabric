"""A real Minecraft client with all mods of its pack, without a screen and without a person.

It is made from an instance of PrismLauncher, which is only read: mods, settings and resource packs are copied, what the
player has done and seen is not. The picture is drawn by the processor on a display that exists only in memory (Xvfb), and
`hands.py` presses the keys. The client runs in the closed network of the test server.
"""
import json
import os
import pathlib
import re
import select
import shutil
import struct
import subprocess
import time
import zlib

from .rundir import clone
from .server import ServerProblem
from .settings import HOME

PRISM = pathlib.Path("~/.local/share/PrismLauncher").expanduser()
JAVA = HOME / "jdk/21"  # what the launcher uses for 1.21.10
NAME = "Tester"
WIDTH, HEIGHT = 1280, 720
DISPLAY = "1280x1024"  # without a window manager the window does not stand in the corner
COPIED = ("config", "configureddefaults", "defaultconfigs", "mods", "options.txt", "resourcepacks", "shaderpacks")

OPTIONS = {  # quick to draw, and no window that waits for a click
    "enableVsync": "false", "fullscreen": "false", "graphicsMode": "0", "guiScale": "2", "maxFps": "15", "onboardAccessibility": "false",
    "overrideHeight": str(HEIGHT), "overrideWidth": str(WIDTH), "pauseOnLostFocus": "false", "renderDistance": "4", "simulationDistance": "5",
    "skipMultiplayerWarning": "true", "tutorialStep": "none", "rawMouseInput": "false",  # with raw input the pointer does not go back to the middle
    "key_key.attack": "key.mouse.left", "key_key.use": "key.mouse.right", "key_key.forward": "key.keyboard.w", "key_key.left": "key.keyboard.a",
    "key_key.back": "key.keyboard.s", "key_key.right": "key.keyboard.d", "key_key.jump": "key.keyboard.space", "key_key.sneak": "key.keyboard.left.shift",
    "key_key.sprint": "key.keyboard.left.control", "key_key.drop": "key.keyboard.q", "key_key.inventory": "key.keyboard.e", "key_key.swapOffhand": "key.keyboard.f",
    **{f"key_key.hotbar.{number}": f"key.keyboard.{number}" for number in range(1, 10)},
}
CONFIGS = {  # the processor has to draw everything, and without a screen no window is ever in front
    "iris.properties": ("enableShaders=true", "enableShaders=false"),
    "voxy-config.json": ('"enabled": true', '"enabled": false'),
    "dynamic_fps.json": ("{", '{"enabled": false, '),
}


def make_folder(instance, folder):
    """Copies what the client needs."""
    source = PRISM / "instances" / instance / "minecraft"
    folder.mkdir()
    for name in COPIED:
        if (source / name).is_dir():
            # notes of the launcher next to the jars may belong to somebody else, and nobody needs them
            shutil.copytree(source / name, folder / name, ignore=lambda _, names: [n for n in names if n == ".index" or n.endswith((".disabled", ".backup"))], copy_function=clone)
        elif (source / name).exists():
            clone(source / name, folder / name)
    options = folder / "options.txt"
    lines = options.read_text().splitlines() if options.exists() else []
    lines = [line for line in lines if line.partition(":")[0] not in OPTIONS]
    options.write_text("\n".join([*lines, *(f"{key}:{value}" for key, value in OPTIONS.items())]) + "\n")
    for name, (normal, quick) in CONFIGS.items():
        file = folder / "config" / name
        if file.exists():
            file.write_text(file.read_text().replace(normal, quick, 1).replace(", }", "}"))
    (folder / "screen").mkdir()


def command(instance, port):
    """The class path and the arguments, as the launcher would put them together."""
    jars, assets = {}, None
    for component in json.loads((PRISM / "instances" / instance / "mmc-pack.json").read_text())["components"]:
        meta = json.loads((PRISM / "meta" / component["uid"] / f"{component['version']}.json").read_text())
        for library in [*meta.get("libraries", []), *([meta["mainJar"]] if "mainJar" in meta else [])]:
            group, name, version, *kind = library["name"].split(":")
            jar = PRISM / "libraries" / group.replace(".", "/") / name / version / "-".join([name, version, *kind])
            jar = jar.with_name(jar.name + ".jar")
            if for_linux(library) and jar.exists():
                jars[group, name, *kind] = str(jar)  # a later component brings the version that counts
        assets = meta.get("assetIndex", {}).get("id", assets)
    return ["-Xms1G", "-Xmx4G", "-XX:+UnlockDiagnosticVMOptions", "-XX:-UseBASE64Intrinsics", "-cp", ":".join(jars.values()),
            "net.fabricmc.loader.impl.launch.knot.KnotClient", "--username", NAME, "--version", "1.21.10", "--assetsDir", str(PRISM / "assets"), "--assetIndex", assets,
            "--uuid", "0" * 31 + "1", "--accessToken", "0", "--versionType", "release", "--quickPlayMultiplayer", f"127.0.0.1:{port}"]


def for_linux(library):
    allowed = not library.get("rules")
    for rule in library.get("rules", []):
        if rule.get("os", {}).get("name", "linux") == "linux":
            allowed = rule["action"] == "allow"
    return allowed


class RealClient:
    """Use as a context manager, with the process id of a running server."""

    def __init__(self, folder, instance, server, port, display):
        self.folder = folder
        self.log = folder / "client.log"
        make_folder(instance, folder)
        hands = pathlib.Path(__file__).with_name("hands.py")
        read_only = [JAVA, PRISM / "libraries", PRISM / "assets", display, hands]
        binds = [word for path in read_only for word in ("--ro-bind", str(path), str(path))]
        variables = {
            "PATH": "/usr/bin", "HOME": str(folder), "LANG": "C.UTF-8", "TZ": "UTC", "DISPLAY": ":9", "XDG_SESSION_TYPE": "x11", "ALSOFT_DRIVERS": "null",
            "LIBGL_ALWAYS_SOFTWARE": "1", "LP_NUM_THREADS": "2", "__GLX_VENDOR_LIBRARY_NAME": "mesa", "__EGL_VENDOR_LIBRARY_FILENAMES": "/usr/share/glvnd/egl_vendor.d/50_mesa.json"}
        self.command = [
            "nsenter", "--user", "--net", "--preserve-credentials", "--target", str(server),
            "bwrap", "--unshare-pid", "--unshare-ipc", "--unshare-uts", "--hostname", "testbox", "--die-with-parent",
            "--ro-bind", "/usr", "/usr", "--symlink", "usr/lib", "/lib", "--symlink", "usr/lib64", "/lib64", "--symlink", "usr/bin", "/bin", "--ro-bind", "/etc", "/etc",
            "--proc", "/proc", "--dev", "/dev", "--tmpfs", "/tmp", "--tmpfs", "/home", *binds, "--bind", str(folder), str(folder), "--chdir", str(folder),
            "--clearenv", *(word for name, value in variables.items() for word in ("--setenv", name, value)),
            "python3", "-I", str(hands), str(display), DISPLAY, str(JAVA / "bin/java"), *command(instance, port), "--gameDir", str(folder)]

    def __enter__(self):
        with self.log.open("wb") as log:
            self.process = subprocess.Popen(self.command, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log, text=True)
        return self

    def __exit__(self, kind, value, trace):
        self.process.kill()
        self.process.communicate()

    def do(self, *words, timeout=60):
        """One line for hands.py. Returns when it is done."""
        try:
            self.process.stdin.write(" ".join(map(str, words)) + "\n")
            self.process.stdin.flush()
        except OSError:
            raise ServerProblem(f"the client is gone\n{self.tail()}") from None
        ready, _, _ = select.select([self.process.stdout], [], [], timeout)
        if not ready or self.process.stdout.readline().strip() != "done":
            raise ServerProblem(f"the client does not answer to '{words}'\n{self.tail()}")

    def is_there(self):
        return self.process.poll() is None

    def text(self):
        return self.log.read_text(encoding="utf-8", errors="replace")

    def tail(self):
        return "\n".join(self.text().splitlines()[-12:])

    def picture(self, file):
        """Writes what is on the display as a PNG file."""
        data = (self.folder / "screen/Xvfb_screen0").read_bytes()
        header = struct.unpack(">25I", data[:100])
        width, height, line, start = header[4], header[5], header[12], header[0] + header[19] * 12
        rows = bytearray()
        for y in range(height):
            row = data[start + y * line:start + y * line + width * 4]
            pixels = bytearray(width * 3)
            pixels[0::3], pixels[1::3], pixels[2::3] = row[2::4], row[1::4], row[0::4]
            rows += b"\0" + pixels

        def chunk(name, content):
            return struct.pack(">I", len(content)) + name + content + struct.pack(">I", zlib.crc32(name + content))

        size = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
        file.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", size) + chunk(b"IDAT", zlib.compress(bytes(rows))) + chunk(b"IEND", b""))
