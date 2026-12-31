"""observe: checks the black box, the census and the repair of Internet Redstone on a server with all mods."""
import csv
import json
import os
import pathlib
import re
import subprocess
import time

from . import rundir
from .arms import ARMS
from .cmd_boot import spawn_bots
from .server import Server

BOTS = 6
CENSUS_SECONDS = 10
STUCK_SECONDS = 5
FLAGS = [f"-Dweftfabric.census.seconds={CENSUS_SECONDS}", "-Dweftfabric.blackbox.seconds=1",
         "-Dweftfabric.internet-redstone.seconds=2", "-Dweftfabric.internet-redstone-trace=true"]

# A tick gets stuck by comparing the data of all markers again and again. Nothing in the world changes.
MARKERS = 4096
FUNCTIONS = {
    "outer": "$function weft_test:inner {count:$(count)}",
    "inner": "kill @e[type=command_block_minecart]\n"
             "$execute as @e[type=marker,limit=$(count)] if entity @e[type=marker,nbt={data:{weft:1b}}] run say never",
}

RECEIVER = "4 -50 4"
URL = "/minecraft:overworld/4,-50,4"
# Every kind of address that Internet Redstone knows, right and wrong ones.
ADDRESSES = ["/", "/nothing", "/images/redstone_receiver_3.png", "/images/nothing.png", "/minecraft:nowhere/1,2,3", "/minecraft:overworld/1,2",
             "/minecraft:overworld/a,b,c", "/minecraft:overworld/4,-51,4/on", *(URL + action for action in (
                 "", "/on", "/", "/off", "/toggle", "/toggle", "/set/7", "/set", "/set/x", "/set/16", "/add/5", "/add/-3", "/add", "/add/x", "/add/99",
                 "/togglebetween/3/8", "/togglebetween/3/8", "/togglebetween/3", "/togglebetween/x/1", "/togglebetween/1/99", "/nonsense"))]

# Gets groups of addresses and prints the answers. A group is sent at once, every request on its own connection.
WEB_CLIENT = r"""
import hashlib, json, socket, sys, time
answers = []
for group in json.loads(sys.argv[1]):
    connections = []
    for address in group:
        connections.append(socket.create_connection(("127.0.0.1", 25572), timeout=30))
        connections[-1].sendall(f"GET {address} HTTP/1.1\r\nHost: test\r\nConnection: close\r\n\r\n".encode())
        time.sleep(0.01)
    for connection in connections:
        head, _, body = b"".join(iter(lambda: connection.recv(65536), b"")).partition(b"\r\n\r\n")
        lines = [line for line in head.decode().split("\r\n") if not line.startswith("Date:")]
        answers.append(" | ".join([*lines, f"{len(body)} bytes {hashlib.sha256(body).hexdigest()[:16]}"]))
print(json.dumps(answers))
"""


def register(commands):
    observe = commands.add_parser("observe", help="check the black box, the census and the repair of Internet Redstone")
    observe.set_defaults(run=run_observe)


class Checks:
    def __init__(self):
        self.failed = 0

    def __call__(self, passed, what):
        print(f"{'ok    ' if passed else 'FAILED'} {what}", flush=True)
        self.failed += not passed


def run_observe(args):
    check = Checks()
    folder = rundir.create("observe", arm=ARMS["O"])
    add_functions(folder)
    with Server(folder, ARMS["O"], flags=FLAGS) as server:
        prepare(server)
        check(spawn_bots(server, BOTS) == BOTS, f"{BOTS} fake players are there")
        check_census(check, server)
        answers = check_requests(check, server)
        count = check_black_box(check, server)
        check_refusal(check, server, count)
        check_stop(check, server)
    print(f"folder: {folder}")
    check_without_repair(check, answers)
    return 1 if check.failed else 0


def add_functions(folder):
    pack = folder / "world/datapacks/weft_test"
    (pack / "data/weft_test/function").mkdir(parents=True)
    (pack / "pack.mcmeta").write_text('{"pack": {"description": "test", "min_format": 88, "max_format": 88}}')
    for name, text in FUNCTIONS.items():
        (pack / f"data/weft_test/function/{name}.mcfunction").write_text(text + "\n")


def prepare(server):
    server.wait_ready()
    server.wait_for("HTTP Server started", 30, since=0)
    for command in ["gamerule doMobSpawning false", "gamerule sendCommandFeedback false", "forceload add 0 0", "kill @e[type=!player]",
                    f"setblock {RECEIVER} internetredstone:internet_receiver"]:
        server.say(command)


def check_census(check, server):
    next_line(server)
    start = game_time(server)
    means = []
    for _ in range(2):
        time.sleep(CENSUS_SECONDS / 2 - 0.5)
        means.append(float(server.ask("tick query", r"Average time per tick: ([0-9.]+)ms").group(1)))
    query = sum(means) / len(means)
    line = next_line(server)
    ticks = game_time(server) - start
    check(None not in line and None not in line.values(), f"the census has a value for each of its {len(line)} columns")
    mean = float(line["mean_ms"])
    parts = sum(float(value) for name, value in line.items() if is_part_of_tick(name))
    check(abs(parts - mean) < 0.02 * mean, f"its parts add up to the tick: {parts:.3f} ms of {mean} ms")
    check(0.8 < mean / query < 1.3, f"its tick is plausible: mean {mean} ms, 'tick query' says {query:.1f} ms")
    check(mean <= float(line["p95_ms"]) <= float(line["p99_ms"]) <= float(line["max_ms"]), f"95 % of the ticks take up to {line['p95_ms']} ms, the longest {line['max_ms']} ms")
    check(abs(int(line["ticks"]) - ticks) <= 10, f"it counted {line['ticks']} ticks in {line['seconds']} s, the clock of the game about {ticks}")
    check(line["players"] == str(BOTS) and line["overworld.areas"] == "1.0", f"it saw {line['players']} players in {line['overworld.areas']} area")
    check(0 < float(line["area1_percent"]) <= float(line["all_areas_percent"]) < 100, f"{line['area1_percent']} % of the tick is spent in the largest area")
    check("=" in line["top_functions"], f"the slowest function is {line['top_functions'].partition(' ')[0]} ms")
    check(not re.search(r"\bb[1-6]\b", (server.folder / "weft-fabric/census.csv").read_text()), "no player is named")
    text = server.ask("weft census", r"\d+ s until [\s\S]*Slowest functions: .*").group()
    check(f"ticks, {BOTS} players" in text and "overworld" in text, "/weft census shows the last minute")
    text = server.ask("weft features", r"internet-redstone: .*").string
    check(all(f"{name}: on" in text for name in ("blackbox", "census", "internet-redstone")), "/weft features shows what is on")


def game_time(server):
    return int(server.ask("time query gametime", r"The time is (\d+)").group(1))


def is_part_of_tick(column):
    """Everything in milliseconds except what sums up the whole tick and what happens between two ticks."""
    return column.endswith("_ms") and column not in ("mean_ms", "p95_ms", "p99_ms", "max_ms", "packets_ms", "tasks_ms")


def next_line(server):
    """Waits for the next line of the census."""
    path = server.folder / "weft-fabric/census.csv"
    seen = None
    deadline = time.monotonic() + 3 * CENSUS_SECONDS
    while time.monotonic() < deadline:
        lines = list(csv.DictReader(path.open())) if path.exists() else []
        if seen is not None and len(lines) > seen:
            return lines[-1]
        seen = len(lines)
        time.sleep(0.1)
    raise SystemExit("the census writes no lines")


# Minecraft adds a number to the name of a function that has arguments.
CALLED_FUNCTIONS = r"Functions +weft_test:outer/\S+ > weft_test:inner/\S+\n"


def check_black_box(check, server):
    """Returns how many markers have to be compared with all others to make a tick stuck for a while."""
    server.say("summon marker 4 -60 4")
    for _ in range(MARKERS.bit_length() - 1):
        server.say("execute as @e[type=marker] run summon marker 4 -60 4")
    server.ask("say markers", r"\] markers")
    start = time.monotonic()
    server.say("function weft_test:inner {count:100}")
    server.ask("say measured", r"\] measured", 60)
    count = min(MARKERS, int(100 * STUCK_SECONDS / (time.monotonic() - start)))
    call = f"function weft_test:outer {{count:{count}}}"

    text = stuck_report(server, r"Scheduled +minecraft:command_block at 2, -50, 2",
                        f'setblock 2 -50 2 command_block{{Command:"{call}"}}', "setblock 2 -50 3 redstone_block")
    check_report(check, text, "a command block", [
        r"Phase +blockTicks", r"Dimension +minecraft:overworld", CALLED_FUNCTIONS, r"Command +execute as @e\[type=marker,limit=\d+\] if entity",
        r"Heap +\d+ MiB used", r"\d+ times in this tick \(\d+ ms\)", r'"Server thread" #\d+ RUNNABLE\n\tat ', r'"HTTP-Dispatcher" #'])
    check(text.count("has been running for") >= 2 and text.rstrip().splitlines()[-1].endswith(" s"), "it was described again and then ended")

    text = stuck_report(server, r"Entity +minecraft:command_block_minecart #\d+ at \(8\.",
                        "setblock 8 -50 8 redstone_block", "setblock 8 -49 8 activator_rail",
                        f'summon command_block_minecart 8.5 -49 8.5 {{Command:"{call}"}}')
    check_report(check, text, "an entity", [r"Phase +entities", r"Dimension +minecraft:overworld", CALLED_FUNCTIONS])

    server.say("summon armor_stand 4 -60 4")
    for _ in range(6):
        server.say("execute as @e[type=armor_stand] run summon armor_stand 4 -60 4")
    for _ in range(3):  # in rare cases the server thread is just between two chunks
        text = stuck_report(server, r"Command +spreadplayers", "spreadplayers 0 0 1 20000 false @e[type=armor_stand]")
        if "Waits for chunk" in text:
            break
    check_report(check, text, "loading chunks", [r"Phase +connection", r"Waits for chunk +\[-?\d+, -?\d+\] in minecraft:overworld up to status minecraft:full"])
    server.say("kill @e[type=armor_stand]")
    return count


def stuck_report(server, line, *commands):
    """Runs commands that make a tick stuck and returns the report with this line. On a slow machine there are others."""
    for command in commands:
        server.say(command)
    while True:
        name = server.wait_for(r"Tick \d+ ended after .* see .*/(stuck-.*\.txt)", 60).group(1)
        text = (server.folder / "weft-fabric" / name).read_text()
        if re.search(line, text):
            return text


def check_report(check, text, what, patterns):
    missing = [pattern for pattern in patterns if not re.search(pattern, text)]
    check(not missing, f"the black box describes a tick that is stuck in {what}" + "".join(f"\n       missing: {pattern}" for pattern in missing))


def check_requests(check, server):
    answers = ask_web(server, *([address] for address in ADDRESSES))
    check(changing_threads(server) == {"Server thread"}, "Internet Redstone changes blocks on the server thread")
    ask_web(server, [URL + "/set/3", URL + "/set/9"])
    check(has_power(server, 9), "of two requests at the same time the later one wins")
    return answers


def check_refusal(check, server, count):
    server.say(f"function weft_test:inner {{count:{count}}}")
    answer, = ask_web(server, [URL + "/set/5"])
    server.ask("say free", r"\] free", 60)
    check(answer.startswith("HTTP/1.1 503") and has_power(server, 9), "a request during a stuck tick is refused and not carried out later")
    server.say("kill @e[type=marker]")


def check_stop(check, server):
    """A web request that waits for the server thread must not keep the server from stopping."""
    client = subprocess.Popen(web_command(server, *[[URL + "/toggle"]] * 1000), stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(0.5)
    check(server.stop() == 0, "the server stops normally during web requests")
    client.wait()


def check_without_repair(check, answers):
    """The same requests to a server without the repair. Only the mod itself is needed for that."""
    folder = rundir.create("observe-without-repair", arm=ARMS["O"], only_mods=[r"(?i)^internet.?redstone", r"^fabric-api"])
    with Server(folder, ARMS["O"], flags=[*FLAGS, "-Dweftfabric.internet-redstone=false"]) as server:
        prepare(server)
        original = ask_web(server, *([address] for address in ADDRESSES))
        threads = changing_threads(server)
        server.stop()
    check(threads == {"HTTP-Dispatcher"}, f"without the repair the thread is {', '.join(threads)}")
    different = [f"\n       {address}: {old} -> {new}" for address, old, new in zip(ADDRESSES, original, answers, strict=True) if old != new]
    check(not different, f"the answers to {len(ADDRESSES)} requests are the same" + "".join(different))
    print(f"folder: {folder}")


def changing_threads(server):
    return set(re.findall(r"Internet Redstone changes the block at .*\n.*Throwable: on (.+)", server.text()))


def has_power(server, power):
    return server.ask(f"execute if block {RECEIVER} internetredstone:internet_receiver[power={power}]", r"Test (passed|failed)").group(1) == "passed"


def ask_web(server, *groups):
    result = subprocess.run(web_command(server, *groups), capture_output=True, text=True, timeout=60, check=True)
    return json.loads(result.stdout)


def web_command(server, *groups):
    """The web client, started in the network of the server."""
    process = server.process.pid
    while children := pathlib.Path(f"/proc/{process}/task/{process}/children").read_text().split():
        process = children[0]
    client = ["python3", "-I", "-c", WEB_CLIENT, json.dumps(groups)]
    if os.readlink(f"/proc/{process}/ns/net") == os.readlink("/proc/self/ns/net"):
        return client
    return ["nsenter", "--user", "--net", "--preserve-credentials", "--target", str(process), *client]
