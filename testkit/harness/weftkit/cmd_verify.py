"""verify: every feature runs next to the original code while random commands change what the features depend on."""
import json
import random
import re
import zipfile

from . import rundir
from .arms import ARMS
from .cmd_boot import spawn_bots
from .server import Server

TAGS = ["weft_a", "weft_b", "weft_c", "refresh_operator"]
MOBS = ["marker", "armor_stand", "item_frame", "pig", "villager"]


def register(commands):
    parser = commands.add_parser("verify", help=__doc__.split(": ", 1)[1])
    parser.add_argument("--rounds", type=int, default=60, help="each round is a batch of random commands and 20 ticks")
    parser.add_argument("--bots", type=int, default=6)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--flag", action="append", default=[])
    parser.set_defaults(run=run)


def advancements(folder):
    """Names of all advancements in the mods, and those that other advancements ask about."""
    names, asked = set(), set()
    for jar in sorted((folder / "mods").glob("*.jar")):
        with zipfile.ZipFile(jar) as archive:
            for path in archive.namelist():
                match = re.fullmatch(r"(?:[^/]+/)?data/([^/]+)/advancement/(.+)\.json", path)
                if not match:
                    continue
                names.add(f"{match[1]}:{match[2]}")
                try:
                    data = json.loads(archive.read(path).decode("utf-8", errors="replace"))
                except ValueError:
                    continue
                find_asked(data, asked)
    return sorted(names), sorted(asked & names)


def find_asked(value, asked):
    if isinstance(value, dict):
        if isinstance(value.get("advancements"), dict):
            asked.update(value["advancements"])
        for child in value.values():
            find_asked(child, asked)
    elif isinstance(value, list):
        for child in value:
            find_asked(child, asked)


def pattern(chance):
    """A pattern for nbt=, most of them ask only for tags."""
    wanted = ",".join(f'"{tag}"' for tag in chance.choices(TAGS, k=chance.randrange(4)))
    return chance.choice([f"{{Tags:[{wanted}]}}"] * 6 + ["{Tags:[1,2]}", '{Tags:"weft_a"}', "{}", "{OnGround:1b}", f"{{Tags:[{wanted}],OnGround:1b}}"])


def random_command(chance, bots, names, asked):
    bot = f"b{chance.randint(1, bots)}"
    invert = chance.choice(["", "", "!"])
    some = chance.choice(asked if chance.random() < 0.8 else names)
    return chance.choice([
        lambda: f"advancement grant {bot} only {some}",
        lambda: f"advancement grant {bot} only {some}",
        lambda: f"advancement grant {bot} through {some}",
        lambda: f"advancement revoke {bot} only {some}",
        lambda: f"advancement revoke {bot} from {some}",
        lambda: f"advancement revoke {bot} everything" if chance.random() < 0.1 else f"advancement revoke {bot} until {some}",
        lambda: f"tag {bot} {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"summon {chance.choice(MOBS)} {chance.randint(-20, 40)} -60 {chance.randint(-20, 20)} {{Tags:[\"{chance.choice(TAGS)}\"]}}",
        lambda: f"tag @e[type=!player,sort=random,limit=3] {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"execute as @e[nbt={invert}{pattern(chance)}] run tag @s {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"execute as @a[nbt={invert}{pattern(chance)}] run tag @s {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"kill @e[type=!player,nbt={pattern(chance)},limit=2]",
    ])()


def run(args):
    arm = ARMS["O"]
    folder = rundir.create("verify", arm=arm)
    names, asked = advancements(folder)
    chance = random.Random(args.seed)
    with Server(folder, arm, flags=["-Dweftfabric.all=verify", *args.flag]) as server:
        server.wait_ready()
        server.say("gamerule sendCommandFeedback false")
        online = spawn_bots(server, args.bots)
        for number in range(args.rounds):
            for _ in range(12):
                server.say(random_command(chance, args.bots, names, asked))
            if number % 25 == 24:
                server.say("reload")
            server.sprint(20, timeout=60)
        code = server.stop()
    results = re.findall(r"^\[weft-fabric verify\] (\S+): (\d+) compared, (\d+) different$", server.text(), re.M)
    for feature, compared, different in results:
        print(f"{feature}: {compared} compared, {different} different")
    print(f"{online} players, {args.rounds} rounds, {len(asked)} advancements that others wait for, exit code {code}\nfolder: {folder}")
    return code or online != args.bots or not results or any(different != "0" or compared == "0" for _, compared, different in results)
