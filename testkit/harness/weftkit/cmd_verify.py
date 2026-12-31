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
DATA, NAMED = '{"minecraft:custom_data":{a:1b,b:2}}', '{"minecraft:custom_name":"x","!minecraft:rarity":{}}'
CRAFTING = ["oak_log", "iron_ingot", "gold_ingot", "stick", "oak_planks", "redstone", "air", "air"]
# Asked again and again, like the selectors of a data pack.
SELECTORS = ["@e[tag=weft_a]", "@e[type=marker,tag=weft_a]", "@e[type=marker,tag=weft_a,tag=weft_b]", "@e[type=marker,tag=!weft_a]", "@e[tag=weft_b,tag=!weft_c]",
             "@e[type=#minecraft:can_breathe_under_water,tag=weft_c]", "@e[type=!marker,tag=weft_a]", "@e[tag=]", "@e[type=pig,tag=!]", "@e[type=pig,nbt={OnGround:1b},tag=weft_b]",
             "@e[type=armor_stand,tag=weft_a,limit=2]", "@e", "@e", "@e[sort=nearest]", "@e[limit=9]", "@e[distance=..40]", "@e[dx=20,dy=20,dz=20]", "@a", "@e[nbt={OnGround:1b}]", "@n[type=marker,tag=weft_b]", "@e[type=item,nbt={Item:{count:1,components:{\"minecraft:custom_data\":{a:1b}}}}]", "@e[type=item,nbt={Item:{id:\"minecraft:player_head\"}}]", "@e[type=marker,distance=..20,tag=weft_a]", "@e[type=marker,name=!x,tag=weft_b]"]
# What may stand between a selector and the command, asked early by our filter.
STAGES = ["at @s if entity @p[distance=..{r}]", "at @s if entity @p[distance=..{r}]", "at @s if entity @a[distance=..{r},tag=weft_a,limit=1]", "at @s if entity @p[distance=2..{r},gamemode=!spectator]",
          "at @s[type=minecraft:player,tag=weft_b]", "at @s[type=!player,tag=weft_a]", "at @s[tag=weft_a] if entity @s[tag=!weft_c] if entity @p[distance=..{r}]",
          "if entity @s[type=marker,tag=weft_b]", "at @s if entity @s[type=player,scores={{weft_score=1..}}]", "at @s[distance=..{r}]", "at @s if entity @p[distance=..{r},nbt={{OnGround:1b}}]",
          "at @s positioned ~ ~2 ~ if entity @p[distance=..{r}]", "if entity @p[distance=..{r}]", "at @s if entity @e[type=pig,distance=..{r}]", "at @s if entity b1", "at b1 if entity @p[distance=..{r}]",
          "at @s unless entity @p[distance=..{r}]", "at @s in the_nether if entity @p[distance=..{r}]", "at @s if entity @p[x=0,distance=..{r}]"]
# Three sorters that share their pipes. They also look for the storage blocks of mods that are not installed.
SORTERS = {"0 -60 30": ("north", "0 -60 29", "0 -60 31"), "-4 -60 34": ("west", "-5 -60 34", "-3 -60 34"), "4 -60 33": ("east", "5 -60 33", "3 -60 33")}
SORTER = [command for sorter, (side, chest, pipe) in SORTERS.items()
          for command in (f"setblock {sorter} automaticsorter:sorter_controller[facing={side}]", f"setblock {pipe} automaticsorter:pipe", f"setblock {chest} barrel")]
SORTER += ["setblock 0 -60 32 automaticsorter:filter[facing=south]", "setblock 0 -60 33 barrel", "item replace block 0 -60 29 container.0 with stone 64"]
# The room in which the pipes are laid. It lies in four chunks.
SORTER_ROOM = (range(-3, 4), range(-60, -57), range(31, 38))
SIDES = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
SORTED = ["stone", "dirt", "iron_sword", "diamond_pickaxe", "oak_log", "cobblestone"]


def register(commands):
    parser = commands.add_parser("verify", help=__doc__.split(": ", 1)[1])
    parser.add_argument("--rounds", type=int, default=60, help="each round is a batch of random commands and 20 ticks")
    parser.add_argument("--bots", type=int, default=6)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--flag", action="append", default=[])
    parser.set_defaults(run=run)


def advancements(folder):
    """Names of all advancements in the mods, those that other advancements ask about, and the items and recipes that criteria name."""
    names, asked, items, recipes = set(), set(), {"minecraft:stone", "minecraft:oak_log", "minecraft:diamond"}, {"minecraft:crafting_table"}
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
                for criterion in (data.get("criteria") or {}).values():
                    find_things(criterion, items, recipes)
    return sorted(names), sorted(asked & names), sorted(items), sorted(recipes)


def find_things(criterion, items, recipes):
    conditions = criterion.get("conditions") or {}
    recipes.update(conditions[key] for key in ("recipe", "recipe_id") if isinstance(conditions.get(key), str))
    if criterion.get("trigger") in ("inventory_changed", "minecraft:inventory_changed"):
        for item in conditions.get("items") or []:
            named = item.get("items") or [] if isinstance(item, dict) else []
            items.update(name for name in ([named] if isinstance(named, str) else named) if not name.startswith("#"))


def find_asked(value, asked):
    if isinstance(value, dict):
        if isinstance(value.get("advancements"), dict):
            asked.update(value["advancements"])
        for child in value.values():
            find_asked(child, asked)
    elif isinstance(value, list):
        for child in value:
            find_asked(child, asked)


def item_nbt(chance):
    """An item as it is saved, or a part of it. The names without namespace match nothing."""
    parts = {"id": chance.choice(['"minecraft:stone"', '"minecraft:player_head"', '"minecraft:player_head"', '"stone"', "1"]), "count": chance.choice(["1", "1", "5", "1b"]),
             "components": chance.choice(['{"minecraft:custom_data":{a:1b}}', '{"minecraft:custom_data":{a:1b,b:2}}', '{"minecraft:custom_data":{}}', '{"custom_data":{a:1b}}', "{}",
                                          '{"minecraft:damage":3}', '{"!minecraft:rarity":{}}', '{"minecraft:custom_name":"x","minecraft:custom_data":{a:1b}}'])}
    return "{" + ",".join(f"{name}:{parts[name]}" for name in chance.sample(sorted(parts), chance.choice([0, 1, 1, 2, 2, 3]))) + "}"


def pattern(chance):
    """A pattern for nbt=, most of them ask only for tags or for an item on the ground."""
    if chance.random() < 0.4:
        return chance.choice([f"{{Item:{item_nbt(chance)}}}"] * 6 + [f"{{Item:{item_nbt(chance)},OnGround:1b}}", "{Item:1}"])
    wanted = ",".join(f'"{tag}"' for tag in chance.choices(TAGS, k=chance.randrange(4)))
    return chance.choice([f"{{Tags:[{wanted}]}}"] * 6 + ["{Tags:[1,2]}", '{Tags:"weft_a"}', "{}", "{OnGround:1b}", f"{{Tags:[{wanted}],OnGround:1b}}"])


def sorter_command(chance):
    """Changes the pipes, filters and chests of the sorter, or what is in them."""
    x, y, z = (chance.choice(side) for side in SORTER_ROOM)
    side, (dx, dy, dz) = chance.choice(list(SIDES.items()))
    filled = f"{x + 2 * dx} {y + 2 * dy} {z + 2 * dz}"
    item, slot = f"{chance.choice(SORTED)} {chance.choice([1, 1, 5])}", chance.randrange(27)
    sorter, (front, chest, pipe) = chance.choice(list(SORTERS.items()))
    return chance.choice([
        [f"setblock {x} {y} {z} automaticsorter:pipe"],
        [f"setblock {x} {y} {z} automaticsorter:pipe", f"setblock {x + dx} {y + dy} {z + dz} automaticsorter:filter[facing={side}]{{FilterType:{chance.choice([0, 1, 1, 2])}}}",
         f"setblock {filled} {chance.choice(['barrel', 'barrel', 'chest', 'hopper', 'stone'])}", f"item replace block {filled} container.{slot % 5} with {item}"],
        [f"setblock {x} {y} {z} air"],
        [f"fill {x} {y} {z} {x + 1} {y} {z + 1} automaticsorter:pipe"],
        [f"setblock {x} {y} {z} chest[facing=north,type=left]", f"setblock {x + 1} {y} {z} chest[facing=north,type=right]"],
        [f"data merge block {x} {y} {z} {{FilterType:{chance.randrange(3)}}}"],
        [f"item replace block {x} {y} {z} container.{slot % 24} with {item}"],
        [f"item replace block {chest} container.{slot} with {item}"],
        [f"item replace block {chest} container.{slot} with {item}"],
        [f"item replace block {chest} container.{slot} with air"],
        [f"setblock {sorter} automaticsorter:sorter_controller[facing={chance.choice([front, front, front, 'up'])}]"],
        [f"setblock {pipe} automaticsorter:pipe"],
    ])


def random_command(chance, bots, names, asked, items, recipes):
    bot = f"b{chance.randint(1, bots)}"
    slot = chance.choice([f"hotbar.{chance.randrange(9)}", f"inventory.{chance.randrange(27)}", "weapon.offhand", "armor.head"])
    invert = chance.choice(["", "", "!"])
    some = chance.choice(asked if chance.random() < 0.8 else names)
    return chance.choice([
        lambda: f"item replace entity {bot} {slot} with {chance.choice(items)} {chance.choice([1, 1, 16])}",
        lambda: f"item replace entity {bot} {slot} with {chance.choice(items)}",
        lambda: f"item replace entity {bot} {slot} with air",
        lambda: f"give {bot} {chance.choice(items)} {chance.choice([1, 3, 64])}",
        lambda: f"clear {bot}",
        lambda: f"recipe {chance.choice(['give', 'give', 'take'])} {bot} {chance.choice(recipes)}",
        lambda: f"recipe {chance.choice(['give', 'take'])} {bot} *" if chance.random() < 0.1 else f"recipe give {bot} {chance.choice(recipes)}",
        lambda: f"item replace block 4 -60 4 container.{chance.randrange(9)} with {chance.choice(CRAFTING)} 8",
        lambda: f"setblock 4 -60 5 {chance.choice(['redstone_block', 'air'])}",
        lambda: f"advancement grant {bot} only {some}",
        lambda: f"advancement grant {bot} only {some}",
        lambda: f"advancement grant {bot} through {some}",
        lambda: f"advancement revoke {bot} only {some}",
        lambda: f"advancement revoke {bot} from {some}",
        lambda: f"advancement revoke {bot} everything" if chance.random() < 0.1 else f"advancement revoke {bot} until {some}",
        lambda: f"tag {bot} {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"scoreboard players set {bot} weft_score {chance.randrange(3)}",
        lambda: f"summon {chance.choice(MOBS)} {chance.randint(-20, 40)} -60 {chance.randint(-20, 20)} {{Tags:[\"{chance.choice(TAGS)}\"]}}",
        lambda: f"summon item {chance.randint(-20, 40)} -60 {chance.randint(-20, 20)} {{Item:{{id:{chance.choice(['stone', 'player_head', 'diamond_pickaxe'])},count:{chance.choice([1, 1, 5])},"
                f"components:{chance.choice(['{}', '{}', DATA, DATA, NAMED])}}},Tags:[\"{chance.choice(TAGS)}\"]}}",
        lambda: f"execute as @e[type=item,nbt={invert}{pattern(chance)}] run tag @s {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"tag @e[type=!player,sort=random,limit=3] {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"execute as @e[nbt={invert}{pattern(chance)}] run tag @s {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"execute as @a[nbt={invert}{pattern(chance)}] run tag @s {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}",
        lambda: f"kill @e[type=!player,nbt={pattern(chance)},limit=2]",
        lambda: f"data merge entity @e[type=!player,sort=random,limit=1] {{Tags:[\"{chance.choice(TAGS)}\",\"{chance.choice(TAGS)}\"]}}",
        lambda: f"execute in {chance.choice(['overworld', 'the_nether'])} run tp @e[type=!player,sort=random,limit=1] {chance.randint(-20, 40)} {chance.choice([-60, 100])} 0",
    ])()


def run(args):
    arm = ARMS["O"]
    folder = rundir.create("verify", arm=arm)
    names, asked, items, recipes = advancements(folder)
    chance = random.Random(args.seed)
    with Server(folder, arm, flags=["-Dweftfabric.all=verify", *args.flag]) as server:
        server.wait_ready()
        server.say("gamerule sendCommandFeedback false")
        server.say("scoreboard objectives add weft_score dummy")
        server.say("setblock 4 -60 4 crafter")
        server.say("forceload add 0 30")
        server.sprint(60, timeout=60)
        for command in SORTER:
            server.say(command)
        online = spawn_bots(server, args.bots)
        for number in range(args.rounds):
            for _ in range(12):
                server.say(random_command(chance, args.bots, names, asked, items, recipes))
                for command in sorter_command(chance):
                    server.say(command)
                for selector in chance.sample(SELECTORS, 5):
                    before = chance.choice(["", "", "", "as @a[limit=2] at @s "])
                    after = chance.choice(STAGES).format(r=chance.choice([5, 16, 30]))
                    server.say(f"execute {before}as {selector} {after} run tag @s {chance.choice(['add', 'remove'])} {chance.choice(TAGS)}")
            if number % 25 == 24:
                server.say("reload")
            server.sprint(20, timeout=60)
        code = server.stop()
    results = server.verified()
    for feature, compared, different in results:
        print(f"{feature}: {compared} compared, {different} different")
    print(f"{online} players, {args.rounds} rounds, {len(asked)} advancements that others wait for, exit code {code}\nfolder: {folder}")
    return code or online != args.bots or not results or any(different or not compared for _, compared, different in results)
