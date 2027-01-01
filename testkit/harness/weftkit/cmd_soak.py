"""soak: many hours with fake players on a copy of a real world. Finds what grows, what happens rarely, and what nobody hears of.

The players stand, walk and dig, and every few minutes each of them moves on to the next place. So all the time chunks load
and unload somewhere, mobs spawn and die, and farms start and stop. Before that, stock Fabric does the same for a while, to
know which errors are normal. Now and then the memory is cleaned up completely and what is left gets counted.
"""
import datetime
import json
import pathlib
import random
import re
import subprocess
import time

from . import rundir
from .arms import ARMS
from .cmd_load import java_process
from .cmd_measure import DIMENSIONS, QUERY, WITHOUT, place_bots
from .server import Server, ServerProblem
from .settings import setting_path
from .troubles import kinds_of_trouble

GROWTH = 1.15  # of what is left after a full collection, from the first look to the last one
DEATH = re.compile(r"lost connection: b\d+ ")  # a fake player leaves when it dies, and is brought back
WAITS = re.compile(r"^Waits for chunk ", re.M)
TOTAL = re.compile(r"^Total\s+(\d+)\s+(\d+)", re.M)
OURS = re.compile(r"^\s*\d+:\s+(\d+)\s+(\d+)\s+(weftfabric\.\S+)", re.M)


def register(commands):
    soak = commands.add_parser("soak", help="let fake players move about a copy of a real world for many hours")
    soak.add_argument("--world", type=pathlib.Path, required=True)
    soak.add_argument("--places", type=pathlib.Path, required=True, help="JSON list of places, as for measure")
    soak.add_argument("--arm", type=ARMS.get, default="O")
    soak.add_argument("--hours", type=float, default=24)
    soak.add_argument("--known-minutes", type=float, default=30, help="how long stock Fabric runs before, to know its errors")
    soak.add_argument("--bots", type=int, default=25)
    soak.add_argument("--move-every", type=float, default=300, help="seconds")
    soak.add_argument("--look-every", type=float, default=2, help="hours between two looks at the memory")
    soak.add_argument("--heap", default="8G")
    soak.add_argument("--seed", type=int, default=1)
    soak.add_argument("--flag", action="append", default=[])
    soak.set_defaults(run=run)


def run(args):
    known = run_one(args, ARMS["S"], args.known_minutes / 60) if args.known_minutes else {"troubles": {}, "problems": []}
    result = run_one(args, args.arm, args.hours)
    new = [line for kind, line in result["troubles"].items() if kind not in known["troubles"]]
    problems = [*(f"stock Fabric: {problem}" for problem in known["problems"]), *result["problems"], *(f"only with {args.arm.name}: {line}" for line in new)]
    file = setting_path("results") / f"soak-{args.arm.name}-{datetime.datetime.now():%m%d-%H%M%S}.json"
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps({**result, "problems": problems}, indent=1))
    for problem in problems[:20]:
        print(f"   {problem[:240]}")
    print(f"{'FAILED' if problems else 'PASSED'}: {result['hours']:.1f} hours, {result['respawned']} fake players had to come back. Details: {file}")
    return 1 if problems else 0


def run_one(args, arm, hours):
    places = json.loads(args.places.read_text())
    chance = random.Random(args.seed)
    result = {"arm": arm.name, "hours": 0, "respawned": 0, "ticks": [], "memory": [], "problems": [], "troubles": {}}
    folder = rundir.create(f"soak-{arm.name}", arm=arm, world=args.world, without_mods=WITHOUT)
    result["folder"] = str(folder)
    with Server(folder, arm, heap=args.heap, flags=args.flag) as server:
        server.wait_ready(timeout=300)
        place_bots(server, args.bots, places, 0, chance)
        try:
            live(server, args, places, chance, hours, result)
            code = server.stop(timeout=300)
        except ServerProblem as problem:
            result["problems"].append(str(problem))
            code = 0
    if code:
        result["problems"].append(f"exit code {code}")
    left = [look["bytes"] for look in result["memory"]]
    if len(left) > 1 and left[-1] > left[0] * GROWTH:
        result["problems"].append(f"the memory in use grew from {left[0] / 1e6:.0f} to {left[-1] / 1e6:.0f} MB")
    found = [*folder.glob("weft-fabric/stuck-*.txt"), *folder.glob("crash-reports/*"), *folder.glob("hs_err*")]
    slow = [file for file in found if file.name.startswith("stuck-") and WAITS.search(file.read_text())]
    if slow:
        print(f"   {len(slow)} times a tick waited more than 5 s for land that a player was moved to, for example {slow[0]}", flush=True)
    found = [file for file in found if file not in slow]
    result["problems"] += [f"there is a file {file.relative_to(folder)}" for file in found]
    result["troubles"] = {kind: line for kind, line in kinds_of_trouble(server.text(), folder).items() if not DEATH.search(line)}
    return result


def live(server, args, places, chance, hours, result):
    """Moves the players about until the time is over."""
    start = time.monotonic()
    next_look, visited = start + min(hours / 4, 1) * 3600, 0
    while (now := time.monotonic()) < start + hours * 3600:
        visited += 1
        for number in range(args.bots):
            move(server, number, places[(number + visited) % len(places)], chance)
        while time.monotonic() < now + args.move_every:
            time.sleep(min(30, args.move_every))
            result["respawned"] += bring_back(server, args.bots, places, visited)
            result["ticks"].append([float(value) for value in server.ask("tick query", QUERY, 60).groups()])
        everywhere = visited + args.bots > len(places)  # before that, every new place adds something that stays in memory
        if everywhere and time.monotonic() >= next_look:
            result["memory"].append(look_at_memory(server))
            next_look += args.look_every * 3600
        result["hours"] = (time.monotonic() - start) / 3600
        average, _, _, p99 = map(lambda values: sum(values) / len(values), zip(*result["ticks"][-10:]))
        memory = f", {result['memory'][-1]['bytes'] / 1e6:.0f} MB in use" if result["memory"] else ""
        print(f"{result['arm']} {result['hours']:5.1f} h: average {average:.1f} ms, P99 {p99:.1f}{memory}", flush=True)
    if result["memory"]:
        result["memory"].append(look_at_memory(server))
    else:
        print("   the time was too short to say something about the memory", flush=True)


def move(server, number, place, chance):
    name = f"b{number + 1}"
    server.say(f"execute in {DIMENSIONS[place['dimension']]} run tp {name} {place['x'] + 0.5} {place['y']} {place['z'] + 0.5}")
    if number % 3 == 1:
        server.say(f"player {name} turn {chance.choice(['left', 'right', 'back'])}")


def bring_back(server, count, places, visited):
    """A fake player that falls into the void leaves the game. Returns how many were missing."""
    online = set(re.split(r",\s*", server.ask("list", r"players online: ?(.*)").group(1)))
    missing = [number for number in range(count) if f"b{number + 1}" not in online]
    for number in missing:
        place = places[(number + visited) % len(places)]
        server.say(f"player b{number + 1} spawn at {place['x'] + 0.5} {place['y']} {place['z'] + 0.5} facing 0 10 in {DIMENSIONS[place['dimension']]} in survival")
        for effect in ("resistance", "fire_resistance", "saturation", "water_breathing"):
            server.say(f"effect give b{number + 1} minecraft:{effect} infinite 4 true")
    return len(missing)


def look_at_memory(server):
    """Collects all garbage, and counts what is left, above all objects of ours."""
    text = subprocess.run([server.jdk / "bin/jcmd", str(java_process(server)), "GC.class_histogram"], check=True, capture_output=True, text=True).stdout
    objects, size = map(int, TOTAL.search(text).groups())
    return {"objects": objects, "bytes": size, "ours": {name: [int(number), int(bytes)] for number, bytes, name in OURS.findall(text)}}
