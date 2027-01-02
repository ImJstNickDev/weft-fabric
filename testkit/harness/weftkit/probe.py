"""Runs a scenario: a server with the agent and the test mod from testkit/agent and testkit/probe."""
import contextlib
import fcntl
import json
import subprocess

from . import engine, rundir
from .server import Server, ServerProblem
from .settings import HOME, ROOT, SETTINGS

AGENT = ROOT / "testkit/agent/build/libs/weft-testkit-agent.jar"
MOD = ROOT / "testkit/probe/build/libs/weft-testkit-probe.jar"
KILLED = 137  # how a server ends whose scenario says `die`


def create(label, arm, scenario, *, world=None, properties=None):
    """Returns a new run folder with everything in it. The scenario format is in testkit/README.md."""
    for jar in (AGENT, MOD):
        if not jar.exists():
            raise SystemExit(f"{jar} is missing: run ./gradlew build")
    folder = rundir.create(label, arm=arm, world=world, extra_mods=[MOD], properties=properties)
    (folder / "weftkit").mkdir()
    rundir.clone(AGENT, folder / "weftkit")
    (folder / "weftkit/scenario.json").write_text(json.dumps(scenario, indent=1) + "\n")
    return folder


def server(folder, arm, *, ledger=False):
    scenario = json.loads((folder / "weftkit/scenario.json").read_text())
    agent = f"weftkit/{AGENT.name}"
    # free: the seeds come from the clock, as on a real server
    wanted = {"ledger": ledger, "stall": arm.form and scenario.get("stall"), "touches": arm.form and scenario.get("touches"), "free": scenario.get("free")}
    words = [word for word, on in wanted.items() if on]
    if words == ["free"]:
        return Server(folder, arm, flags=[f"-Xbootclasspath/a:{agent}"])  # only there for the classes that the probe uses
    return Server(folder, arm, flags=[f"-javaagent:{agent}" + (f"={','.join(words)}" if words else "")])


@contextlib.contextmanager
def together(folders, arms, *, ledger=False):
    """Starts one server per folder. Only one caller collects slots at a time: two half-started pairs would wait for each other."""
    slots = HOME / "slots"
    slots.mkdir(parents=True, exist_ok=True)
    with contextlib.ExitStack() as stack:
        with (slots / "pair").open("w") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX)
            servers = [stack.enter_context(server(folder, arm, ledger=ledger)) for folder, arm in zip(folders, arms)]
        yield servers


def rounds(folders, arms, *, ledger=False):
    """Starts all servers at once and yields them, or one after the other on a computer without room for so many."""
    if SETTINGS["parallel_servers"] < len(arms):
        for folder, arm in zip(folders, arms):
            with server(folder, arm, ledger=ledger) as alone:
                yield [alone]
    else:
        with together(folders, arms, ledger=ledger) as servers:
            yield servers


def wait(server, timeout, output="result.json"):
    """Waits until the scenario has stopped the server and returns the path of its output."""
    try:
        code = server.process.wait(timeout)
    except subprocess.TimeoutExpired:
        raise ServerProblem(f"the scenario did not end within {timeout} s\n{server.tail()}") from None
    if server.stopped_because:
        raise ServerProblem(f"stopped the test: {server.stopped_because}")
    file = finished(server.folder, output)
    killed = json.loads((server.folder / "weftkit/scenario.json").read_text()).get("die")
    if code != (KILLED if killed else 0):
        raise ServerProblem(f"the server in {server.folder} ended with code {code} after the scenario")
    return file


def finished(folder, output="result.json"):
    file = folder / "weftkit" / output
    if not file.exists():
        reasons = [line for line in (folder / "console.log").read_text(errors="replace").splitlines() if "weft-testkit: " in line]
        reasons += filter(None, [engine.why_stopped(folder)])
        raise ServerProblem("\n".join([f"the scenario broke off, see {folder / 'console.log'}", *reasons]))
    return file


def result(folder):
    return json.loads(finished(folder).read_text())
