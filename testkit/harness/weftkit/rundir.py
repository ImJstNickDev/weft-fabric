"""Builds the folder one test server runs in. Every run gets a new folder, so no run can see what another one left."""
import datetime
import itertools
import os
import pathlib
import re
import subprocess
import zipfile

from .settings import ROOT, setting_path

# Never copied: large, tied to the real server, or full of recorded data.
SKIPPED_CONFIG = {"spark"}
PACK_FILES = ["libraries", "versions", "mods", "configureddefaults", "defaultconfigs", "server.jar", "minecraft-server.jar", "fabric-server-launcher.properties"]

SAFE_PROPERTIES = {
    "server-ip": "127.0.0.1", "server-port": "25599", "query.port": "25599", "rcon.port": "25598",
    "enable-query": "false", "enable-rcon": "false", "rcon.password": "", "management-server-enabled": "false", "management-server-secret": "",
    "online-mode": "false", "enforce-secure-profile": "false", "white-list": "false", "motd": "weft-fabric test",
    "level-name": "world", "level-seed": "1", "level-type": "minecraft\\:flat", "generate-structures": "false",
    "resource-pack": "", "resource-pack-sha1": "", "require-resource-pack": "false", "log-ips": "false",
    "max-tick-time": "-1", "pause-when-empty-seconds": "0", "sync-chunk-writes": "false",
}


def clone(source, target):
    """Copies a file or folder; instant and without extra space where the file system can share blocks."""
    subprocess.run(["cp", "-a", "--reflink=auto", str(source), str(target)], check=True)


def new_folder(label):
    runs = setting_path("runs")
    runs.mkdir(parents=True, exist_ok=True)
    stamp = datetime.datetime.now().strftime("%m%d-%H%M%S")
    for attempt in itertools.count():
        folder = runs / f"{stamp}-{label}{'' if attempt == 0 else f'-{attempt}'}"
        try:
            folder.mkdir()
            return folder
        except FileExistsError:
            continue


def edit_properties(path, changes):
    lines = path.read_text().splitlines() if path.exists() else []
    left = dict(changes)
    for index, line in enumerate(lines):
        key = line.partition("=")[0]
        if key in left:
            lines[index] = f"{key}={left.pop(key)}"
    path.write_text("\n".join([*lines, *(f"{key}={value}" for key, value in left.items())]) + "\n")


def overlay_zip():
    found = sorted((ROOT / "build/weft").glob("weft-fabric-*.zip"), key=os.path.getmtime)
    if not found:
        raise SystemExit("weft-fabric is not built yet: run ./gradlew weftOverlay")
    return found[-1]


def create(label, *, arm, world=None, extra_mods=(), without_mods=(), only_mods=None, properties=None):
    """Returns the new folder. `world` is a folder to copy, or None for an empty flat world.

    `without_mods` and `only_mods` are regular expressions matched against jar names.
    """
    pack = setting_path("pack")
    folder = new_folder(label)
    for name in PACK_FILES:
        if (pack / name).exists():
            clone(pack / name, folder / name)
    (folder / "config").mkdir()
    for entry in sorted((pack / "config").iterdir()):
        if entry.name not in SKIPPED_CONFIG:
            clone(entry, folder / "config" / entry.name)
    if (pack / "server.properties").exists():
        clone(pack / "server.properties", folder / "server.properties")
    edit_properties(folder / "server.properties", {**SAFE_PROPERTIES, **(properties or {})})
    (folder / "eula.txt").write_text("eula=true\n")

    for jar in sorted((folder / "mods").glob("*.jar")):
        keep = only_mods is None or any(re.search(rule, jar.name) for rule in only_mods)
        if not keep or any(re.search(rule, jar.name) for rule in without_mods):
            jar.unlink()
    for jar in (*extra_mods, *arm.mods):
        clone(jar, folder / "mods" / pathlib.Path(jar).name)

    if world is not None:
        if not (pathlib.Path(world) / "level.dat").exists():
            raise SystemExit(f"{world} is not the folder of a world")
        clone(world, folder / "world")
    if arm.overlay:
        with zipfile.ZipFile(arm.overlay_file or overlay_zip()) as archive:
            archive.extractall(folder)
        if world is not None:
            (folder / "config/weft-fabric").mkdir(exist_ok=True)
            for name in ("accepted-worlds.txt", "accepted-worlds-areas.txt"):
                (folder / "config/weft-fabric" / name).write_text("world\n")
    return folder
