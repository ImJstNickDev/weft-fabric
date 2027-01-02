"""faults: a turn does what it must never do, and the engine for areas has to end it well (docs/threads.md). The mod of testkit/faults provokes it."""
import concurrent.futures
import json
import subprocess

from . import report, rundir
from .arms import ARMS
from .server import Server, ServerProblem
from .settings import ROOT

JAR = ROOT / "testkit/faults/build/libs/weft-testkit-faults.jar"
ACCEPTED, STOPPED = "config/weft-fabric/accepted-worlds-areas.txt", "config/weft-fabric/areas-stopped.txt"
EXIT_CODE = 75
FIRST_TICK = 600  # until then the player and the mobs have to be there
PLACES = [8, 1008]  # two areas

HARMLESS = ["KNOWN_CALL", "MISSING_CHUNK", "FOREIGN_CHUNK", "TELEPORT", "COMMAND", "FUNCTION", "GAME_RULE", "SLEEPERS", "PLAYER_MOVES", "TASK"]
SURPRISES = ["LOCK"]
DAMAGES = ["BLOCK", "BLOCK_ENTITY", "NEW_ENTITY", "MOVED_ENTITY", "SCHEDULED_TICK", "SENT_BLOCK", "HURT", "TRANSACTION", "WAITING_TURN", "SECOND_TURN", "FORGOTTEN_TURN",
           "NOTE", "SAME_UUID", "REMOVED_ENTITY"]  # the last one takes away the mob that the others need
# These need a server each, and the file says this about them.
ENDS = {
    "BROKEN_ENTITY": "Not everything could be saved. ",  # all but this entity
    "CRASH": "After that everything was saved.",
    "STUCK": "The tick with the fault did not end within 10 seconds. The program ends now without saving.",
}


def register(commands):
    parser = commands.add_parser("faults", help="provoke every fault of the engine for areas and check what it does about it")
    parser.add_argument("--form", default="threads", choices=["one", "shuffled", "hand", "threads"])
    parser.set_defaults(run=run)


def start(folder, arm, faults=()):
    return Server(folder, arm, heap="5G", flags=[f"-Dweftkit.faults={','.join(faults)}", f"-Dweftkit.faults.tick={FIRST_TICK}"])


def populate(server, more_tags):
    """A player who is an operator, and in both areas a mob that does everything and suffers everything, between two others."""
    for x in PLACES:
        server.say(f"forceload add {x} 8")
        for tags in ([], ["weft_actor", *more_tags], []):
            server.ask(f"summon cow {x} -60 8 {{Tags:{json.dumps(tags)},NoAI:1b,PersistenceRequired:1b}}", "Summoned new Cow", 60)
    server.say("player b1 spawn at 8 -60 12 facing 0 0 in minecraft:overworld in creative")
    server.ask("op b1", "Made b1 a server operator", 60)


def provoke(folder, arm, faults, more_tags=()):
    """Runs until the last fault has ended the server. Returns what is wrong with that end."""
    with start(folder, arm, faults) as server:
        server.wait_ready()
        populate(server, more_tags)
        server.ask("weft areas", "Areas run side by side")
        try:
            code = server.process.wait(300)
        except subprocess.TimeoutExpired:
            raise ServerProblem(f"the server in {folder} goes on, although {faults[-1]} has to end it") from None
    return [] if code == EXIT_CODE else [f"{faults[-1]}: the server ended with {code}"]


def problems_of(result):
    """What the engine did about a fault, compared with docs/threads.md."""
    name = result["fault"]
    expected = {
        "outcome": "the turn went on", "stopped": name not in HARMLESS, "inOrder": True,
        "withoutTurn": int(name == "SECOND_TURN"), "withSecondTurn": int(name == "FORGOTTEN_TURN"),  # both lie about the turn of somebody
        "areasInNextTick": name in HARMLESS, "areasAfterwards": True,  # the last fault has none of these two
    }
    if name == "REMOVED_ENTITY":  # who is gone has no turn any more, if it did not have it before
        del expected["withoutTurn"]
    wrong = [f"{name}: {key} is {result[key]}" for key, value in expected.items() if result.get(key, value) != value]
    # whoever changes something in another area often reads the chunk first, and that is a surprise of its own
    if (result["damages"] > 0) != (name in DAMAGES) or (result["surprises"] > 0) != (name in SURPRISES) and name not in DAMAGES:
        wrong.append(f"{name}: {result['surprises']} surprises and {result['damages']} damages")
    return wrong


def expect(text, *parts):
    return [f"missing: {part}" for part in parts if part not in text]


def one_after_the_other(arm):
    """All faults in one server. After each of them but the last one the mod lets the areas start again."""
    folder = rundir.create("faults", arm=arm, extra_mods=[JAR])
    (folder / "weftkit").mkdir(exist_ok=True)  # the mod writes its results there
    faults = [*HARMLESS, *SURPRISES, *DAMAGES]
    problems = provoke(folder, arm, faults)
    results = json.loads((folder / "weftkit/faults.json").read_text())
    problems += [f"{name} did not happen" for name in faults if name not in [result["fault"] for result in results]]
    problems += [problem for result in results for problem in problems_of(result)]
    problems += expect((folder / "console.log").read_text(), "b1 reads: weft-fabric: something unexpected happened", "b1 reads: weft-fabric: two areas may have changed the same thing")
    return folder, problems + expect((folder / STOPPED).read_text(), "Fault B", "After that everything was saved.")


def ask_again(folder, arm, *questions):
    """Starts the same server once more. Each question is a command with its answer."""
    with start(folder, arm) as server:
        server.wait_ready()
        for command, answer in questions:
            server.ask(command, answer)
        return server.stop()


def way_back(folder, arm):
    """The file keeps it on one thread. Without the file the world has to be accepted. Then areas run until the command comes."""
    codes = [ask_again(folder, arm, ("weft areas", "One thread does everything: the file .* is there"))]
    (folder / STOPPED).unlink()
    accepted = (folder / ACCEPTED).read_text()
    (folder / ACCEPTED).write_text("")
    codes.append(ask_again(folder, arm, ("weft areas", "One thread does everything: nobody has agreed to it for this world yet")))
    (folder / ACCEPTED).write_text(accepted)
    codes.append(ask_again(
        folder, arm, ("weft areas", "Areas run side by side"), ("weft areas off", "From the next loop on one thread does everything"),
        ("weft areas", "One thread does everything: Server has turned the areas off")))
    return [f"the server ended with {code}" for code in codes if code] + ([f"{STOPPED} is there again"] if (folder / STOPPED).exists() else [])


def with_an_end(arm, fault, text):
    folder = rundir.create(f"faults-{fault.lower()}", arm=arm, extra_mods=[JAR])
    problems = provoke(folder, arm, [fault], ["weft_broken"] if fault == "BROKEN_ENTITY" else [])
    return folder, problems + expect((folder / STOPPED).read_text(), "Fault B", text)


@report.command("faults")
def run(args):
    if not JAR.exists():
        raise SystemExit(f"{JAR} is missing: run ./gradlew :testkit:faults:assemble")
    arm = ARMS["O"].using(flags=("-Dweftfabric.areas=true", f"-Dweftfabric.areas.form={args.form}"))
    with concurrent.futures.ThreadPoolExecutor(len(ENDS)) as pool:
        steps = {fault: pool.submit(with_an_end, arm, fault, text) for fault, text in ENDS.items()}
        folder, problems = one_after_the_other(arm)
        steps = {"one after the other": (folder, problems), "the way back": (folder, way_back(folder, arm))} | {fault: step.result() for fault, step in steps.items()}
    for name, (folder, problems) in steps.items():
        print(f"{name}: {len(problems) or 'no'} problems ({folder})", *problems, sep="\n  ")
    return report.save("faults", not any(problems for _, problems in steps.values()), form=args.form, problems={name: problems for name, (_, problems) in steps.items()})
