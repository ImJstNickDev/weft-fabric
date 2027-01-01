"""load: synthetic players join a server and play, and the server is measured meanwhile. See testkit/client/README.md."""
import argparse
import collections
import contextlib
import datetime
import hashlib
import json
import math
import pathlib
import re
import select
import shutil
import statistics
import subprocess
import sys
import time

from . import rundir
from .arms import ARMS
from .cmd_boot import spawn_bots
from .land import Land
from .server import Server, ServerProblem
from .settings import HOME, ROOT, setting_path
from .troubles import TROUBLE

LIMITS = {"mean": 30, "p95": 40, "p99": 50}  # milliseconds per tick, test 10 of docs/testing.md
WARM_UP = 60  # seconds; longer than a flying player needs for its circle, so no new land is generated later
CATCH_UP = 180  # seconds the server gets after that, as long as it becomes faster, to reach 20 ticks per second
SEED = 1
OVERWORLD, NETHER, END = "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"

BEHAVIOURS = ("stand", "walk", "stand", "walk", "fly")
FLYERS = ("fly", "travel")
GROUP = 5  # players
APART = 1000  # blocks between two groups
ROW = 4  # blocks between two players of a group
FLAT_GROUND, IN_THE_AIR = -60, 150  # height of the feet; on other land the players get a platform above it
FLYING = 40  # blocks above the others
ABOVE_ALL = {OVERWORLD: 300, NETHER: 200, END: 250}  # height of the travellers, above all mountains and end cities
CIRCLES = (400, 320, 240, 160)  # radius in blocks of the circle a traveller makes, the largest for which there is land
ROUND_THE_VIEW = 9  # chunks that are loaded on each side of a player with view distance 6
HOTBAR = ("iron_sword 1", "spyglass 1", "dirt 64", "stick 64")  # as testkit/client/weftclient/behaviour.py expects it

RULES = {
    "doDaylightCycle": "false", "doWeatherCycle": "false",  # the same light, so the same monsters, in every run
    "mobGriefing": "false",  # no holes in the ground under the players
    "commandModificationBlockLimit": "1000000",
}
GC_PAUSE = re.compile(r"\[(\d+)ms\] GC\(\d+\).* Pause .* ([0-9.]+)ms$", re.MULTILINE)
HEAP_AFTER = re.compile(r"\] GC\(\d+\) .*\dM.*->(\d+)M")


def arm_list(text):
    unknown = {name.partition("@")[0] for name in text.split(",")} - set(ARMS)
    if unknown:
        raise argparse.ArgumentTypeError(f"unknown run mode {', '.join(unknown)}")
    return text.split(",")


def register(commands):
    load = commands.add_parser("load", help="measure the server while synthetic players play on it")
    load.add_argument("--arm", "--arms", dest="arms", type=arm_list, default="S", help="run mode, or several to compare, for example S,O; O@25 uses Java 25")
    load.add_argument("--rounds", type=int, default=1, help="how often every mode runs; the order alternates")
    load.add_argument("--players", type=int, default=25)
    load.add_argument("--spread", choices=["near", "far", "dimensions"], default="near",
                      help=f"one group, groups of {GROUP} that are {APART} blocks apart, or three dimensions")
    load.add_argument("--minutes", type=float, default=2, help="time that is measured, after a warm-up of a minute")
    load.add_argument("--world", default="flat", help="flat, generated, or a world folder to copy")
    load.add_argument("--places", type=pathlib.Path, help="JSON list with dimension, x, y and z for each player, on land of --world; then --spread means nothing")
    load.add_argument("--travellers", type=int, default=0, help="how many of them fly over the land around their place as fast as with an elytra")
    load.add_argument("--history", type=pathlib.Path, help="player data written by testkit/client/anonymise.py")
    load.add_argument("--recipes", action="store_true", help="the players know all recipes, like people who have played for a long time")
    load.add_argument("--fakes", type=int, default=0, help="Carpet fake players in addition: criteria and mob AI without a network connection")
    load.add_argument("--flag", action="append", default=[], help="extra JVM flag, for example --flag=-XX:+UseZGC")
    load.add_argument("--jfr", action="store_true", help="record the measured time with Java Flight Recorder")
    load.set_defaults(run=run_load)


def run_load(args):
    channels = client_channels()
    file = setting_path("results") / f"{datetime.datetime.now():%m%d-%H%M%S}-load-{'-'.join(args.arms)}-{args.spread}.json"
    file.parent.mkdir(parents=True, exist_ok=True)
    settings = {name: value for name, value in vars(args).items() if name != "run"}
    columns = [[] for _ in args.arms]  # the runs of each mode, one for each round
    for number in range(args.rounds):
        for name, column in list(zip(args.arms, columns))[::-1 if number % 2 else 1]:
            column.append(run_once(name, args, channels))
            print_run(column[-1], args)
            sys.stdout.flush()  # the next line may take minutes
            file.write_text(json.dumps({"settings": settings, "runs": sum(columns, [])}, default=str))
    for column in columns[1:]:
        print_comparison(columns[0], column)
    print(f"details: {file}")
    return 1 if any(run["problems"] or run["above limit"] for run in sum(columns, [])) else 0


def run_once(name, args, channels):
    arm, _, java = name.partition("@")
    arm = ARMS[arm]
    world = None if args.world in ("flat", "generated") else pathlib.Path(args.world)
    properties = {"level-type": "minecraft\\:normal", "generate-structures": "true"} if args.world == "generated" else {}
    folder = rundir.create(f"load-{arm.name}", arm=arm, world=world, properties=properties)
    if args.history:
        shutil.copytree(args.history, folder / "world", dirs_exist_ok=True)
    plan = plan_on_land(args, world) if args.places else plan_players(args.players, args.spread, args.world == "flat")
    flags = [f"-Xlog:gc,gc+phases:file={folder}/gc.log:timemillis", *args.flag]
    with Server(folder, arm, flags=flags, jdk=HOME / "jdk" / java if java else None) as server:
        server.wait_ready()
        prepare_world(server, plan)
        fakes = spawn_bots(server, args.fakes, spacing=2, height=plan[0]["home"][1]) if args.fakes else 0
        with Players(server, plan, channels) as players:
            refused = players.ask("join")
            if refused:
                raise ServerProblem("not everybody could join: " + ", ".join(f"{name}: {reason}" for name, reason in refused.items()))
            place_players(server, plan)
            waiting = players.ask("settle")
            equip_players(server, plan)
            if args.recipes:
                server.say("recipe give @a *")
                server.ask("say learned", r"\[Server\] learned", 180)
            players.ask("start")
            let_play(server, WARM_UP)
            wait_until_calm(server, players)
            result = measure(server, players, args.minutes * 60, args.jfr)
            waiting |= players.ask("settle")
            lost = players.ask("leave")
        code = server.stop()
    problems = [f"{name} lost the connection: {reason}" for name, reason in lost.items()]
    problems += [f"{name} did not get everything: {what}" for name, what in waiting.items()]
    problems += [f"{player['name']} was moved back {player['corrections']} times and died {player['deaths']} times"
                 for player in result["players"] if player["corrections"] or player["deaths"]]
    problems += [line for line in server.text().splitlines() if TROUBLE.search(line)]
    if fakes != args.fakes:
        problems.append(f"only {fakes} of {args.fakes} fake players are there")
    past = len(list((args.history / "playerdata").glob("*.dat"))) if args.history else args.players
    if past < args.players:
        problems.append(f"only {past} of {args.players} players have a past")
    if code:
        problems.append(f"the server ended with code {code}")
    above = [f"{name} {result['tick'][name]:.1f} ms, limit {limit}" for name, limit in LIMITS.items() if result["tick"][name] > limit]
    return {"arm": name, "folder": str(folder), **result, "problems": problems, "above limit": above}


# players and places

def plan_players(count, spread, flat):
    """What every player does and where it starts. Rows run along x, so that a walker has its own lane."""
    plan = []
    for index in range(count):
        behaviour = BEHAVIOURS[index % len(BEHAVIOURS)]
        group, row, x, dimension = 0, index, 0, OVERWORLD
        if spread == "far":
            group, row = divmod(index, GROUP)
            x = group * APART
        elif spread == "dimensions":
            group, row = index % 3, index // 3
            behaviour = BEHAVIOURS[row % len(BEHAVIOURS)]
            dimension = (OVERWORLD, NETHER, END)[group]
            x = 2 * APART if dimension == END else 0  # away from the dragon
        ground = FLAT_GROUND if flat and dimension == OVERWORLD else IN_THE_AIR
        height = ground + FLYING if behaviour == "fly" else ground
        plan.append({"name": f"p{index + 1:02d}", "behaviour": behaviour, "dimension": dimension, "group": group, "home": [x + 0.5, height, (row + 1) * ROW + 0.5]})
    return plan


def plan_on_land(args, world):
    """The first players stay at the first places of a real world, the travellers take the next ones with enough land around them."""
    plan = []
    for place in json.loads(args.places.read_text()):
        if len(plan) == args.players:
            break
        dimension = {"overworld": OVERWORLD, "nether": NETHER, "end": END}[place["dimension"]]
        player = {"name": f"p{len(plan) + 1:02d}", "behaviour": "stay", "dimension": dimension, "group": None, "home": [place["x"] + 0.5, place["y"], place["z"] + 0.5]}
        if len(plan) >= args.players - args.travellers:
            circle = Land(world, dimension).circle_through(place["x"], place["z"], CIRCLES, ROUND_THE_VIEW)
            if circle is None:
                continue
            (x, z), radius = circle
            player |= {"behaviour": "travel", "radius": radius, "home": [x + radius, ABOVE_ALL[dimension], z]}
        plan.append(player)
    if len(plan) < args.players:
        raise SystemExit(f"{args.places} has room for {len(plan)} players only")
    return plan


def platforms(plan):
    """Dimension, height, west, north, east and south for each group that needs ground under its feet."""
    for group in {player["group"] for player in plan} - {None}:
        members = [player for player in plan if player["group"] == group]
        x, height, _ = members[0]["home"]
        if height != FLAT_GROUND:
            yield members[0]["dimension"], height, math.floor(x) - 4, -4, math.floor(x) + 52, len(members) * ROW + 4


def prepare_world(server, plan):
    for rule, value in RULES.items():
        server.say(f"gamerule {rule} {value}")
    server.say("weather clear")
    for dimension, height, west, north, east, south in platforms(plan):
        here = f"execute in {dimension} run"
        server.say(f"{here} forceload add {west} {north} {east} {south}")
        deadline = time.monotonic() + 60
        floor = f"{here} fill {west} {height - 1} {north} {east} {height - 1} {south} stone"
        while server.ask(floor, "Successfully filled|No blocks were filled|not loaded").group(0) == "not loaded":
            if time.monotonic() > deadline:
                raise ServerProblem("the land for a platform was not loaded within 60 s")
            time.sleep(0.5)
        server.say(f"{here} fill {west} {height} {north} {east} {height + 3} {south} air")


def place_players(server, plan):
    server.say("op p01")  # the server tells only operators how long its ticks take
    server.say("effect give @a resistance infinite 4 true")
    for player in plan:
        x, y, z = player["home"]
        if player["behaviour"] in FLYERS:
            server.say(f"gamemode creative {player['name']}")
        server.say(f"execute in {player['dimension']} run tp {player['name']} {x} {y} {z} 0 0")
    server.ask("say placed", r"\[Server\] placed")


def equip_players(server, plan):
    for dimension, _, west, north, east, south in platforms(plan):
        server.say(f"execute in {dimension} run forceload remove {west} {north} {east} {south}")
    for number, player in enumerate(plan, 1):
        if player["behaviour"] not in FLYERS:
            for slot, item in enumerate(HOTBAR):
                server.say(f"item replace entity {player['name']} hotbar.{slot} with {item}")
        if player["behaviour"] == "stand":
            x, y, z = player["home"]
            server.say(f"execute in {player['dimension']} run summon husk {x - 2} {y} {z} {{UUID:[I;0,0,0,{number}],NoAI:1b,PersistenceRequired:1b,"
                       'attributes:[{id:"max_health",base:1024}],Health:1024f}')
    server.say("time set midnight")
    server.ask("say equipped", r"\[Server\] equipped")


class Players:
    """The process with all synthetic players. Use as a context manager."""

    def __init__(self, server, plan, channels):
        settings = {"server": java_process(server), "port": int(rundir.SAFE_PROPERTIES["server-port"]), "seed": SEED, "channels": channels, "players": plan}
        with (server.folder / "players.log").open("wb") as log:
            self.process = subprocess.Popen([sys.executable, "-m", "weftclient", json.dumps(settings)], cwd=ROOT / "testkit/client",
                                            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=log)

    def __enter__(self):
        return self

    def __exit__(self, *_):
        self.process.kill()
        self.process.communicate()

    def ask(self, command, timeout=120):
        with contextlib.suppress(BrokenPipeError):  # then there is no answer either
            self.process.stdin.write(command.encode() + b"\n")
            self.process.stdin.flush()
        ready, _, _ = select.select([self.process.stdout], [], [], timeout)
        answer = self.process.stdout.readline() if ready else b""
        if not answer:
            raise ServerProblem(f"the players did not answer to '{command}', see players.log in the run folder")
        return json.loads(answer)


def client_channels():
    """The mod channels of a client with the same mods. Found once for each set of mods, with a server of its own."""
    mods = sorted((jar.name, jar.stat().st_size) for jar in (setting_path("pack") / "mods").glob("*.jar"))
    file = HOME / "client-channels" / f"{hashlib.sha256(repr(mods).encode()).hexdigest()[:16]}.txt"
    if not file.exists():
        arm = ARMS["S"]
        with Server(rundir.create("channels", arm=arm), arm, flags=["-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:5005"]) as server:
            server.wait_ready()
            command = [sys.executable, "-m", "weftclient.channels", str(java_process(server)), "5005"]
            channels = subprocess.run(command, cwd=ROOT / "testkit/client", stdout=subprocess.PIPE, check=True).stdout
        file.parent.mkdir(exist_ok=True)
        file.write_bytes(channels)
    return file.read_text().split()


# measuring

def java_process(server):
    """The process id of the JVM, which runs below the sandbox."""
    pid = server.process.pid
    while pathlib.Path(f"/proc/{pid}/comm").read_text().strip() != "java":
        pid, = pathlib.Path(f"/proc/{pid}/task/{pid}/children").read_text().split()
    return int(pid)


def let_play(server, seconds):
    """Waits, and fails at once if the server ends meanwhile."""
    try:
        code = server.process.wait(seconds)
    except subprocess.TimeoutExpired:
        return
    raise ServerProblem(f"the server ended with code {code} while the players were on it\n{server.tail()}")


def wait_until_calm(server, players):
    """Until the server runs at 20 ticks per second or does not become faster any more."""
    best = 0
    for _ in range(CATCH_UP // 10):
        before = players.ask("ticks")
        let_play(server, 10)
        ticks = players.ask("ticks") - before
        if ticks <= 205 and (ticks >= 195 or ticks < 1.05 * best):  # more than 205 means that it still catches up
            return
        best = max(best, ticks)


def measure(server, players, seconds, jfr):
    pid = java_process(server)

    def jcmd(*command):
        subprocess.run([server.jdk / "bin/jcmd", str(pid), *command], check=True, stdout=subprocess.DEVNULL)

    def cpu_seconds():
        times = pathlib.Path(f"/proc/{pid}/stat").read_text().rpartition(")")[2].split()[11:13]
        return sum(map(int, times)) / 100

    if jfr:
        jcmd("JFR.start", "name=load", "settings=profile")
    players.ask("mark")
    begin, cpu = time.time(), cpu_seconds()
    let_play(server, seconds)
    report = players.ask("report")
    end, cpu = time.time(), cpu_seconds() - cpu
    memory = int(re.search(r"VmRSS:\s+(\d+)", pathlib.Path(f"/proc/{pid}/status").read_text()).group(1)) // 1024
    if jfr:
        jcmd("JFR.stop", "name=load", f"filename={server.folder}/load.jfr")
    jcmd("GC.run")
    gc_log = (server.folder / "gc.log").read_text()
    pauses = [float(length) for when, length in GC_PAUSE.findall(gc_log) if begin <= int(when) / 1000 <= end]
    if not report["ticks"]:
        raise ServerProblem("the server sent no tick times")
    ticks, work = ([nanoseconds / 1e6 for nanoseconds in column] for column in zip(*report["ticks"]))
    per_second = {
        side: {what: sum(entry[what] for player in report["players"] for entry in player["measured"][side].values()) / len(report["players"]) / (end - begin)
               for what in ("count", "bytes")} for side in ("received", "sent")
    }
    return {
        "tick": statistics_of(ticks), "work": statistics_of(work),
        "ticks per second": len(ticks) / (end - begin), "ticks above 50 ms": sum(tick > 50 for tick in ticks),
        "gc": {"pauses": len(pauses), "together": sum(pauses), "longest": max(pauses, default=0)},
        "live heap": int(HEAP_AFTER.findall(gc_log)[-1]), "memory": memory, "cores": cpu / (end - begin),
        "per player and second": per_second, "players late": report["late"], "all ticks": report["ticks"], "players": report["players"],
    }


def statistics_of(values):
    ordered = sorted(values)
    parts = {"p50": 0.5, "p95": 0.95, "p99": 0.99, "max": 1}
    return {"mean": statistics.fmean(ordered), **{name: ordered[math.ceil(len(ordered) * part) - 1] for name, part in parts.items()}}


# printing

def print_run(run, args):
    received, sent = run["per player and second"]["received"], run["per player and second"]["sent"]
    world = args.world if args.world in ("flat", "generated") else "copied"
    where = f"at real places, {args.travellers} of them travel," if args.places else args.spread
    print(f"\n{run['arm']}: {args.players} players {where} on a {world} world, {args.fakes} fakes, {args.minutes:g} minutes")
    print("ms                    mean     p50     p95     p99     max")
    for name, title in [("tick", "tick"), ("work", "all of the thread")]:
        print(f"{title:18}" + "".join(f"{value:8.1f}" for value in run[name].values()))
    print(f"{run['ticks per second']:.2f} ticks per second, {run['ticks above 50 ms']} of {len(run['all ticks'])} ticks above 50 ms")
    print(f"{run['gc']['pauses']} GC pauses of {run['gc']['together']:.0f} ms together, the longest {run['gc']['longest']:.0f} ms")
    print(f"{run['live heap']} MB of heap after a full collection, {run['memory']} MB of resident memory, {run['cores']:.2f} CPU cores")
    print(f"each player got {received['count']:.0f} packets and {received['bytes'] / 1000:.1f} kB per second "
          f"and sent {sent['count']:.0f} packets and {sent['bytes'] / 1000:.1f} kB")
    print(f"the players were at most {run['players late'] * 1000:.0f} ms late; folder: {run['folder']}")
    for line in run["above limit"]:
        print(f"TOO SLOW: {line}")
    for line in run["problems"][:20]:
        print(f"PROBLEM: {line}")


def print_comparison(before, after):
    """Both modes of a round ran one after the other, so their difference contains less noise than the values themselves."""
    rows = [(f"{part} {name}", lambda run, part=part, name=name: run[part][name]) for part in ("tick", "work") for name in ("mean", "p50", "p95", "p99")]
    rows += [("ticks above 50 ms", lambda run: run["ticks above 50 ms"]), ("GC ms together", lambda run: run["gc"]["together"]),
             ("live heap MB", lambda run: run["live heap"]), ("memory MB", lambda run: run["memory"]), ("CPU cores", lambda run: run["cores"])]
    print(f"\n{'':20}{before[0]['arm']:>10}{after[0]['arm']:>10}   difference in each round")
    for title, value in rows:
        old, new = [value(run) for run in before], [value(run) for run in after]
        differences = [b - a for a, b in zip(old, new)]
        same = min(differences) > 0 or max(differences) < 0
        verdict = "noise" if not same else "always the same direction" if len(differences) >= 5 else "too few rounds"
        listed = "  ".join(f"{difference:+.2f}" for difference in differences)
        print(f"{title:20}{statistics.fmean(old):10.2f}{statistics.fmean(new):10.2f}   {listed}   {verdict}")
    if len(before) > 1:
        print("packets whose content depends on the mode: " + (", ".join(changed_contents(before, after)) or "none"))


def changed_contents(before, after):
    """Kinds of packets whose content depends on the mode. What differs between runs of the same mode depends on chance."""
    def digests(run):
        return {(name, player["name"]): entry["digest"]
                for player in run["players"] for name, entry in player["arrival"]["received"].items() if "digest" in entry}
    old, new = [digests(run) for run in before], [digests(run) for run in after]
    changed = collections.Counter()
    for key in set().union(*old, *new):
        a, b = ({run.get(key) for run in runs} for runs in (old, new))  # None if it was not sent
        changed[key[0]] += len(a) == len(b) == 1 and a != b
    return [f"{name} ({players} players)" for name, players in sorted(changed.items()) if players]
