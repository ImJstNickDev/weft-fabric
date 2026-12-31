"""Where things are on this machine. Nothing here is specific to one server: private paths come from outside."""
import os
import pathlib
import tomllib

ROOT = pathlib.Path(__file__).resolve().parents[3]
HOME = pathlib.Path(os.environ.get("WEFT_FABRIC_HOME", "~/.local/share/weft-fabric")).expanduser()

DEFAULTS = {
    "pack": str(HOME / "serverpack"),  # a complete Fabric server folder without the world, never changed by tests
    "runs": str(HOME / "runs"),
    "results": str(HOME / "results"),
    "jdk": str(HOME / "jdk/24"),  # the Java version the real server uses
    "heap": "6G",
    "parallel_servers": 3,  # more would make the machine swap or distort measurements
    "sandbox": "auto",  # auto, bwrap, unshare or none
}


def load():
    values = dict(DEFAULTS)
    path = HOME / "testkit.toml"
    if path.exists():
        with path.open("rb") as file:
            values.update(tomllib.load(file))
    unknown = set(values) - set(DEFAULTS)
    if unknown:
        raise SystemExit(f"{path}: unknown settings {', '.join(sorted(unknown))}")
    return values


SETTINGS = load()


def setting_path(name):
    return pathlib.Path(SETTINGS[name]).expanduser()
