"""world: generates the test world once. All other commands work on copies of it."""
import json

from . import probe, report, rundir, testworld
from .arms import ARMS
from .server import Server, ServerProblem

MARGIN = 3  # chunks around each area, so that nothing has to be generated when somebody walks over the edge
MINUTES = 20


def register(commands):
    world = commands.add_parser("world", help="generate the test world with stock Fabric (once)")
    world.set_defaults(run=run_world)


def find_village(arm):
    folder = rundir.create("world-village", arm=arm, properties=testworld.PROPERTIES)
    with Server(folder, arm) as server:
        server.wait_ready()
        found = server.ask("locate structure #minecraft:village", r"is at \[(-?\d+), ~, (-?\d+)\]", timeout=120)
    return [int(found.group(1)), int(found.group(2))]


@report.command("world")
def run_world(args):
    if testworld.FOLDER.exists():
        print(f"the test world exists already: {testworld.FOLDER}")
        return 0
    arm = ARMS["S"]
    place = testworld.layout(find_village(arm))
    scenario = {
        "seed": testworld.SEED, "ticks": 200, "generate": True,
        "areas": [testworld.wider(area, MARGIN) for area in place["areas"]],
        "commands": {1: testworld.building(place)},
    }
    folder = probe.create("world", arm, scenario, properties=testworld.PROPERTIES)
    with probe.server(folder, arm) as server:
        probe.wait(server, MINUTES * 60)
    if server.process.returncode != 0:
        raise ServerProblem(f"the server in {folder} ended with code {server.process.returncode}, so the saved world may be incomplete")
    result = probe.result(folder)
    failed = result["failedCommands"]
    if failed:
        print("these commands failed:", *failed, sep="\n  ")
    else:
        testworld.FOLDER.parent.mkdir(exist_ok=True)
        (folder / "world/about.json").write_text(json.dumps(place) + "\n")
        rundir.clone(folder / "world", testworld.FOLDER)
        print(f"test world: {testworld.FOLDER}")
    return report.save("world", not failed, world=testworld.NAME, seconds=result["seconds"], failedCommands=failed, folder=str(folder))
