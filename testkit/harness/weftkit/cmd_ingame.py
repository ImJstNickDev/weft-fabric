"""ingame: tests that need the real classes of the game with all mixins in them. They run inside of a server, see testkit/ingame."""
import re

from . import rundir
from .arms import ARMS
from .server import Server
from .settings import ROOT

RESULT = re.compile(r"\[ingame\] (\S+): (passed|FAILED), (.*(?:\n(?!\[|\s+at ).*)*)")
NEEDS_A_LOGIN = [r"^LuckPerms-"]  # the players of the tests come without one, and this mod throws them out


def register(commands):
    ingame = commands.add_parser("ingame", help="run the tests of testkit/ingame inside of a server")
    ingame.add_argument("--steps", type=int, default=30000, help="random events for watched-entities")
    ingame.add_argument("--seed", type=int, default=1)
    ingame.add_argument("--all-mods", action="store_true", help="with the whole mod list, except LuckPerms, instead of Fabric API alone")
    ingame.add_argument("--flag", action="append", default=[], help="extra JVM flag, for example --flag=-Dweftfabric.watched-entities=verify")
    ingame.set_defaults(run=run_ingame)


def test_mod():
    found = sorted((ROOT / "testkit/ingame/build/libs").glob("weft-testkit-ingame-*.jar"))
    if not found:
        raise SystemExit("the test mod is not built yet: run ./gradlew :testkit:ingame:assemble")
    return found[-1]


def run_ingame(args, arm=ARMS["O"]):
    only_mods = None if args.all_mods else [r"^fabric-api-"]
    folder = rundir.create("ingame", arm=arm, extra_mods=[test_mod()], only_mods=only_mods, without_mods=NEEDS_A_LOGIN)
    flags = [f"-Dweftfabric.testkit.ingame={args.steps}", f"-Dweftfabric.testkit.seed={args.seed}", *args.flag]
    with Server(folder, arm, flags=flags, heap=None if args.all_mods else "3G") as server:
        server.wait_ready(timeout=300)
        server.wait_for(r"\[ingame\] finished", timeout=600)
        code = server.stop()
    results = RESULT.findall(server.text())
    for name, result, details in results:
        print(f"{name}: {result}, {details.rstrip()}")
    for feature, compared, different in server.verified():
        print(f"  {feature}: {compared} compared, {different} different")
    print(f"folder: {folder}")
    passed = len(results) == 2 and all(result == "passed" for _, result, _ in results)
    return code or not passed or any(different for _, _, different in server.verified())
