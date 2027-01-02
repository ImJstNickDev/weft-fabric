"""parity: runs the same scenario on two arms and compares every tick. selftest: proves that parity finds tiny differences."""
import concurrent.futures
import pathlib
import re
import time

from . import engine, probe, realworld, report, testworld
from .arms import ARMS
from .cmd_machines import COMPARABLE, first_difference, read
from .compare import Comparison, Difference, first_event, two_arms
from .server import ServerProblem

FULL_EVERY = 20  # ticks between two looks at the complete state
REPEATS = 3
STUCK_MINUTES = 15  # without a new tick
MOD_ID = "weft-testkit-probe"
GAVE_UP = re.compile(r"/(WARN|ERROR)\]: weft-fabric ")  # "... is inactive, this is plain Fabric Loader", "... could not start"
SELFTEST_MINUTES = 10
LOWEST, HIGHEST = -64, 319  # blocks of a dimension
CHANGE_TICK = 60  # with a look at the complete state
CHANGES = {  # what selftest changes, and the part of the hashes that has to show it
    "random": "minecraft:overworld random",
    "weather": "minecraft:overworld time",
    "item": "minecraft:overworld items",
    "slot": "minecraft:overworld items",
    "entity": "minecraft:overworld entities",
    "entity data": "minecraft:overworld entityData",
    "section": "minecraft:overworld chunks",
    "scheduled tick": "minecraft:overworld ticks",
    "block event": "minecraft:overworld blockEvents",
    "inventory": "server players",
    "statistic": "server statistics",
    "award": "server awards",
    "score": "server scoreboard",
    "storage": "server storage",
}
TRACED = "block event"  # the trace has to name this one too
OTHER_NUMBERS = ("-XX:+UnlockExperimentalVMOptions", "-XX:hashCode=0")  # the JVM invents its numbers for objects in another way


def register(commands):
    parity = commands.add_parser("parity", help="run the test world on two arms and compare every tick")
    parity.add_argument("--arms", type=two_arms, default="S,S", help="for example S,L")
    parity.add_argument("--ticks", type=positive, default=12000)
    parity.add_argument("--seeds", type=positive, default=3, help="number of different seeds")
    parity.add_argument("--first-seed", type=int, default=1)
    parity.add_argument("--world", type=pathlib.Path, help="a world of your own instead of the test world, with --places")
    parity.add_argument("--places", type=pathlib.Path, help="JSON list with dimension, x, y and z: one player stays at each place that has enough saved land around it")
    parity.add_argument("--players", type=positive, default=12, help="how many of these places")
    parity.add_argument("--flag", action="append", default=[], help="extra JVM flag for the arms with the fork")
    engine.add_form(parity)
    parity.set_defaults(run=run_parity)
    selftest = commands.add_parser("selftest", help="change one tiny thing in a run and check that the comparison finds it")
    selftest.set_defaults(run=run_selftest)


def positive(text):
    value = int(text)
    if value < 1:
        raise ValueError
    return value


def create(label, arm, scenario, world=None):
    properties = {} if world else testworld.PROPERTIES
    folder = probe.create(f"{label}-{arm.name}", arm, scenario, world=world or testworld.FOLDER, properties=properties)
    if world:
        realworld.keep_nothing_loaded(folder / "world")
    if scenario.get("boxes"):
        (folder / "config/scalablelux.properties").write_text("parallelism=1\n")  # then it works in the pools of the game, one task after the other
    return folder


def place_by_place(scenario):
    """For areas: every place is followed on its own, as the machines are, and every turn has its own random numbers."""
    boxes = []
    for number, area in enumerate(scenario["areas"], 1):
        (west, north), (east, south) = area["from"], area["to"]
        boxes.append({"name": f"place {number}", "dimension": area["dimension"], "from": [west * 16, LOWEST, north * 16], "to": [east * 16 + 15, HIGHEST, south * 16 + 15]})
    return {**scenario, "boxes": boxes}


def compare_places(folders, scenario):
    """What the comparison of the whole world cannot see, because the order between two places is free. Returns the first difference or None, and why the run proves nothing or None."""
    first, second = (read(folder)[0] for folder in folders)
    differences = ((name, first_difference(first[name], second[name], COMPARABLE)) for name in first)
    found = [(*difference, name) for name, difference in differences if difference]
    counts = probe.result(folders[1])["areas"]
    problem = engine.why_stopped(folders[1]) or (None if counts["rounds"] else "no area ever ran beside another one")
    if not found:
        return None, problem
    tick, kinds, name = min(found)
    return Difference(tick, tuple(f"{name} {kind}" for kind in kinds)), problem


def run_and_compare(label, arms, scenarios, *, world=None, stop_at_difference=True):
    """Runs one scenario per arm and compares them meanwhile. Returns the comparison and the folders."""
    folders = [create(label, arm, scenario, world) for arm, scenario in zip(arms, scenarios)]
    comparison = Comparison(*folders)
    try:
        for servers in probe.rounds(folders, arms):
            watch(servers, comparison, stop_at_difference)
            if comparison.difference and stop_at_difference:
                return comparison, folders
            for server in servers:
                check(scenarios[folders.index(server.folder)], server)
    except ServerProblem as problem:
        comparison.problem = str(problem)
    comparison.update()
    return comparison, folders


def watch(servers, comparison, stop_at_difference):
    """Waits until these servers have ended. Kills them at the first difference if nothing after it is of interest."""
    position, moved = None, time.monotonic()
    while any(server.process.poll() is None for server in servers):
        if comparison.update() and stop_at_difference:
            for server in servers:
                server.kill()
            return
        for server in servers:
            if server.process.poll() is not None:
                probe.wait(server, 0)
        before, position = position, [lines.position for lines in comparison.sides]
        if position != before:
            moved = time.monotonic()
        elif time.monotonic() - moved > STUCK_MINUTES * 60:
            raise ServerProblem(f"no new tick for {STUCK_MINUTES} minutes in {' and '.join(str(server.folder) for server in servers)}")
        time.sleep(0.5)


def check(scenario, server):
    """Without some of its players or commands a run could still be equal, but it would test less than it says."""
    probe.wait(server, 0)
    result = probe.result(server.folder)
    lost = sorted(scenario["players"].keys() - set(result["players"]))
    if lost or result["failedCommands"]:
        raise ServerProblem(f"in {server.folder} these players did not stay until the end: {lost}, and these commands failed: {result['failedCommands']}")


def explain(arms, scenarios, difference, world=None):
    """Repeats a run that found a difference with the trace switched on. Returns the lines to print."""
    for _ in range(REPEATS):
        start = max(0, (difference.tick - 1) // FULL_EVERY * FULL_EVERY + 1)  # one tick earlier everything was still equal
        traced = [{**scenario, "ticks": max(1, difference.tick), "trace": {"from": start, "to": difference.tick}} for scenario in scenarios]
        comparison, folders = run_and_compare("trace", arms, traced, world=world, stop_at_difference=False)
        if comparison.problem:
            return [comparison.problem]
        found = comparison.difference
        if found and found.tick >= start:
            return ["first different event:", *first_event(*folders, [box["name"] for box in scenarios[0].get("boxes", ())])]
        difference = found or difference
    lines = [f"{REPEATS} repeats with the trace did not show it again: the difference depends on timing or on memory addresses"]
    if off := not_tested(arms, folders):
        lines += ["or on something that is off while the trace is on:", *off]
    return lines


def not_tested(arms, folders):
    """What the fork logs when it gives up, and about our test mod: a feature that is off because of the mod's own mixins was not tested."""
    lines = [line.strip() for arm, folder in zip(arms, folders) if arm.overlay for line in (folder / "console.log").read_text(errors="replace").splitlines()]
    return [line for line in lines if GAVE_UP.search(line) or MOD_ID in line and not line.startswith(("- ", "at "))]


def run_parity(args):
    if (args.world is None) != (args.places is None):
        raise SystemExit("--world and --places belong together")
    make = realworld.scenario(args.world, args.places, args.players) if args.world else testworld.scenario
    arms = [arm.using(flags=args.flag) if arm.overlay else arm for arm in engine.arms(args)]
    names = ",".join(arm.name for arm in arms)
    runs, rows, details = [], [], []
    for seed in range(args.first_seed, args.first_seed + args.seeds):
        scenarios = [place_by_place(make(args.ticks, seed)) if arms[1].form else make(args.ticks, seed)] * 2
        started = time.monotonic()
        comparison, folders = run_and_compare("parity", arms, scenarios, world=args.world)
        difference = comparison.difference
        if arms[1].form and not difference and not comparison.problem:
            difference, comparison.problem = compare_places(folders, scenarios[0])
        equal = not difference and not comparison.problem and comparison.ticks == args.ticks
        off = not_tested(arms, folders)
        seconds = round(time.monotonic() - started)
        runs.append({"seed": seed, "equal": equal, "equalTicks": comparison.ticks, "difference": difference and str(difference),
                     "problem": comparison.problem, "notTested": off, "seconds": seconds, "folders": [str(folder) for folder in folders]})
        rows.append([seed, comparison.ticks, "equal" if equal else "DIFFERENT" if difference else "BROKE OFF", difference or "", f"{seconds} s"])
        if off:
            details += [f"seed {seed}: the fork left something out that it should use, so this was not tested:", *off]
        if comparison.problem:
            details += [f"seed {seed}:", comparison.problem]
        if difference:
            details += [f"seed {seed}, {difference}", *explain(arms, scenarios, difference, args.world)]
    print(f"arms {names}, {args.ticks} ticks")
    report.table(["seed", "equal ticks", "result", "first difference", "time"], rows)
    for line in details:
        print(line)
    return report.save(f"parity-{names}", all(run["equal"] and not run["notTested"] for run in runs), arms=names, ticks=args.ticks, runs=runs, details=details)


@report.command("selftest")
def run_selftest(args):
    stock = ARMS["S"]
    plain = testworld.scenario(CHANGE_TICK + FULL_EVERY, 1)
    runs = {
        "reference": (stock, plain),
        "other threads and addresses": (stock.using(flags=OTHER_NUMBERS), {**plain, "slowPools": True}),  # has to stay equal
        **{kind: (stock, {**plain, "disturb": {"kind": kind, "tick": CHANGE_TICK}}) for kind in CHANGES},
    }
    folders = {name: create("selftest", *run) for name, run in runs.items()}

    def start(name):
        arm, scenario = runs[name]
        with probe.server(folders[name], arm) as server:
            probe.wait(server, SELFTEST_MINUTES * 60)
        check(scenario, server)

    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        list(pool.map(start, runs))

    rows, differences = [], {}
    for name in list(runs)[1:]:
        comparison = Comparison(folders["reference"], folders[name])
        found, made = comparison.update(), probe.result(folders[name]).get("disturbed")
        if name in CHANGES:
            good = found is not None and found.tick == made and CHANGES[name] in found.parts
        else:
            good = found is None and comparison.ticks == plain["ticks"]
        differences[name] = found
        rows.append([name, made or "", found or "equal", "ok" if good else "WRONG"])
    report.table(["change", "made at tick", "first difference", "result"], rows)

    lines = explain([stock, stock], [plain, runs[TRACED][1]], differences[TRACED]) if differences[TRACED] else []
    named = len(lines) > 2 and all(TRACED in line for line in lines[-2:])
    print(*lines, "ok" if named else "WRONG: the trace does not show the change", sep="\n")
    return report.save("selftest", named and all(row[-1] == "ok" for row in rows), changes=[dict(zip(("kind", "tick", "found", "result"), map(str, row))) for row in rows],
                       trace=lines, folders=[str(folder) for folder in folders.values()])
