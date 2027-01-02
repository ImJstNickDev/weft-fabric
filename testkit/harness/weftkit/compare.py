"""Compares what the probe wrote in two run folders."""
import dataclasses
import functools
import itertools
import json
import re

from .arms import ARMS
from .settings import HOME

INTERMEDIARY = re.compile(r"net\.minecraft\.class_\d+(?:\$class_\d+)*|method_\d+")


def two_arms(text):
    names = text.split(",")
    if len(names) != 2 or not set(names) <= set(ARMS):
        raise ValueError
    return [ARMS[name] for name in names]


@dataclasses.dataclass(frozen=True)
class Difference:
    tick: int
    parts: tuple  # what differs in that tick, for example "minecraft:overworld items"

    def __str__(self):
        return f"tick {self.tick}: {', '.join(self.parts)}"


class TickLines:
    """The hashes in ticks.txt, read while the server still writes them."""

    def __init__(self, folder):
        self.path = folder / "weftkit/ticks.txt"
        self.position = 0

    def new(self):
        """Returns the complete ticks since the last call as {tick: {part: hash}}."""
        finished = self.path.with_name("result.json").exists()
        if not self.path.exists():
            return {}
        with self.path.open("rb") as file:
            file.seek(self.position)
            data = file.read()
        data = data[:data.rfind(b"\n") + 1]
        ticks = {}
        starts = {}
        for line in data.splitlines(keepends=True):
            _, tick, place, *parts = line.decode().split()
            starts.setdefault(int(tick), self.position)
            self.position += len(line)
            ticks.setdefault(int(tick), {}).update((f"{place} {name}", value) for name, _, value in (part.partition("=") for part in parts))
        if ticks and not finished:
            last = max(ticks)  # maybe not complete yet
            self.position = starts[last]
            del ticks[last]
        return ticks


class Comparison:
    def __init__(self, first, second):
        self.sides = [TickLines(first), TickLines(second)]
        self.waiting = [{}, {}]
        self.ticks = 0  # last tick that was equal
        self.difference = None
        self.problem = None  # why a run broke off

    def update(self):
        for lines, waiting in zip(self.sides, self.waiting):
            waiting.update(lines.new())
        first, second = self.waiting
        for tick in sorted(first.keys() & second.keys()):
            if self.difference is None:
                a, b = first[tick], second[tick]
                different = tuple(name for name in dict.fromkeys([*a, *b]) if a.get(name) != b.get(name))
                if different:
                    self.difference = Difference(tick, different)
                else:
                    self.ticks = tick
            del first[tick], second[tick]
        return self.difference


def first_event(first, second, places=(), context=3):
    """Describes the first different event of two traces, with the events before it. With `places` only what happened there counts, one place after the other.

    The code behind an event is only shown: the fork may get to the same event through other methods.
    """
    before = []
    with (first / "weftkit/trace.txt").open() as a, (second / "weftkit/trace.txt").open() as b:
        if places:
            a, b = (_by_place(lines, set(places)) for lines in (a, b))
        for left, right in itertools.zip_longest(a, b, fillvalue=""):
            if left.split("\t")[:3] != right.split("\t")[:3]:
                left, right = different_part(left, right)
                return [*(f"  both: {readable(line, 150)}" for line in before), f"  {first.name}: {readable(left)}", f"  {second.name}: {readable(right)}"]
            before = [*before[-context + 1:], left]
    return _first_state(first, second) or ["  none: the traces are equal although the hashes are not"]


def _first_state(first, second):
    """What is not the same after the tick although the same things happened in each place. Lines about a state name no code."""
    states = []
    for folder in (first, second):
        with (folder / "weftkit/trace.txt").open() as lines:
            states.append({line for line in lines if line.endswith("\t\n")})
    only = [sorted(states[0] - states[1]), sorted(states[1] - states[0])]
    if not any(only):
        return []
    left, right = different_part(*(lines[0] if lines else "" for lines in only))
    return [f"  none, but the state of {max(map(len, only))} things is different:", f"  {first.name}: {readable(left)}", f"  {second.name}: {readable(right)}"]


def _by_place(lines, places):
    found = [(int(tick), place, line) for line in lines for tick, place, _ in [line.split("\t", 2)] if place in places]
    return [line for *_, line in sorted(found, key=lambda entry: entry[:2])]


def different_part(left, right, before=100, after=300):
    """Shortens the texts of two trace lines about the same thing to the place where they start to differ."""
    a, b = left.split("\t"), right.split("\t")
    if len(a) == len(b) == 4 and a[1] == b[1] and max(len(a[2]), len(b[2])) > before + after:
        start = next((index for index, (x, y) in enumerate(zip(a[2], b[2])) if x != y), min(len(a[2]), len(b[2])))
        name = a[2].partition(": ")[0]
        for line in (a, b):
            if start > before + len(name):
                line[2] = f"{name}: ... {line[2][start - before:start + after]}"
            else:
                line[2] = line[2][:start + after]
    return "\t".join(a), "\t".join(b)


def readable(line, limit=500):
    """One trace line for people, with Mojang's names if the private mapping file is there."""
    names = mojang_names()
    parts = INTERMEDIARY.sub(lambda found: names.get(found.group(), found.group()), line).rstrip("\n").split("\t")
    if len(parts) < 4:
        return "(nothing)"
    tick, place, text, cause = parts
    return "\n".join([f"tick {tick}, {place}: {text[:limit]}", *(f"      by {frame}" for frame in cause.split(" < ") if frame)])


@functools.cache
def mojang_names():
    file = HOME / "mappings/names.json"
    if not file.exists():
        return {}
    data = json.loads(file.read_text())
    return {**data["m"], **{name: mojang.rpartition(".")[2] for name, mojang in data["c"].items()}}
