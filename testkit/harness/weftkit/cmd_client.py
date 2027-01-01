"""client: a real client with all mods of the pack joins the server and is led around, without a screen.

Nobody sits in front of it: keys are pressed at random, and the console moves the player from one place to the next. The
test fails if the connection breaks, if the client crashes, or if one of the two logs shows something that stock Fabric
does not show. So the first arm should be S.
"""
import datetime
import json
import pathlib
import random
import re
import time

from . import rundir
from .arms import ARMS
from .cmd_load import java_process
from .cmd_measure import DIMENSIONS
from .realclient import NAME, RealClient
from .server import Server, ServerProblem
from .settings import setting_path
from .troubles import kinds_of_trouble

LOST = re.compile(rf"{NAME} (?:lost connection|\(.*\) lost connection|left the game)")
SETTINGS_OF_THE_WORLD = ("gamerule doImmediateRespawn true", "gamerule keepInventory true", "gamerule sendCommandFeedback false")
GIFTS = ("diamond_pickaxe", "oak_planks 64", "bread 64", "bow", "ender_pearl 16", "water_bucket", "chest 16", "spyglass", "shears")
WALKING = ("w", "w", "w", "a", "s", "d")


def register(commands):
    client = commands.add_parser("client", help="let a real client with all mods join and play, without a screen")
    client.add_argument("--instance", required=True, help="name of an instance of PrismLauncher with the client of the pack")
    client.add_argument("--display", type=pathlib.Path, required=True, help="the program Xvfb")
    client.add_argument("--world", type=pathlib.Path, required=True)
    client.add_argument("--places", type=pathlib.Path, required=True, help="JSON list of places, as for measure")
    client.add_argument("--arms", default="S,O", type=lambda text: [ARMS[name] for name in text.split(",")])
    client.add_argument("--minutes", type=float, default=30)
    client.add_argument("--stay", type=float, default=25, help="seconds at each place")
    client.add_argument("--heap")
    client.add_argument("--seed", type=int, default=1)
    client.add_argument("--flag", action="append", default=[])
    client.set_defaults(run=run)


def run(args):
    places = json.loads(args.places.read_text())
    results = [run_one(args, arm, places) for arm in args.arms]
    known = results[0]
    failed = False
    for result in results:
        new = {} if result is known else {shape: line for shape, line in result["errors"].items() if shape not in known["errors"]}
        print(f"{result['arm']}: {result['minutes']:.1f} minutes, {result['places']} places, {result['actions']} actions, {len(result['errors'])} kinds of errors" +
              (f", {len(new)} of them not with {known['arm']}" if new else "") + (f", {result['problem']}" if result["problem"] else ""))
        for line in list(new.values())[:20]:
            print("   ", line[:220])
        failed |= bool(new) or bool(result["problem"])
    file = setting_path("results") / f"client-{'-'.join(result['arm'] for result in results)}-{datetime.datetime.now():%m%d-%H%M%S}.json"
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(results, indent=1))
    print(f"details: {file}")
    return 1 if failed else 0


def run_one(args, arm, places):
    """One server and one client. Always returns a result; `problem` is None if the client was there until the end."""
    folder = rundir.create(f"client-{arm.name}", arm=arm, world=args.world)
    result = {"arm": arm.name, "folder": str(folder), "minutes": 0, "places": 0, "actions": 0, "problem": None, "errors": {}}
    chance = random.Random(args.seed)
    with Server(folder, arm, heap=args.heap, flags=args.flag) as server:
        server.wait_ready()
        for command in SETTINGS_OF_THE_WORLD:
            server.say(command)
        port = int(rundir.SAFE_PROPERTIES["server-port"])
        with RealClient(folder / "client", args.instance, java_process(server), port, args.display) as client:
            try:
                server.wait_for(rf"{NAME} joined the game", 300)
                play(server, client, places, args, chance, result)
            except ServerProblem as problem:
                result["problem"] = str(problem)
            if client.is_there():
                client.picture(folder / "last.png")
            result["errors"] = kinds_of_trouble(client.text() + server.text(), folder)
        server.stop()
    return result


def play(server, client, places, args, chance, result):
    """Leads the player from place to place until the time is over. What was done is written into the result."""
    joined, start = time.monotonic(), len(server.text())
    server.say(f"effect give {NAME} resistance infinite 4 true")
    server.say(f"effect give {NAME} regeneration infinite 4 true")
    client.do("wait", 10)
    client.do("leave")
    while (now := time.monotonic()) < joined + args.minutes * 60:
        place = places[result["places"] % len(places)]
        looks = f"{chance.randrange(-180, 180)} 25"  # a little down, where there is more to click on than in the sky
        server.say(f"execute in {DIMENSIONS[place['dimension']]} run tp {NAME} {place['x']} {place['y']} {place['z']} {looks}")
        server.say(f"item replace entity {NAME} hotbar.{result['places'] % 9} with {GIFTS[result['places'] % len(GIFTS)]}")
        while time.monotonic() < now + args.stay:
            act(client, chance)
            result["actions"] += 1
            result["minutes"] = (time.monotonic() - joined) / 60
            lost = LOST.search(server.text(), start)
            if lost or not client.is_there():
                raise ServerProblem(f"the client was lost: {lost and lost.string[lost.start():].splitlines()[0]}")
        result["places"] += 1
        client.picture(pathlib.Path(result["folder"]) / f"place-{result['places'] % 40:02d}.png")


def act(client, chance):
    """One thing that a player does in a few seconds. It ends in the world, with nothing open."""
    what = chance.randrange(10)
    if what < 4:
        client.do("turn", chance.randrange(-400, 400), chance.randrange(-70, 80))
        client.do("hold", chance.choice(WALKING), round(chance.uniform(0.3, 2), 1))
    elif what < 6:
        client.do("click", 1, round(chance.uniform(0.1, 1.5), 1))
    elif what < 8:
        client.do("click", 3, round(chance.uniform(0.1, 1), 1))  # may open what stands there
        move_items(client, chance)
        client.do("leave")
    elif what == 8:
        client.do("tap", str(chance.randrange(1, 10)))
        client.do("tap", "space")
    else:
        client.do("tap", "e")
        client.do("wait", 0.5)
        move_items(client, chance)
        client.do("leave")


def move_items(client, chance):
    """Clicks on a few slots. If nothing is open, the player digs or uses what he holds."""
    for _ in range(chance.randrange(5)):
        client.do("slot", chance.randrange(-160, 160), chance.randrange(-150, 150), chance.choice((1, 1, 3)))
