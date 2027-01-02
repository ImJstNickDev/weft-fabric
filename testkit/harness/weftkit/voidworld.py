"""An empty world of any shape. The game makes one empty chunk, and copies of it go wherever a test needs land."""
import json
import re
import struct
import time
import zlib

from . import nbt, probe, rundir
from .arms import ARMS
from .settings import HOME

TEMPLATE = HOME / "worlds/void-2"  # change the number when the recipe changes
FOLDERS = {"minecraft:overworld": "region", "minecraft:the_nether": "DIM-1/region", "minecraft:the_end": "DIM1/region"}
CARPET = "stackableShulkerBoxes true\n"  # what the server has in its carpet.conf
EMPTY = {"features": False, "lakes": False, "layers": [], "structure_overrides": []}
PROPERTIES = {
    "level-type": "minecraft\\:flat", "generate-structures": "false",
    "generator-settings": json.dumps({"biome": "minecraft:the_void", **EMPTY}),
}
OTHER_DIMENSIONS = {"the_nether": "minecraft:nether_wastes", "the_end": "minecraft:the_end"}
SECTOR = 4096
REGION = 32  # chunks per side
MINUTES = 10


def create(folder, chunks, saved=None, pack=None):
    """Makes a world at `folder` that has exactly these chunks: {dimension: [(x, z), ...]}. Needs a template, see `make_template`.

    `saved` is what the files say about some of them: {(dimension, x, z): {"starts": {...}, "References": {...}, "points": [...]}}, which
    are the structures that begin there, those that reach there, and the points of interest, all written as the game does it.

    `pack`: files of a data pack, as {path below "data": content}. The game switches a new pack on by itself.
    """
    saved = saved or {}
    rundir.clone(TEMPLATE, folder)
    (folder / "carpet.conf").write_text(CARPET)
    if pack:
        _write_pack(folder / "datapacks/machines", "for the machines", pack)
    for dimension, name in FOLDERS.items():
        region = folder / name
        empty = _read_chunk(region / "r.0.0.mca", 0, 0)
        for file in region.iterdir():
            file.unlink()
        regions = {}
        for x, z in sorted(set(chunks.get(dimension, ()))):
            regions.setdefault((x // REGION, z // REGION), []).append((x, z))
        for (x, z), members in regions.items():
            _write_region(region / f"r.{x}.{z}.mca", [(place, _moved(empty, *place, saved.get((dimension, *place), {}))) for place in members])
            points = [(place, _points(empty, saved[dimension, *place]["points"])) for place in members if "points" in saved.get((dimension, *place), {})]
            if points:
                _write_region(region.parent / f"poi/r.{x}.{z}.mca", points)


def make_template():
    """Lets stock Fabric generate an empty world with an empty Nether and End, once."""
    if TEMPLATE.exists():
        return
    arm = ARMS["S"]
    areas = [{"dimension": dimension, "from": [0, 0], "to": [0, 0], "margin": 0} for dimension in FOLDERS]
    folder = probe.create("void", arm, {"seed": 1, "ticks": 1, "generate": True, "areas": areas}, properties=PROPERTIES)
    generators = {name: {"type": "minecraft:flat", "settings": {"biome": biome, **EMPTY}} for name, biome in OTHER_DIMENSIONS.items()}
    dimensions = {f"minecraft/dimension/{name}.json": {"type": f"minecraft:{name}", "generator": generator} for name, generator in generators.items()}
    _write_pack(folder / "world/datapacks/void", "empty dimensions", dimensions)  # server.properties cannot change these two
    _enable_pack(folder / "server.properties", "file/void")
    with probe.server(folder, arm) as server:
        probe.wait(server, MINUTES * 60)
    probe.result(folder)
    TEMPLATE.parent.mkdir(exist_ok=True)
    rundir.clone(folder / "world", TEMPLATE)


def _write_pack(folder, description, files):
    """A data pack. Commands are text, everything else is JSON."""
    folder.mkdir(parents=True)
    (folder / "pack.mcmeta").write_text(json.dumps({"pack": {"description": description, "min_format": 88, "max_format": 88}}))
    for path, content in files.items():
        file = folder / "data" / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(content if isinstance(content, str) else json.dumps(content))


def _enable_pack(file, name):
    """Adds a data pack to those that a new world starts with."""
    others = re.search(r"^initial-enabled-packs=(.+)$", file.read_text(), re.M)
    rundir.edit_properties(file, {"initial-enabled-packs": f"{others[1] if others else 'vanilla'},{name}"})


def _read_chunk(file, x, z):
    """The data of one chunk without compression."""
    data = file.read_bytes()
    sector, = struct.unpack_from(">I", data, 4 * (x + z * REGION))
    start = (sector >> 8) * SECTOR
    length, kind = struct.unpack_from(">IB", data, start)
    if kind != 2:
        raise ValueError(f"{file} is not compressed with zlib")
    return zlib.decompress(data[start + 5:start + 4 + length])


def _moved(chunk, x, z, more):
    """An empty chunk says only in two numbers where it is. It can know structures that are not there, `more` has them."""
    for name in {"starts", "References"} & more.keys():
        empty = nbt.named(name, {})
        if chunk.count(empty) != 1:
            raise ValueError(f"{name} is there {chunk.count(empty)} times")
        chunk = chunk.replace(empty, nbt.named(name, more[name]))
    for name, value in ((b"xPos", x), (b"zPos", z)):
        chunk, found = re.subn(re.escape(b"\x03\x00\x04" + name) + b".{4}", lambda _: b"\x03\x00\x04" + name + struct.pack(">i", value), chunk, flags=re.DOTALL)
        if found != 1:
            raise ValueError(f"{name.decode()} is there {found} times")
    return zlib.compress(chunk, 1)


def _points(chunk, points):
    """The file entry for the points of interest of a chunk. The version is that of the game that made the empty chunk."""
    sections = {}
    for point in points:
        sections.setdefault(str(point["pos"][1] >> 4), {"Valid": True, "Records": []})["Records"].append(point)
    version, = struct.unpack(">i", re.search(re.escape(b"\x03\x00\x0bDataVersion") + b"(.{4})", chunk, re.DOTALL)[1])
    return zlib.compress(nbt.named("", {"Sections": sections, "DataVersion": version}), 1)


def _write_region(file, chunks):
    places, times, bodies = [0] * REGION ** 2, [0] * REGION ** 2, []
    sector, now = 2, int(time.time())
    for (x, z), data in chunks:
        length = (len(data) + 5 + SECTOR - 1) // SECTOR
        index = x % REGION + z % REGION * REGION
        places[index], times[index] = sector << 8 | length, now
        bodies.append((struct.pack(">IB", len(data) + 1, 2) + data).ljust(length * SECTOR, b"\0"))
        sector += length
    file.write_bytes(struct.pack(f">{2 * REGION ** 2}I", *places, *times) + b"".join(bodies))
