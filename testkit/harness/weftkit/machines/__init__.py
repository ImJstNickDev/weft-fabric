"""Machines that have to work as on a server of today. The ids are those of docs/parity.md.

A recipe is a function with a plot: it adds the commands that build the machine at tick 1 and start it later. Its own
coordinates begin at 0, and the plot moves and turns everything. `works` gets what the probe has counted in the box after the
first half and says whether the machine did its work: two servers on which nothing moves would be equal as well. What a recipe
does after tick `plot.restart` belongs to the second half, which goes on with the saved world.

    @machine("A12", "torch that burns out", (5, 3, 5), works=lambda seen: seen["events"]["tick"] > 8)
    def burn_out(plot):
        plot.block(...)

`seen` has these parts, each with the number per name (without "minecraft:", and 0 for everything that is not there):
`events` (block, neighbour, schedule, tick, queue, blockEvent, items), `appeared` (entities that came into the world),
and at the end `blocks`, `entities`, `items` (in containers) and `ground` (lying around). What was counted in the other places
of a machine (`plot.beside`) has the same names with "there " in front. `holders` says where the numbered items are at the end,
wherever that is: the block or entity that has them, or "cursor" and "screen" of a player.

More about a machine:

- `ticks`: how long it needs.
- `copies`: where it is built, as (position, quarter turns). By default everywhere: 5 positions and 4 directions.
- `group`: machines of one group share a world. A machine that would disturb the others, for example because its mobs count
  for all of them, gets a group of its own.
- `at`: (dimension, corner) for something that is always at the same place, such as the platform in the End. It is there once.
- `dimension`: where all copies are.
- `level`: the height of the lowest block. By default the middle is at a border between two chunk sections. Monsters are tried at any
  height, so a dark room at the `BOTTOM` of the world, with nothing above it, fills about twenty times as fast as one at sea level.
- `loaded`: False means that nobody keeps its chunks loaded, so the machine does that itself (`plot.load`) or has players.
- `loses`: some of its numbered items (`plot.item`) may be destroyed.
- `away`: they can be out of sight for a while, because players leave with them. The same goes for chunks that come and go (`loaded`).
  Otherwise each must be there exactly once, from the moment it comes into the world until the end.
- `changes`: the fork changes it on purpose, so only `works` counts, on both arms.
- `random`: what it does depends on random numbers, so with threads only its yield can be compared.
- `areas`: for a machine with places far from each other (`plot.apart`): how many areas (docs/threads.md) they are. If they
  are not, the run fails. (2, 1, 2) says that two areas meet and part again.
- `pack`: a data pack for the world of the machine, as {path below "data": content}.
"""
import collections
import dataclasses
import importlib
import itertools
import pkgutil
import typing

POSITIONS = {  # where the middle of a machine lies, in blocks from a corner of a chunk
    "in a chunk": (8, 8), "border along z": (0, 8), "border along x": (8, 0), "corner of chunks": (0, 0), "corner of regions": (0, 0),
}
EVERYWHERE = tuple(itertools.product(POSITIONS, range(4)))
BOTTOM = -60  # the lowest blocks of a chunk stay free
PROPERTIES = {  # of server.properties, for some groups
    "short chains": {"max-chained-neighbor-updates": "2000"},
    "spawning": {"difficulty": "normal"},
    "far mobs": {"difficulty": "normal"},
}
FLAGS = {  # of the arms with the fork, for some groups
    "far mobs": ["-Dweftfabric.far-mobs=on"],
}
ALL = []


@dataclasses.dataclass(frozen=True)
class Machine:
    id: str
    name: str
    size: tuple  # blocks along x, y and z
    build: typing.Callable
    works: typing.Callable
    ticks: int
    copies: tuple
    group: str
    at: typing.Optional[tuple]
    dimension: str
    level: typing.Optional[int]
    loaded: bool
    loses: bool
    away: bool
    random: bool
    changes: bool = False
    areas: tuple = ()  # empty: nobody asks
    is_ordered: bool = True  # with areas the same things happen as often. Not if it matters which of its places is first
    pack: dict = dataclasses.field(default_factory=dict)


def machine(id, name, size, *, works, ticks=1200, copies=EVERYWHERE, group="", at=None, dimension="minecraft:overworld", level=None, loaded=True, loses=False,
            away=False, random=False, changes=False, areas=(), is_ordered=True, pack=None):
    def add(build):
        numbers = (areas,) if isinstance(areas, int) else areas
        ALL.append(Machine(id, name, size, build, works, ticks, copies[:1] if at else copies, group, at, dimension, level, loaded, loses, away, random, changes, numbers, is_ordered, pack or {}))
        return build
    return add


def load():
    """All machines, in the order of their ids."""
    for module in pkgutil.iter_modules(__path__):
        importlib.import_module(f"{__name__}.{module.name}")
    return sorted(ALL, key=lambda machine: (machine.id[0], int(machine.id[1:].rstrip("abcdefgh")), machine.id, machine.name))


def seen(counts, others=(), holders=()):
    """What the probe wrote about one box and about the other places of the machine, with 0 for everything that is not there."""
    parts = collections.defaultdict(collections.Counter, holders=collections.Counter(holders))
    parts.update((part, collections.Counter(names)) for part, names in counts.items())
    for other in others:
        for part, names in other.items():
            parts[f"there {part}"].update(names)
    return parts
