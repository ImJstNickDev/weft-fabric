"""measure: compares arms on a copy of a real world with fake players standing at chosen places.

The world and the places are private, so both are given as paths. The places are a JSON list:
[{"dimension": "overworld", "x": 0, "y": 64, "z": 0}, ...], busiest first.
"""
import json
import pathlib
import random
import re
import statistics
import time

from . import engine, rundir
from .arms import ARMS
from .server import Server
from .settings import HOME

# LuckPerms never sees Carpet's fake players log in, and the error it throws leaves them half set up.
WITHOUT = ["(?i)^luckperms"]
DIMENSIONS = {"overworld": "minecraft:overworld", "nether": "minecraft:the_nether", "end": "minecraft:the_end"}
QUERY = r"Average time per tick: ([0-9.]+) ?ms[\s\S]*?P50: ([0-9.]+) ?ms,? P95: ([0-9.]+) ?ms,? P99: ([0-9.]+) ?ms"


def register(commands):
    measure = commands.add_parser("measure", help="milliseconds per tick of several arms on a copy of a real world")
    measure.add_argument("--world", type=pathlib.Path, required=True)
    measure.add_argument("--places", type=pathlib.Path, required=True)
    measure.add_argument("--arms", default="S,O", help="run one after the other, for example S,O,S,O. O@25 uses Java 25, O:zgc the flags of --variant zgc")
    measure.add_argument("--variant", action="append", default=[], metavar="NAME=FLAGS", help="JVM flags for the arms that end in :NAME")
    measure.add_argument("--first", action="append", default=[], metavar="NAME=COMMAND", help="console command that the arms that end in :NAME get once, before the bots come")
    measure.add_argument("--alternate", action="append", default=[], metavar="NAME=COMMAND", help="compares inside one run: before every 100 ticks one of these console commands is sent, each of them equally often")
    measure.add_argument("--bots", type=int, default=18)
    measure.add_argument("--groups", type=int, default=0, help="number of places to use; 0 is one for each bot, 1 puts everybody together")
    measure.add_argument("--ticks", type=int, default=2000)
    measure.add_argument("--warm-up", type=int, default=1500)
    measure.add_argument("--real-time", action="store_true", help="let the server run at 20 ticks per second instead of sprinting")
    measure.add_argument("--heap", default="8G")
    measure.add_argument("--seed", type=int, default=1)
    measure.add_argument("--flag", action="append", default=[], help="extra JVM flag")
    measure.add_argument("--command", action="append", default=[], metavar="TEXT", help="sent 20 times in every 100 ticks; {x} and {z} become random numbers from -90 to 90")
    measure.add_argument("--overlay", type=pathlib.Path, help="a zip made by weftOverlay, instead of the newest one")
    measure.add_argument("--profile", action="store_true", help="also record with Java Flight Recorder")
    measure.set_defaults(run=run_measure)


def place_bots(server, count, places, groups, chance):
    """Puts the bots around the places. A third of them walks, a third swings, the rest stands still."""
    used = places[:groups or count]
    for number in range(count):
        place = used[number % len(used)]
        dx, dz = (0, 0) if number < len(used) else (chance.randint(-6, 6), chance.randint(-6, 6))
        server.say(f"player b{number + 1} spawn at {place['x'] + dx + 0.5} {place['y']} {place['z'] + dz + 0.5} facing {chance.randint(-180, 179)} 10 "
                   f"in {DIMENSIONS[place['dimension']]} in creative")
        server.ask("list", r"There are \d+ of a max", timeout=120)  # a busy computer needs long for the first land
    for effect in ["resistance", "fire_resistance", "saturation", "water_breathing"]:
        server.say(f"effect give @a minecraft:{effect} infinite 4 true")
    server.say("gamemode survival @a")  # not before, or the monsters of a busy place kill the first ones while the others arrive
    for number in range(count):
        if number % 3 == 1:
            server.say(f"player b{number + 1} move forward")
            server.say(f"player b{number + 1} jump continuous")
        elif number % 3 == 2:
            server.say(f"player b{number + 1} attack interval 20")


def game_time(server):
    return int(server.ask("time query gametime", r"The time is (\d+)").group(1))


def alternated(server, args, chance):
    """Goes through all commands again and again, every time in another order. Returns (name, milliseconds of its 100 ticks)."""
    commands = dict(entry.split("=", 1) for entry in args.alternate)
    order = random.Random(args.seed)
    blocks = []
    for _ in range(args.ticks // 100 // len(commands)):
        for name in order.sample(list(commands), len(commands)):
            server.say(commands[name])
            time.sleep(0.5 if args.real_time else 0)  # so that the 100 ticks lie behind the command
            blocks.append((name, run_block(server, args, chance)))
    return blocks


def print_differences(blocks):
    """Runs differ by a millisecond from each other, neighbours inside one run much less: compare each block with the one of the same round."""
    names = sorted({name for name, _ in blocks})
    averages = {name: [times[0] for other, times in blocks if other == name] for name in names}
    for name in names:
        average, p50, p95, p99 = (statistics.fmean(column) for column in zip(*(times for other, times in blocks if other == name)))
        print(f"   {name}: average {average:.2f} ms, P50 {p50:.2f}, P95 {p95:.2f}, P99 {p99:.2f} in {len(averages[name])} times 100 ticks")
    for name in names[1:]:
        gaps = [other - first for first, other in zip(averages[names[0]], averages[name])]
        error = statistics.stdev(gaps) / len(gaps) ** 0.5 if len(gaps) > 1 else float("nan")
        print(f"   {name} minus {names[0]}: {statistics.fmean(gaps):+.2f} ms, standard error {error:.2f}")


def run_block(server, args, chance):
    """100 ticks. Returns average, P50, P95 and P99 in milliseconds."""
    for number in range(1, args.bots, 3):
        server.say(f"player b{number + 1} turn {chance.choice(['left', 'right', 'back'])}")
    for command in args.command * 20:
        server.say(command.replace("{x}", str(chance.randint(-90, 90))).replace("{z}", str(chance.randint(-90, 90))))
    if args.real_time:
        time.sleep(5)
    else:
        server.sprint(100, timeout=120)
    return [float(value) for value in server.ask("tick query", QUERY).groups()]


def run_measure(args):
    places = json.loads(args.places.read_text())
    variants = dict(variant.split("=", 1) for variant in args.variant)
    first_commands = [entry.split("=", 1) for entry in args.first]
    wrong = 0
    for name in args.arms.split(","):
        arm_and_java, _, variant = name.partition(":")
        arm, _, java = arm_and_java.partition("@")
        arm = ARMS[arm].using(args.overlay)
        chance = random.Random(args.seed)
        commands = [command for wanted, command in first_commands if wanted == variant]
        if variant and variant not in variants and not commands:
            raise SystemExit(f"nothing is known about the variant {variant}")
        flags = args.flag + variants.get(variant, "").split()
        if args.profile:
            flags.append("-XX:StartFlightRecording=filename=rec.jfr,settings=profile")
        folder = rundir.create(f"measure-{re.sub(r'[^A-Za-z0-9]+', '-', name)}", arm=arm, world=args.world, without_mods=WITHOUT)
        with Server(folder, arm, heap=args.heap, flags=flags, jdk=HOME / "jdk" / java if java else None) as server:
            server.wait_ready(timeout=300)
            for command in commands:
                server.say(command)
            place_bots(server, args.bots, places, args.groups, chance)
            for _ in range(args.warm_up // 100):
                run_block(server, args, chance)
            before, first, started = server.thread_seconds(), game_time(server), time.monotonic()
            compared = alternated(server, args, chance) if args.alternate else []
            blocks = [times for _, times in compared] or [run_block(server, args, chance) for _ in range(args.ticks // 100)]
            after, ticks, seconds = server.thread_seconds(), game_time(server) - first, time.monotonic() - started
            cpu, waited = ((end - start) * 1000 / ticks for start, end in zip(before, after))
            online = int(server.ask("list", r"There are (\d+) of a max").group(1))
            entities = {short: int(server.ask(f"execute in {long} run execute if entity @e[distance=0..]", r"Test passed. Count: (\d+)|Test failed").group(1) or 0)
                        for short, long in DIMENSIONS.items()}
            if arm.overlay:
                server.say("weft")
                server.say("weft areas places")  # only in the console, because it names places
            code = server.stop(timeout=180)
        average, p50, p95, p99 = (statistics.fmean(column) for column in zip(*blocks))
        print(f"{name}: average {average:.2f} ms, P50 {p50:.2f}, P95 {p95:.2f}, P99 {p99:.2f} | CPU {cpu:.2f} ms per tick, {waited:.2f} waiting for one | {ticks / seconds:.1f} ticks per second | "
              f"slowest 100 ticks {max(b[0] for b in blocks):.2f} | "
              f"{online} of {args.bots} bots, entities {sum(entities.values())} {entities} | exit code {code} | {folder}", flush=True)
        if compared:
            print_differences(compared)
        for line in re.findall(r"Mobs far from all players: .*", server.text())[-1:]:
            print(f"   {line}")
        errors = len(re.findall(r"/ERROR\]", server.text()))
        if errors:
            print(f"   {errors} error lines in the console")
        for feature, compared, different in server.verified():
            print(f"   {feature}: {compared} compared, {different} different")
            wrong += different
        if stopped := engine.why_stopped(folder):
            print(f"   {stopped}")
            wrong += 1
        wrong += code != 0 or online != args.bots
    return 1 if wrong else 0
