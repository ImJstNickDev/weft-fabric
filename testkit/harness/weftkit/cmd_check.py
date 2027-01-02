"""check: everything a new build has to pass, in one go and with a short answer.

Each step is a command of this test kit in a process of its own. Steps run side by side as long as there is room for their servers. Only
the comparison of speed runs alone: the old and the new build at the same time, on processors of their own, which they swap in between.

--areas checks the engine for areas instead (docs/threads.md): the machines in all its forms and under pressure, the search for things
that two areas touch, and the speed of several threads against one.

Each machine is built once. --full also builds it at all the other positions and turned around, which a release needs and which takes long.
"""
import concurrent.futures
import os
import pathlib
import re
import subprocess
import sys
import threading
import time

from . import machines, report
from .arms import FORMS, form_flags
from .settings import HOME, SETTINGS, setting_path

SHOWN = 12  # lines of a step that failed
MAY_BE_OFF = {"internet-redstone-trace", "asked-chunks"}
FOLDER = re.compile(r"\| (/\S+)$", re.MULTILINE)
AVERAGE = re.compile(r"^F: average ([0-9.]+) ms, P50 [0-9.]+, P95 ([0-9.]+)", re.MULTILINE)
COPIES = 120  # machines of one pair of servers
HEAP = "4G"  # enough for such a small world, so there is room for half as many again
IN_SHORT = ["", "flows", "places"]  # groups that show most about areas, for the runs that only differ in who does the work, or when
ONE_AREA = {"the End", "short chains", "raid", "visitors"}  # one machine, or all in one place: no area runs beside another one, so a run proves nothing
PRESSURE = {  # more runs with areas: name -> form and options
    "touches": ("hand", ["--touches"]),
    "stall": ("threads", ["--stall"]),
    "late calls": ("threads", ["--late-calls", "5"]),
}
SITUATIONS = {"far apart": ["--bots", "18"], "one base": ["--bots", "25", "--groups", "1"]}


def register(commands):
    parser = commands.add_parser("check", help=__doc__.split(": ", 1)[1].splitlines()[0])
    parser.add_argument("--world", type=pathlib.Path, default=HOME / "worlds/real-src/world", help="land of a real world")
    parser.add_argument("--places", type=pathlib.Path, default=HOME / "worlds/places.json", help="JSON list of places on it, busiest first")
    parser.add_argument("--before", type=pathlib.Path, help="zip of an older build: compares the speed as well")
    parser.add_argument("--only", default="", help="regular expression for the names of the steps")
    parser.add_argument("--areas", action="store_true", help="check the engine for areas")
    parser.add_argument("--full", action="store_true", help="every machine at all its positions")
    parser.add_argument("--flag", action="append", default=[], help="extra JVM flag for the fork")
    parser.set_defaults(run=run)


def machine_steps(full, arms=("--arms", "S,O"), groups=None):
    """Machines that share a world, in parts that fit into one server. `groups` are the only ones to take."""
    parts = {}
    for machine in machines.load():
        group = parts.setdefault(machine.group, [[]])
        if sum(len(other.copies) if full else 1 for other in group[-1]) >= COPIES:
            group.append([])
        group[-1].append(machine)
    for group, lists in parts.items():
        if groups is not None and group not in groups:
            continue
        for number, part in enumerate(lists, 1):
            only = f"({'|'.join(machine.id for machine in part)})$"
            name = (group or "machines") + (f" {number}" if len(lists) > 1 else "")
            yield name, 2, ["machines", *arms, "--only", only, *([] if full else ["--single"])]


def area_steps(full):
    """Only the form with several threads does everything. All others leave out the restart and the groups that take long and show little about areas."""
    for form in FORMS:
        some = form != "threads" and not full
        for name, servers, arguments in machine_steps(full, ["--arms", "S,O", "--form", form], IN_SHORT if some else None):
            if name not in ONE_AREA:
                yield f"{form}, {name}", servers, [*arguments, *(["--no-restart"] if some else [])]
    for what, (form, options) in PRESSURE.items():
        for name, servers, arguments in machine_steps(full, ["--arms", "S,O", "--form", form], IN_SHORT):
            yield f"{what}, {name}", servers, [*arguments, *options, "--no-restart"]


def steps(args):
    """Name, number of servers, arguments."""
    if args.areas:
        return list(area_steps(args.full))
    land = ["--world", str(args.world), "--places", str(args.places)]
    return [
        ("parity", 2, ["parity", "--arms", "S,O", "--ticks", "3000", "--seeds", "1"]),
        ("real land", 1, ["measure", "--arms", "F", "--bots", "12", "--ticks", "1000", "--warm-up", "300", "--flag=-Dweftfabric.all=verify", *land]),
        ("verify", 1, ["verify"]),
        *machine_steps(args.full),
        ("inside", 1, ["ingame"]),
    ]


class Room:
    """Places for servers. A step takes all it needs at once, so two of them never wait for each other."""

    def __init__(self, places):
        self.free = places
        self.changed = threading.Condition()

    def take(self, number):
        with self.changed:
            self.changed.wait_for(lambda: self.free >= number)
            self.free -= number

    def give(self, number):
        with self.changed:
            self.free += number
            self.changed.notify_all()


def call(arguments, file, cores=None):
    """Runs one command of the test kit and returns its exit code and what it printed."""
    command = [*(["taskset", "-c", cores] if cores else []), sys.executable, sys.argv[0], *arguments]
    small = {} if cores else {"WEFT_TESTKIT_HEAP": HEAP}
    code = subprocess.run(command, stdout=file.open("w"), stderr=subprocess.STDOUT, env=os.environ | small).returncode
    return code, file.read_text()


def switched_off(text):
    """Features that are off on the real land although nobody wants that: a mod has changed, or a handler was not read yet."""
    found = FOLDER.search(text)
    if not found:
        return ["no run folder"]
    lines = (pathlib.Path(found[1]) / "weft-fabric/features.txt").read_text().splitlines()
    return [line for line in lines if re.match(r"[a-z-]+: off", line) and line.split(":")[0] not in MAY_BE_OFF]


def one_step(name, servers, arguments, folder, room):
    room.take(servers)
    started = time.monotonic()
    try:
        file = folder / f"{re.sub('[ ,]+', '-', name)}.txt"
        code, text = call(arguments, file)
    finally:
        room.give(servers)
    off = switched_off(text) if name == "real land" and not code else []
    lines = text.strip().splitlines()
    print(f"{'FAILED' if code or off else 'ok    '}  {name:21} {time.monotonic() - started:4.0f} s  {(lines or ['no output'])[-1][:150]}", flush=True)
    for line in off or ([f"all of it is in {file}", *lines[-SHOWN:-1]] if code else []):
        print(f"          {line[:220]}")
    return not code and not off


def halves():
    """The processors in two halves. A core and its second thread stay together."""
    half = os.cpu_count() // 2
    return [",".join(str(core + shift) for core in part for shift in (0, half)) for part in (range(half // 2), range(half // 2, half))]


def speed(args, folder, builds):
    """Two builds, {name: options of `measure`}, side by side. Returns rows for the table, and whether both runs were right."""
    rows, right = [], True
    for number, (situation, bots) in enumerate(SITUATIONS.items()):
        cores = halves()[::-1 if number % 2 else 1]
        common = ["measure", "--arms", "F", "--ticks", "1000", "--warm-up", "600", *bots, "--world", str(args.world), "--places", str(args.places)]
        with concurrent.futures.ThreadPoolExecutor(2) as pool:
            runs = [pool.submit(call, [*common, *more], folder / f"{situation.replace(' ', '-')}-{build.replace(' ', '-')}.txt", place)
                    for (build, more), place in zip(builds.items(), cores)]
        right &= not any(run.result()[0] for run in runs)
        found = [AVERAGE.search(run.result()[1]) for run in runs]
        rows.append([situation, *(f"{times[1]} ms (P95 {times[2]})" if times else "no result" for times in found)])
    return rows, right


@report.command("check")
def run(args):
    folder = setting_path("results") / f"check-{time.strftime('%m%d-%H%M%S')}"
    folder.mkdir(parents=True)
    flags = [f"--flag={flag}" for flag in args.flag]
    chosen = [step for step in steps(args) if re.search(args.only, step[0])]
    room = Room(max(2, SETTINGS["parallel_servers"] * 3 // 2))
    with concurrent.futures.ThreadPoolExecutor(len(chosen) or 1) as pool:
        passed = list(pool.map(lambda step: one_step(step[0], step[1], [*step[2], *flags], folder, room), chosen))
    builds = {}
    if args.areas:
        builds = {"one thread": flags, "threads": [*(f"--flag={flag}" for flag in form_flags("threads")), *flags]}
    elif args.before:
        builds = {"before": ["--overlay", str(args.before)], "now": flags}
    rows, right = speed(args, folder, builds) if builds and re.search(args.only, "speed") else ([], True)
    if rows:
        report.table(["ticks", *builds], rows)
    return report.save("check", all(passed) and (right or not args.areas), steps=[step[0] for step in chosen], speed=rows, folder=str(folder))
