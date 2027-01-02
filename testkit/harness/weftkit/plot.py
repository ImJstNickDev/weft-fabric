"""Puts a machine anywhere and in any direction. A recipe uses its own coordinates, the plot turns them into commands.

All turns are quarter turns clockwise, seen from above. North is -z and east is +x, as in the game.
"""
import random
import re

from .nbt import Longs

COMPASS = ("north", "east", "south", "west")
STATE = re.compile(r"(?P<name>[a-z0-9_.:/-]+)(?:\[(?P<properties>[^\]]*)\])?(?P<data>\{.*\})?", re.DOTALL)
NUMBERS = 10_000  # numbered items per plot
NUMBER = re.compile(r"weft[: ](\d+)")  # in the data or in the name of an item
HUT = "minecraft:swamp_hut"  # the structure with the simplest data
STRAIGHT = {"north_south": "east_west", "east_west": "north_south"}
AXES = {"x": "z", "z": "x"}


def direction(name, turns):
    """The direction after the turns; up, down and anything else stay as they are."""
    return COMPASS[(COMPASS.index(name) + turns) % 4] if name in COMPASS else name


def turned(state, turns):
    """A block state as in /setblock, for example "hopper[facing=east]{...}", after quarter turns."""
    match = STATE.fullmatch(state)
    if match is None:
        raise ValueError(f"not a block state: {state}")
    if not turns % 4 or not match["properties"]:
        return state
    pairs = (pair.split("=") for pair in match["properties"].split(","))
    properties = ",".join("=".join(_property(name.strip(), value.strip(), turns)) for name, value in pairs)
    return f"{match['name']}[{properties}]{match['data'] or ''}"


def _property(name, value, turns):
    if name in COMPASS:  # the arms of redstone dust, fences, walls, string
        return direction(name, turns), value
    if name == "facing":
        return name, direction(value, turns)
    if name == "axis":
        return name, AXES.get(value, value) if turns % 2 else value
    if name == "rotation":  # signs, banners and heads: 16 steps
        return name, str((int(value) + 4 * turns) % 16)
    if name == "orientation":  # crafters
        return name, "_".join(direction(word, turns) for word in value.split("_"))
    if name == "shape":
        return name, _shape(value, turns)
    return name, value


def _shape(value, turns):
    if value in STRAIGHT:
        return STRAIGHT[value] if turns % 2 else value
    words = [direction(word, turns) for word in value.split("_")]  # ascending_east, south_east; those of stairs do not change
    return "_".join(sorted(words, key=lambda word: word in ("east", "west"))) if words[0] in COMPASS else "_".join(words)


class Plot:
    """One copy of a machine. `corner` is the lowest corner of its box in the world, whatever the direction."""

    def __init__(self, name, corner, size, turns=0, dimension="minecraft:overworld", tag="p"):
        self.name = name
        self.tag = tag  # a short name for its players and teams
        self.number = 0  # counts the plots of a run, so that not all of them have to do something in the same tick
        self.restart = 1200  # the last tick of the first half. What comes later happens in the world that was saved then
        self.corner = corner
        self.size = size
        self.turns = turns % 4
        self.dimension = dimension
        self.commands = {}  # tick -> list
        self.players = {}  # name -> the command that brings the player into the game
        self.numbers = {}  # number -> how many items have it
        self.unsure = set()  # commands that may find nothing to do
        self.random = random.Random(name)  # for machines that differ from copy to copy
        self.others = []  # more places that belong to it, see `beside`
        self.ground = None  # gives the corner of a free place for a box of this size and direction, see cmd_machines.layout
        self.visits = []  # (dimension, block x, block z) where something of it goes
        self.saved = {}  # what is in the files of some chunks before the server starts, see `voidworld.create`

    @property
    def box(self):
        """The two outer blocks of the machine."""
        x, y, z = self.size
        width, depth = (z, x) if self.turns % 2 else (x, z)
        ax, ay, az = self.corner
        return [ax, ay, az], [ax + width - 1, ay + y - 1, az + depth - 1]

    def beside(self, dimension, corner, size, turns=0):
        """Another place of the same machine, for example the other side of a portal. Its commands and items count for this one."""
        other = Plot(f"{self.name}, there" + "." * len(self.others), corner, size, turns, dimension, self.tag)
        other.commands, other.players, other.numbers, other.unsure, other.number = self.commands, self.players, self.numbers, self.unsure, self.number
        other.restart = self.restart
        self.others.append(other)
        return other

    def apart(self, size, turns=0):
        """Another place of the same machine in the same dimension, so far away that it is an area of its own (docs/threads.md)."""
        other = self.beside(self.dimension, self.ground(size, turns), size, turns)
        other.random = self.random
        return other

    def village(self, x, y, z, seen_from):
        """A village that is only in the saved world: a hut without blocks that begins here and reaches to the other place, and a bell that somebody uses."""
        here, there = self.at(x, y, z), self.at(*seen_from)
        chunk = here[0] >> 4, here[2] >> 4
        known = {HUT: Longs([_signed(chunk[0] & 0xFFFFFFFF | (chunk[1] & 0xFFFFFFFF) << 32)])}
        piece = {"id": "minecraft:tesh", "BB": (*map(min, here, there), *map(max, here, there)), "O": 0, "GD": 0, "Width": 7, "Height": 7, "Depth": 9, "HPos": here[1], "Witch": True, "Cat": True}
        start = {"id": HUT, "ChunkX": chunk[0], "ChunkZ": chunk[1], "references": 0, "Children": [piece]}
        self.saved[self.dimension, there[0] >> 4, there[2] >> 4] = {"References": known}
        self.saved[self.dimension, *chunk] = {"starts": {HUT: start}, "References": known, "points": [{"pos": here, "type": "minecraft:meeting", "free_tickets": 31}]}

    def load(self, x, z, tick):
        """Keeps the chunk around this block loaded from now on. It takes the next few ticks to arrive."""
        self.run(f"forceload add {self.at(x, 0, z)[0]} {self.at(x, 0, z)[2]}", tick)

    def unload(self, x, z, tick):
        self.run(f"forceload remove {self.at(x, 0, z)[0]} {self.at(x, 0, z)[2]}", tick)

    def kept(self, before):
        """The commands for the chunks that are still kept in this tick. The probe lets them go at a restart, so they have to be asked for again."""
        kept = {}
        for tick in sorted(tick for tick in self.commands if tick < before):
            kept |= {line.replace("forceload remove", "forceload add"): "forceload add" in line for line in self.commands[tick] if "forceload" in line}
        return [line for line, loaded in kept.items() if loaded]

    def send(self, player, dimension, x, y, z, tick):
        """Takes a player to a place of the world, where a small platform appears."""
        self.visits.append((dimension, x, z))
        self.run(f"execute in {dimension} run tp {player} {x + 0.5} {y} {z + 0.5}", tick)
        self.run(f"execute in {dimension} run fill {x - 1} {y - 3} {z - 1} {x + 1} {y - 3} {z + 1} minecraft:stone", tick + 2, unsure=True)

    def at(self, x, y, z):
        """The block of the world for one of the recipe. It may lie outside the box, for example for a button."""
        return self._turn(x, y, z, 1)

    def point(self, x, y, z):
        """The same for the exact place of an entity: 0.5 is the middle of a block."""
        return self._turn(x, y, z, 0)

    def _turn(self, x, y, z, width):
        size_x, _, size_z = self.size
        x, z = [(x, z), (size_z - width - z, x), (size_x - width - x, size_z - width - z), (z, size_x - width - x)][self.turns]
        return self.corner[0] + x, self.corner[1] + y, self.corner[2] + z

    def run(self, command, tick=1, unsure=False):
        """Adds a console command that runs before this tick. Tick 1 is for building. Unsure: it may fail."""
        if self.dimension != "minecraft:overworld" and not command.startswith("execute in "):
            command = f"execute in {self.dimension} run {command}"
        if unsure:
            self.unsure.add(command)
        self.commands.setdefault(tick, []).append(command)

    def block(self, x, y, z, state, tick=1, strict=False, unsure=False):
        """Strict: neither the block nor its neighbours notice, so TNT can stand beside a torch until something wakes it.

        What was inside the block before is gone. See `smash`.
        """
        self.run(f"setblock {_text(self.at(x, y, z))} {turned(state, self.turns)}{' strict' if strict else ''}", tick, unsure)

    def smash(self, x, y, z, tick, state="air"):
        """Breaks a block like a player does: it falls out with everything inside. Another block may take its place at once."""
        self.run(f"setblock {_text(self.at(x, y, z))} {turned(state, self.turns)} destroy", tick, unsure=True)

    def fill(self, x, y, z, x2, y2, z2, state, tick=1):
        self.run(f"fill {_text(self.at(x, y, z))} {_text(self.at(x2, y2, z2))} {turned(state, self.turns)}", tick)

    def pulse(self, x, y, z, tick, length=2, unsure=False):
        """Redstone power for some ticks at a place that is free otherwise. Unsure: something else may break the block earlier."""
        self.block(x, y, z, "redstone_block", tick, unsure=unsure)
        self.block(x, y, z, "air", tick + length, unsure=unsure)

    def expect(self, x, y, z, state, tick):
        """This block has to be there before this tick. If another one is there the command fails, and the run with it."""
        self.run(f"execute if block {_text(self.at(x, y, z))} {turned(state, self.turns)}", tick)

    def summon(self, kind, x, y, z, data="", motion=None, facing=None, tick=1):
        """An entity at an exact place. `motion` is per tick, `facing` a direction of the compass."""
        parts = [data] if data else []
        if motion is not None:
            parts.append(f"Motion:[{','.join(f'{value}d' for value in self._vector(*motion))}]")
        if facing is not None:
            parts.append(f"Rotation:[{_yaw(direction(facing, self.turns))}f,0f]")
        self.run(f"summon {kind} {_text(self.point(x, y, z))} {{{','.join(parts)}}}", tick)

    def player(self, x, y, z, facing="south", mode="survival"):
        """A fake player who is there from the start, and its name. The floor under it is built just before the first tick."""
        name = f"{self.tag}_{len(self.players)}"
        yaw = _yaw(direction(facing, self.turns))
        self.players[name] = f"player {name} spawn at {_text(self.point(x, y, z))} facing {yaw} 0 in {self.dimension} in {mode}"
        return name

    def item(self, name="cobblestone", slot=None, components="", count=1):
        """The data of an item, or of a stack, with a number that nothing else in the world has. After the run all of them must be there."""
        place = "" if slot is None else f"Slot:{slot}b,"
        return f'{{{place}id:"{name if ":" in name else "minecraft:" + name}",count:{count},components:{{"minecraft:custom_data":{{weft:{self._number(count)}}}{components}}}}}'

    def shulker(self, inside, name="shulker_box", slot=None, count=1, holds="minecraft:container"):
        """A shulker box or a backpack with other items, as {slot: item}. Its number is in its name, because it loses everything else when it is placed or broken."""
        place = "" if slot is None else f"Slot:{slot}b,"
        container = ",".join(f"{{slot:{number},item:{item}}}" for number, item in inside.items())
        box = name if ":" in name else "minecraft:" + name
        return f'{{{place}id:"{box}",count:{count},components:{{"minecraft:custom_name":"weft {self._number(count)}","{holds}":[{container}]}}}}'

    def stack(self, name="cobblestone", count=1):
        """The same in the words of a command that gives something to somebody."""
        return f"{name}[custom_data={{weft:{self._number(count)}}}] {count}"

    def named(self, state):
        """A container with a number in its name. It keeps it when it breaks, so the block itself counts like an item."""
        block, _, data = state.partition("{")
        return f'{block}{{CustomName:"weft {self._number(1)}"{"," if data else ""}{data or "}"}'

    def come(self, until):
        """The numbered items that have come into the world up to this tick, as {number: how many}."""
        first = {}
        for tick in sorted(self.commands, reverse=True):
            first |= {int(number): tick for line in self.commands[tick] for number in NUMBER.findall(line)}
        return {number: count for number, count in self.numbers.items() if first.get(number, 0) <= until}

    def _number(self, count):
        if len(self.numbers) == NUMBERS:
            raise ValueError(f"{self.name} has too many numbered items")
        number = self.number * NUMBERS + len(self.numbers)
        self.numbers[number] = count
        return number

    def within(self, x, y, z, x2, y2, z2):
        """A part of the machine for a selector, as in @e[type=item,...]."""
        ends = zip(self.at(x, y, z), self.at(x2, y2, z2))
        return ",".join(f"{axis}={min(pair)},d{axis}={max(pair) - min(pair)}" for axis, pair in zip("xyz", ends))

    def lift(self, x, y, z, tick, kind="item", more=""):
        """Takes everything of one kind that is in the machine to one point. `more` are further parts of the selector."""
        width, height, depth = self.size
        everywhere = self.within(0, 0, 0, width - 1, height - 1, depth - 1)
        self.run(f"execute as @e[type={kind},{everywhere}{more}] run tp @s {_text(self.point(x, y, z))}", tick, unsure=True)

    def kill(self, kind, tick, more=""):
        """Removes all entities of one kind in the machine and close to it, if there are any. `more` as in `lift`."""
        width, height, depth = self.size
        self.run(f"kill @e[type={kind},{self.within(-8, -8, -8, width + 7, height + 7, depth + 7)}{more}]", tick, unsure=True)

    def death(self, player, tick):
        """The player dies and leaves. A new one needs 60 ticks before it can die. (The command "kill" only makes a Carpet player leave.)"""
        self.run(f"damage {player} 1000 generic_kill", tick)

    def _vector(self, x, y, z):
        x, z = [(x, z), (-z, x), (-x, -z), (z, -x)][self.turns]
        return x + 0.0, float(y), z + 0.0  # no negative zero


def _signed(number):
    return number - (1 << 64) if number >> 63 else number


def _yaw(name):
    return (COMPASS.index(name) + 2) % 4 * 90


def _text(place):
    return " ".join(str(value) for value in place)
