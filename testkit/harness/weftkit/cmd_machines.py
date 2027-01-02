"""machines: builds redstone, farms and duplication tricks in many places and directions on two arms and compares every event."""
import collections
import itertools
import json
import random
import re
import time

from . import machines, probe, report, rundir, voidworld
from .compare import readable, two_arms
from .plot import Plot

MINUTES = 20
FULL_EVERY = 20
PITCH = 16  # chunks between two machines, so that each is an area of its own for the threads
ROOMY = {"spawning", "far mobs"}  # only every second place, because a player makes monsters appear up to 8 chunks away from him
LAND = 3  # chunks around those that tick: two are complete, one more is asked for the light
FAR = 12  # the same around players, and around a portal that is searched from far away
LEVEL = 96  # a border between two chunk sections
EMPTY_AREA = {"dimension": "minecraft:overworld", "from": [-2000, -2000], "to": [-2000, -2000], "margin": 0}  # if no machine wants to be loaded
SHOWN = 5  # differences that are explained
REST = {"time", "awards", "scoreboard", "storage", "savedData", "statistics", "advancements"}  # parts of ticks.txt that belong to no box
ARM = "first arm", "second arm"
REPEATABLE = ["-Dweftfabric.asked-chunks=false"]  # it lets some chunks stay longer, so nothing could be compared tick by tick
NEXT_HALF = 1_000_003  # far away from the seeds that people choose
MARGIN, LUCK = 1.2, 100  # after a sudden end of a free run the second arm may have this many times the wrong items of the first one, and some more


def register(commands):
    parser = commands.add_parser("machines", help="compare redstone, farms and duplication tricks on two arms, event by event")
    parser.add_argument("--arms", type=two_arms, default="S,O", help="for example S,O")
    parser.add_argument("--only", default="", help="regular expression for the ids, for example 'A1$|B'")
    parser.add_argument("--ticks", type=int, help="instead of what the machines need")
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--flag", action="append", default=[], help="extra JVM flag for the arms with the fork")
    parser.add_argument("--single", action="store_true", help="only one copy of each machine, to try a new recipe")
    parser.add_argument("--no-restart", action="store_true", help="leave out the second half, in which each arm goes on with the world of the other one")
    parser.add_argument("--alone", action="store_true", help="the second arm only gets every second machine: for the others it must make no difference")
    parser.add_argument("--free", action="store_true", help="run as on a real server: nothing is repeatable, only the numbered items count")
    parser.add_argument("--crash", action="store_true", help="kill both servers in the middle, start them again and compare the numbered items that were saved")
    parser.add_argument("--trace", type=window, metavar="FROM-TO", help="only print what the first machine does in these ticks on the first arm")
    parser.add_argument("--list", action="store_true", help="only show the machines")
    parser.set_defaults(run=run)


def window(text):
    first, last = map(int, text.split("-"))
    return first, last


def spots():
    """Corners of chunks far enough from each other, nearest first."""
    for ring in itertools.count():
        for i in range(-ring, ring + 1):
            for j in range(-ring, ring + 1):
                if max(abs(i), abs(j)) == ring:
                    yield i, j


def layout(chosen, seed, single=False, ticks=None):
    """Returns (machine, plot) for every copy. The plots hold the commands."""
    ticks = ticks or max((machine.ticks for machine in chosen), default=0)
    free = {True: collections.deque(), False: collections.deque()}
    places = spots()
    copies = []
    for machine in chosen:
        for position, turns in machine.copies[:1] if single else machine.copies:
            tag = f"m{len(copies)}"
            if machine.at:
                dimension, corner = machine.at
                plot = Plot(f"{machine.id} {machine.name}", corner, machine.size, 0, dimension, tag)
            else:
                at_regions = position == "corner of regions"
                while not free[at_regions]:
                    i, j = next(places)
                    if machine.group not in ROOMY or i % 2 == j % 2:
                        free[i % 2 == 0 and j % 2 == 0].append((i * PITCH * 16, j * PITCH * 16))
                x, z = free[at_regions].popleft()
                plot = Plot(f"{machine.id} {machine.name}, {position}, turned {90 * turns}", corner_for(machine, position, turns, x, z), machine.size, turns, machine.dimension, tag)
            plot.number = len(copies)
            plot.restart = ticks
            plot.random.seed(f"{seed} {plot.name}")
            machine.build(plot)
            copies.append((machine, plot))
    return copies


def corner_for(machine, position, turns, x, z):
    """The lowest corner of a machine whose middle is at this position from the corner of a chunk."""
    dx, dz = machines.POSITIONS[position]
    width, height, depth = machine.size
    if turns % 2:
        width, depth = depth, width
    level = LEVEL + 2 if position == "in a chunk" else LEVEL - height // 2
    return x + dx - width // 2, level if machine.level is None else machine.level, z + dz - depth // 2


def chunks_of(plot):
    """The chunks that have to tick: those of the box and of the blocks next to it."""
    low, high = plot.box
    return [(low[axis] - 1) >> 4 for axis in (0, 2)], [(high[axis] + 1) >> 4 for axis in (0, 2)]


def scenario(copies, first, last, seed, *, everything=False, **more):
    """What the probe has to do from one tick to another. The commands keep their ticks, counted from the first one."""
    commands, players, areas, boxes = {}, {}, [], []
    for machine, plot in copies:
        players |= plot.players
        if first > 1 and plot.kept(first):
            commands.setdefault(1, []).extend(plot.kept(first))
        for tick, lines in plot.commands.items():
            if first <= tick <= last:
                commands.setdefault(tick - first + 1, []).extend(lines)
        for place in (plot, *plot.others):
            low, high = place.box
            boxes.append({"name": place.name, "dimension": place.dimension, "from": low, "to": high})
            if machine.loaded or everything:
                low, high = chunks_of(place)
                areas.append({"dimension": place.dimension, "from": low, "to": high, "margin": 0})
    return {"seed": seed, "ticks": last - first + 1, "spareTime": True, "fullEvery": FULL_EVERY, "areas": areas or [EMPTY_AREA], "boxes": boxes,
            "players": players, "commands": commands, **more}


def world(copies):
    """Empty land for these machines."""
    chunks = collections.defaultdict(set)

    def add(dimension, low, high, margin):
        chunks[dimension] |= set(itertools.product(*(range(low[i] - margin, high[i] + margin + 1) for i in range(2))))

    add(EMPTY_AREA["dimension"], EMPTY_AREA["from"], EMPTY_AREA["to"], LAND)
    for _, plot in copies:
        travels = plot.players or plot.others or plot.visits
        places = [(place.dimension, *chunks_of(place)) for place in (plot, *plot.others)]
        places += [(dimension, (x >> 4, z >> 4), (x >> 4, z >> 4)) for dimension, x, z in plot.visits]
        for dimension in {place[0] for place in places} if plot.players else ():
            add(dimension, (0, 0), (0, 0), LAND)  # whoever uses an item in the air makes Chisels & Bits look at block 0, 0, 0
        # whoever changes the dimension looks once more for the ground under the old place, but already in the new dimension
        for dimension, (_, low, high) in itertools.product({place[0] for place in places}, places):
            add(dimension, low, high, FAR if travels else LAND)
    saved = {place: data for _, plot in copies for place, data in plot.saved.items()}
    for dimension, x, z in saved:
        add(dimension, (x, z), (x, z), 0)
    folder = rundir.new_folder("machines-world") / "world"
    voidworld.create(folder, chunks, saved)
    return folder


def run_arms(arms, worlds, plans, group):
    """Runs one scenario per arm, each with its world, and returns the run folders."""
    properties = voidworld.PROPERTIES | machines.PROPERTIES.get(group, {})
    arms = [arm.using(flags=machines.FLAGS.get(group, ())) if arm.overlay else arm for arm in arms]
    folders = [probe.create(f"machines-{arm.name}", arm, plan, world=land, properties=properties) for arm, land, plan in zip(arms, worlds, plans)]
    for folder in folders:
        (folder / "config/scalablelux.properties").write_text("parallelism=1\n")  # then it works in the pools of the game, one task after the other
    for servers in probe.rounds(folders, arms):
        for server in servers:
            probe.wait(server, MINUTES * 60)
    return folders


def read(folder):
    """The hashes of a run as {box: {kind: [one per tick]}}, and what was counted in each box."""
    lines = {}
    with (folder / "weftkit/boxes.txt").open() as file:
        for line in file:
            name, kind, values = line.rstrip("\n").split("\t")
            lines.setdefault(name, {})[kind] = values.split(" ")
    return lines, json.loads((folder / "weftkit/boxes.json").read_text())


def read_rest(folder):
    """What belongs to no machine, such as the weather, raids and the timer of the wandering trader: {(tick, what): hash}."""
    found = {}
    with (folder / "weftkit/ticks.txt").open() as file:
        for line in file:
            _, tick, place, *parts = line.split()
            for part in parts:
                name, _, value = part.partition("=")
                if name in REST:
                    found[int(tick), f"{name} of {place}"] = value
    return found


def first_difference(first, second):
    """The first tick in which one of the hashes differs, and which ones, or None."""
    found = {}
    for kind in first:
        for tick, (a, b) in enumerate(zip(first[kind], second[kind]), 1):
            if a != b:
                found.setdefault(tick, []).append(kind)
                break
    return min(found.items()) if found else None


def own_lines(folder, copy):
    """The lines of the trace that belong to this machine."""
    names = {place.name for place in (copy[1], *copy[1].others)}
    return [line for line in (folder / "weftkit/trace.txt").read_text().splitlines() if line.split("\t")[1] in names]


def explain(arms, copy, tick, seed):
    """Runs one machine alone with the trace and returns the lines to print."""
    land = world([copy])
    plan = scenario([copy], 1, tick, seed, trace={"from": max(1, tick - FULL_EVERY), "to": tick})
    folders = run_arms(arms, [land] * len(arms), [plan] * len(arms), copy[0].group)
    traces = [own_lines(folder, copy) for folder in folders]
    before = []
    for left, right in itertools.zip_longest(*traces, fillvalue=""):
        if left.split("\t")[:3] != right.split("\t")[:3]:  # the fork may get to the same event through other methods
            return [*(f"  both: {readable(line)}" for line in before), f"  {arms[0].name}: {readable(left)}", f"  {arms[1].name}: {readable(right)}"]
        before = [*before[-2:], left]
    return ["  alone this machine is the same on both arms, so it depends on something outside of it"]


class Result:
    """What came out of one group of machines."""

    def __init__(self, copies, free=False, alone=False):
        self.copies = copies
        self.free = free
        self.alone = alone  # then the second arm has fewer players, and only the machines can be compared
        self.idle = {}  # name -> what the first arm counted
        self.different = {}  # name -> (tick, hashes)
        self.rest = None  # the first difference outside of the machines: (tick, what)
        self.failed = set()  # commands
        self.items = {}  # name -> what is wrong with its numbered items
        self.gone = collections.Counter()  # (id, arm) -> how many were destroyed by machines that may do that
        self.folders = []

    def add(self, folders, offset, working):
        self.folders += map(str, folders)
        unsure = {command for _, plot in self.copies for command in plot.unsure}
        self.failed.update(command for folder in folders for command in probe.result(folder)["failedCommands"] if command not in unsure)
        holders = [self.count_numbers(folder / "weftkit", offset, arm) for arm, folder in enumerate(folders)]
        if self.free:
            return
        results = [read(folder) for folder in folders]
        if not self.alone and not self.rest:
            first, second = map(read_rest, folders)
            tick, what = min((key for key in first if first[key] != second.get(key)), default=(None, None))
            self.rest = tick is not None and (tick + offset, what) or None
        for machine, plot in self.copies:
            for place in (plot, *plot.others):
                difference = first_difference(*(lines[place.name] for lines, _ in results))
                if difference and not machine.changes and plot.name not in self.different:
                    self.different[plot.name] = difference[0] + offset, difference[1]
            seen = [machines.seen(counted[plot.name], [counted[other.name] for other in plot.others], held[plot.name]) for (_, counted), held in zip(results, holders)]
            if working and not all(map(machine.works, seen)):
                self.idle[plot.name] = seen[0]

    def count_numbers(self, folder, offset, arm):
        """There must never be more of a numbered item than in the beginning, and never less, see `loses` and `away`. Returns who has them at the end."""
        places = json.loads((folder / "numbers.json").read_text())
        most, least, last, start = {}, {}, {}, {}
        for line in (folder / "numbers.txt").read_text().splitlines():
            tick, number, total = map(int, line.split())
            last[number] = total, tick + offset
            start.setdefault(number, total)
            if number not in most or total > most[number][0]:
                most[number] = last[number]
            if number not in least or total < least[number][0]:
                least[number] = last[number]
        holders = collections.defaultdict(collections.Counter)
        end = offset + json.loads((folder / "result.json").read_text())["ticks"]
        for machine, plot in self.copies:
            for number, count in plot.come(end).items():
                found = places.get(str(number), {})
                for place, some in found.items():
                    holders[plot.name][place.split(" ")[1]] += some
                total, tick = most.get(number, (0, 0))
                rest, since = last.get(number, (0, 0))
                fewest, gone = least.get(number, (0, 0))
                if total > count:
                    self.complain(plot, arm, f"{total} instead of {count} of number {number} in tick {tick}, at the end {found}")
                elif machine.loses:
                    self.gone[machine.id, arm] += (start.get(number, 0) if offset else count) - rest
                elif rest < count:
                    self.complain(plot, arm, f"{rest} instead of {count} of number {number} since tick {since}")
                elif fewest < count and machine.loaded and not machine.away:
                    self.complain(plot, arm, f"for a while only {fewest} instead of {count} of number {number}, in tick {gone}")
        return holders

    def complain(self, plot, arm, text):
        self.items.setdefault(plot.name, []).append(f"{ARM[arm]}: {text}")

    def loses_more(self):
        """In a free run the second arm must not destroy more than the first one. Otherwise they are compared event by event anyway."""
        return self.free and any(self.gone[name, 1] > self.gone[name, 0] * MARGIN + LUCK for name, _ in list(self.gone))

    def rows(self):
        for machine, group in itertools.groupby(self.copies, key=lambda copy: copy[0]):
            names = [plot.name for _, plot in group]
            yield [machine.id, machine.name, len(names), sum(name not in self.idle for name in names), sum(name not in self.different for name in names),
                   sum(sum(plot.numbers.values()) for _, plot in self.copies if plot.name in names), sum(len(self.items.get(name, ())) for name in names),
                   self.gone[machine.id, 0], self.gone[machine.id, 1]]


def run_group(arms, copies, args):
    chosen = [copies, copies[::2]] if args.alone else [copies, copies]
    result = Result(chosen[1], args.free, args.alone)
    ticks = args.ticks or max(machine.ticks for machine, _ in copies)
    land = world(copies)
    group = copies[0][0].group
    folders = run_arms(arms, [land] * len(arms), [scenario(some, 1, ticks, args.seed, free=args.free) for some in chosen], group)
    result.add(folders, 0, working=True)
    if not args.no_restart and not result.different:
        worlds = [folder / "world" for folder in reversed(folders)]
        # With the same seed an item of the second half could get the identity of one from the first half, and the game refuses it then.
        plans = [scenario(some, ticks + 1, 2 * ticks, args.seed + NEXT_HALF, free=args.free) for some in chosen]
        result.add(run_arms(arms, worlds, plans, group), ticks, working=False)
    return result, ticks


def killed(arms, copies, args, **more):
    """Kills the servers in the middle and starts them again. Returns the tick, their folders, and where the numbered items of each arm were before and after that."""
    ticks = args.ticks or max(machine.ticks for machine, _ in copies)
    tick = random.Random(args.seed).randrange(ticks // 2, ticks)
    plan = scenario(copies, 1, ticks, args.seed, free=args.free, die=tick, **more)
    plan["commands"].setdefault(tick * 2 // 3, []).append("save-all")  # players are only saved here and when they leave
    group = copies[0][0].group
    folders = run_arms(arms, [world(copies)] * len(arms), [plan] * len(arms), group)
    census = {**scenario(copies, 1, 1, args.seed, everything=True, free=args.free), "commands": {}}
    again = run_arms(arms, [folder / "world" for folder in folders], [census] * len(arms), group)
    return tick, folders, *([json.loads((folder / "weftkit/numbers.json").read_text()) for folder in some] for some in (folders, again))


def crash_after_saving(arms, copies, args):
    """If a server saves everything and dies at once, nothing may be missing or doubled. Returns the tick, and for each arm its folder and {name: [what is wrong]}."""
    tick, folders, before, after = killed(arms, copies, args, saveFirst=True)
    found = []
    for folder, old, new in zip(folders, before, after):
        wrong = {}
        for machine, plot in copies:
            for number, count in plot.numbers.items():
                was, now = old.get(str(number), {}), new.get(str(number), {})
                # what somebody has at the cursor or in an open screen is not saved, and a chunk or player that was not there is there now
                sure = 0 if machine.loses else sum(some for place, some in was.items() if place.split(" ")[1] not in ("cursor", "screen"))
                if not sure <= sum(now.values()) <= count:
                    wrong.setdefault(plot.name, []).append(f"{sum(now.values())} instead of {count} of number {number}, before it was {was}, now it is {now}")
        found.append((folder, wrong))
    return tick, found


def crash_group(arms, copies, args):
    """Kills the servers in the middle and counts what is on the disk. Returns the tick, the rows of the table and whether it is right.

    Chunks and players are saved at different times, so some items are lost or doubled on every server. In a repeatable run both
    arms have to save the same things in the same ticks. In a free run the second arm must not be worse than the first one.
    """
    tick, _, _, saved = killed(arms, copies, args)
    rows, right, sums = [], True, collections.Counter()
    for machine, members in itertools.groupby(copies, key=lambda copy: copy[0]):
        numbers = {number: count for _, plot in members for number, count in plot.come(tick).items()}
        if not numbers:
            continue
        wrong = []
        for arm, places in zip(arms, saved):
            missing = [count - sum(places.get(str(number), {}).values()) for number, count in numbers.items()]
            wrong += [sum(max(0, -less) for less in missing), sum(max(0, less) for less in missing)]
            sums[arm.name, "doubled"] += wrong[-2]
            sums[arm.name, "lost"] += wrong[-1]
        different = sum(saved[0].get(str(number)) != saved[1].get(str(number)) for number in numbers)
        right &= args.free or not different
        rows.append([machine.id, machine.name, sum(numbers.values()), *wrong, different])
    if args.free:
        first, second = (arm.name for arm in arms)
        right = all(sums[second, kind] <= sums[first, kind] * MARGIN + LUCK for kind in ("doubled", "lost"))
    return tick, rows, right


def run(args):
    chosen = [machine for machine in machines.load() if re.match(args.only, machine.id)]
    if args.list:
        report.table(["id", "machine", "size", "ticks", "copies", "group"],
                     [[machine.id, machine.name, "x".join(map(str, machine.size)), machine.ticks, len(machine.copies), machine.group] for machine in chosen])
        return 0
    if args.alone:
        args.no_restart = True  # each arm would go on with a world in which the other one has built something else
    voidworld.make_template()
    flags = args.flag if args.free else [*REPEATABLE, *args.flag]
    arms = [arm.using(flags=flags) if arm.overlay else arm for arm in args.arms]
    if args.trace:
        copy = layout(chosen[:1], args.seed, single=True)[0]
        plan = scenario([copy], 1, args.trace[1], args.seed, trace=dict(zip(("from", "to"), args.trace)))
        folder, = run_arms(arms[:1], [world([copy])], [plan], copy[0].group)
        print(*map(readable, own_lines(folder, copy)), sep="\n")
        return 0
    if args.crash:
        return crash(arms, chosen, args)
    names = ",".join(arm.name for arm in arms)
    rows, passed, details = [], True, []
    for group in sorted({machine.group for machine in chosen}):
        copies = layout([machine for machine in chosen if machine.group == group], args.seed, args.single, args.ticks)
        started = time.monotonic()
        result, ticks = run_group(arms, copies, args)
        print(f"{group or 'common world'}: {len(copies)} machines, {ticks} ticks, {time.monotonic() - started:.0f} s", flush=True)
        for command in sorted(result.failed):
            print(f"  this command failed: {command}")
        for name, counted in list(result.idle.items())[:SHOWN]:
            print(f"  {name} did not do its work: {({part: dict(numbers) for part, numbers in counted.items()})}")
        for name, wrong in list(result.items.items())[:SHOWN]:
            print(f"  {name}: {len(wrong)} numbered items are wrong: {'; '.join(wrong[:SHOWN])}")
        different = sorted(result.different.items(), key=lambda entry: entry[1])
        for name, (tick, kinds) in different[:SHOWN]:
            print(f"  {name}: {', '.join(kinds)} differ from tick {tick}")
        if result.rest:
            print(f"  outside of the machines: {result.rest[1]} differs from tick {result.rest[0]}")
        if different and different[0][1][0] <= ticks:
            name, (tick, _) = different[0]
            print(*explain(arms, next(copy for copy in copies if copy[1].name == name), tick, args.seed), sep="\n")
        rows += result.rows()
        details += result.folders
        passed &= not (result.failed or result.idle or result.different or result.rest or result.items or result.loses_more())
    head = ["id", "machine", "copies", "worked", "equal", "numbered items", "wrong", *(f"{arm.name}{number} destroyed" for number, arm in enumerate(arms, 1))]
    report.table(head, rows)
    return report.save(f"machines-{names}", passed, arms=names, seed=args.seed, machines=[dict(zip(head, row)) for row in rows], folders=details)


def crash(arms, chosen, args):
    first, second = (arm.name for arm in arms)
    rows, passed = [], True
    for group in sorted({machine.group for machine in chosen}):
        copies = layout([machine for machine in chosen if machine.group == group], args.seed, args.single, args.ticks)
        if any(plot.numbers for _, plot in copies):
            tick, found = crash_after_saving(arms, copies, args)
            print(f"{group or 'common world'}: {len(copies)} machines, everything saved and killed after tick {tick}", flush=True)
            for arm, (_, wrong) in zip(arms, found):
                shown = [f"{name}: {len(lines)} numbered items are wrong: {lines[0]}" for name, lines in list(wrong.items())[:SHOWN]]
                print(f"  {arm.name}: {len(wrong)} machines have wrong numbered items", *shown, sep="\n    ", flush=True)
                passed &= not wrong
            tick, found, right = crash_group(arms, copies, args)
            print(f"{group or 'common world'}: {len(copies)} machines, killed after tick {tick}", flush=True)
            rows += found
            passed &= right
    head = ["id", "machine", "numbered items", f"{first} doubled", f"{first} lost", f"{second} doubled", f"{second} lost", "saved in another place"]
    report.table(head, rows)
    return report.save(f"machines-crash-{first},{second}", passed, arms=f"{first},{second}", seed=args.seed, free=args.free, machines=[dict(zip(head, row)) for row in rows])
