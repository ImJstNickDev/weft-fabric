"""boot: starts one server and measures it for a moment."""
import re
import time

from . import rundir
from .arms import ARMS
from .server import Server


def register(commands):
    boot = commands.add_parser("boot", help="start the full mod list on an empty world, tick a little, stop")
    boot.add_argument("--arm", choices=ARMS, default="S")
    boot.add_argument("--ticks", type=int, default=200)
    boot.add_argument("--bots", type=int, default=0, help="fake players, all with fresh advancements (the worst case)")
    boot.add_argument("--flag", action="append", default=[], help="extra JVM flag, for example --flag=-Dweftfabric.all=verify")
    boot.add_argument("--say", action="append", default=[], help="console command to run before measuring")
    boot.set_defaults(run=run_boot)


def spawn_bots(server, count, *, spacing=8, height=-60):
    """Adds Carpet's fake players in a row and waits until all are there."""
    for number in range(1, count + 1):
        server.say(f"player b{number} spawn at {number * spacing} {height} 0")
    deadline = time.monotonic() + 30
    while True:
        online = int(server.ask("list", r"There are (\d+) of a max").group(1))
        if online >= count or time.monotonic() > deadline:
            return online
        time.sleep(0.5)


def run_boot(args):
    arm = ARMS[args.arm]
    folder = rundir.create(f"boot-{arm.name}", arm=arm)
    with Server(folder, arm, flags=args.flag) as server:
        seconds = server.wait_ready()
        loader = server.wait_for(r"with Fabric Loader (\S+)", 1, since=0).group(1)
        mods = server.wait_for(r"Loading (\d+) mods", 1, since=0).group(1)
        for command in ["gamerule doMobSpawning false", "kill @e[type=!player]", *args.say]:
            server.say(command)
        online = spawn_bots(server, args.bots) if args.bots else 0
        server.sprint(args.ticks, timeout=90)  # warm-up, not counted
        speed = server.sprint(args.ticks, timeout=90)
        code = server.stop()
    print(f"{arm.name}: loader {loader}, {mods} mods, ready after {seconds:.0f} s, {online} bots, {speed} ms per tick, exit code {code}")
    verified = re.findall(r"^\[weft-fabric verify\] (\S+): (\d+) compared, (\d+) different$", server.text(), re.M)
    for feature, compared, different in verified:
        print(f"  {feature}: {compared} compared, {different} different")
    print(f"folder: {folder}")
    return code or online != args.bots or any(int(different) for _, _, different in verified)
