"""The commands of testkit.py. Each one prints a short result and returns 0 only if the test passed."""
from . import rundir
from .arms import ARMS
from .server import Server


def register(commands):
    boot = commands.add_parser("boot", help="start the full mod list on an empty world, tick a little, stop")
    boot.add_argument("--arm", choices=ARMS, default="S")
    boot.add_argument("--ticks", type=int, default=200)
    boot.set_defaults(run=run_boot)


def run_boot(args):
    arm = ARMS[args.arm]
    folder = rundir.create(f"boot-{arm.name}", arm=arm)
    with Server(folder, arm) as server:
        seconds = server.wait_ready()
        loader = server.wait_for(r"with Fabric Loader (\S+)", 1, since=0).group(1)
        mods = server.wait_for(r"Loading (\d+) mods", 1, since=0).group(1)
        speed = server.sprint(args.ticks, timeout=60)
        code = server.stop()
    print(f"{arm.name}: loader {loader}, {mods} mods, ready after {seconds:.0f} s, {speed} ms per tick, exit code {code}")
    print(f"folder: {folder}")
    return code
