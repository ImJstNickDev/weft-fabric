"""Runs with areas (docs/threads.md): the options that several commands have, and what the engine and the search for races left in the run folder."""
import dataclasses

from .arms import ARMS, FORMS
from .names import translate
from .settings import ROOT

STOPPED = "config/weft-fabric/areas-stopped.txt"  # the engine writes it when something happened that must never happen
MAY_BE_SHARED = ROOT / "testkit/sharedstate/fields.tsv"  # its rows with this treatment say why it does not matter who was first
HARMLESS = "harmless", "already safe", "quiet", "off"  # with the last two nobody reads it while areas run
NAMELESS = "unknown collection"  # one that no watched field holds, or no longer
INSIDE = "java.util.", "java.lang.Iterable.", "it.unimi.dsi.fastutil."  # the code of a collection, not of who uses it
OURS = "weftfabric.testkit."  # the tables of the test kit have locks, and no server has them
FRAMES = 8  # of each stack


def add_form(parser):
    parser.add_argument("--form", choices=FORMS, help="the second arm runs areas in this form (docs/threads.md), the same as the arms R1, Rs, Rh and Rn")


def add_pressure(parser):
    parser.add_argument("--stall", action="store_true", help="area threads sleep for up to a millisecond now and then, where that can show a mistake")
    parser.add_argument("--late-calls", type=int, default=0, metavar="N", help="one in N changes of a stack of items stops in the middle of its turn for a late call, which moves items of other areas")
    parser.add_argument("--touches", action="store_true", help="look for everything that two areas touch in the same round while one of them changes it. Without the restart")


def arms(args):
    """The two arms of the command line. A form takes the place of the second one."""
    first, second = args.arms
    return [first, ARMS[FORMS[args.form]] if args.form else second]


def pressure(args, form):
    """The part of the scenario that puts the engine under pressure. An option that would do nothing is an error."""
    for wanted, name, forms in ((args.stall, "--stall", ("hand", "threads")), (args.late_calls, "--late-calls", FORMS), (args.touches, "--touches", ("one", "shuffled", "hand"))):
        if wanted and form not in forms:
            raise SystemExit(f"{name} only works with the forms {', '.join(forms)}")
    return {"stall": args.stall, "lateCalls": args.late_calls, "touches": args.touches}


def why_stopped(folder):
    """What the engine wrote down when it ended the running side by side, or None."""
    file = folder / STOPPED
    if not file.exists():
        return None
    reasons = [line for line in file.read_text().splitlines() if line.strip() and not line.startswith("#")]
    return f"the areas were stopped: {(reasons or ['no reason'])[0]} ({file})"


def summary(counts):
    """One line about what the engine did, from result.json."""
    return (f"{counts['forks']} forks with {counts['rounds']} rounds: {counts['turns']} turns beside others, {counts['aloneTurns']} alone, "
            f"{counts['lateCalls']} late calls, {counts['endings']} of them by turns that stayed alone afterwards")


@dataclasses.dataclass(frozen=True)
class Race:
    field: str  # as the running game calls it
    times: int  # in all objects of this field
    round: int
    uses: tuple  # (who and what, stack) of both areas. The first one is empty if nobody watched the field yet.

    @property
    def is_complete(self):
        return bool(self.uses[0][0])

    def why_harmless(self):
        if self.field != NAMELESS:
            return reason(translate(self.field))
        # nobody knows whose collection it is, so each method that uses it needs a row
        users = [user(translate(stack)) for _, stack in self.uses]
        if not self.is_complete or not all(users):
            return None
        reasons = ["the test kit itself" if name.startswith(OURS) else reason(f"{name}()") for name in users]
        return reasons[0] if all(reasons) else None

    def __str__(self):
        lines = [f"{translate(self.field)}, {self.times} times, here in round {self.round}"]
        for who, stack in self.uses:
            frames = translate(stack).split(" < ")[:FRAMES]
            lines += [f"    {who}", *(f"      at {frame}" for frame in frames)] if who else ["    the first area was not seen"]
        return "\n".join(lines)


def user(stack):
    """The first method of a stack that is not part of a collection, or None."""
    return next((frame for frame in stack.split(" < ") if frame and not frame.startswith(INSIDE)), None)


def reason(name):
    """Why it does not matter that areas share this field or method, or None."""
    owner, _, member = name.rpartition(".")
    return may_be_shared().get((owner, member)) or may_be_shared().get((owner, "*"))


def races(folder):
    """What two areas touched in the same round, see Races in the agent."""
    found = []
    for line in (folder / "weftkit/races.txt").read_text().splitlines():
        field, times, number, *uses = line.split("\t")
        found.append(Race(field, int(times), int(number), ((uses[0], uses[1]), (uses[2], uses[3]))))
    return found


_shared = {}


def may_be_shared():
    """{(class, field): reason} with the names of Mojang."""
    if not _shared:
        for line in MAY_BE_SHARED.read_text().splitlines():
            if line and not line.startswith("#"):
                owner, field, treatment, reason, *_ = line.split("\t")
                if treatment in HARMLESS:
                    _shared[owner, field] = reason
    return _shared
