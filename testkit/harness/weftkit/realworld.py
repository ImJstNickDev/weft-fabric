"""A scenario for parity on a copy of a real world: what people built there has to run the same on both servers."""
import functools
import json

from .land import Land
from .testworld import END, NETHER, OVERWORLD, area

DIMENSIONS = {"overworld": OVERWORLD, "nether": NETHER, "end": END}
TICKING = 4  # chunks around a player in which the game runs, the simulation distance of the pack
COMPLETE = TICKING + 10  # chunks around a player that have to be saved already: view distance 6 and what the probe adds
HABITS = (  # of the first, second, third ... player. All of them stay where they are.
    ["player {name} jump interval 50"],
    ["give {name} iron_sword", "player {name} attack interval 13"],
    ["player {name} sneak"],
    ["give {name} spyglass", "player {name} use interval 40"],
    [],
)
# The chunks that commands and the chunk loaders of the pack keep loaded. They would arrive at the start, several at once, in an order that is never the same.
KEPT_LOADED = ("chunks.dat", "chunkloaders_loaded_chunks.dat")


def keep_nothing_loaded(copy):
    for name in KEPT_LOADED:
        for dimension in (".", "DIM-1", "DIM1"):
            (copy / dimension / "data" / name).unlink(missing_ok=True)


def scenario(world, places, count):
    """Returns a function of the number of ticks and the seed, like testworld.scenario."""
    chosen, lands = [], {dimension: Land(world, dimension) for dimension in DIMENSIONS.values()}
    for place in json.loads(places.read_text()):
        center = [int(place[axis] // 16) for axis in "xz"]
        dimension = DIMENSIONS[place["dimension"]]
        around = range(-COMPLETE, COMPLETE + 1)
        if len(chosen) < count and all(lands[dimension].has(center[0] + x, center[1] + z) for x in around for z in around):
            chosen.append((dimension, center, place))
    if len(chosen) < count:
        raise SystemExit(f"only {len(chosen)} places of {places} have enough saved land around them")
    return functools.partial(_scenario, chosen)


def _scenario(chosen, ticks, seed):
    players, commands = {}, {1: [], 2: []}
    for number, (dimension, _, place) in enumerate(chosen):
        name = f"real{number + 1:02d}"
        players[name] = f"player {name} spawn at {place['x'] + 0.5} {place['y']} {place['z'] + 0.5} facing {number * 30} 0 in {dimension} in survival"
        commands[1] += [f"effect give {name} {effect} infinite 4 true" for effect in ("resistance", "saturation", "fire_resistance", "water_breathing")]
        commands[2] += [command.format(name=name) for command in HABITS[number % len(HABITS)]]
    for tick in range(100, ticks, 100):
        commands[tick] = [f"player {name} turn 25 0" for name in players]
    # Scena reads the block at 0 0 0 whenever a player uses an item
    areas = [area(dimension, center, TICKING) for dimension, center, _ in chosen] + [area(OVERWORLD, [0, 0], 0)]
    return {"seed": seed, "ticks": ticks, "areas": areas, "players": players, "commands": commands}
