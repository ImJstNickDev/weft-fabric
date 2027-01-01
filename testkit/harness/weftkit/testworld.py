"""The test world: normal terrain in three dimensions, a village, and a yard in the sky with redstone and farms.

The recipe is fixed, so every machine gets the same kind of world. Change NAME when you change the recipe.
"""
import collections
import json

from .settings import HOME

NAME = "testkit-3"
FOLDER = HOME / "worlds" / NAME
SEED = 4711
PROPERTIES = {"level-seed": str(SEED), "level-type": "minecraft\\:normal", "generate-structures": "true"}
OVERWORLD, NETHER, END = "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"
YARD_HEIGHT = 200
ROOM_HEIGHT = 70  # in the Nether
YARD_SIZE = 48


def load():
    """Returns what a scenario needs to know about the stored world."""
    if not FOLDER.exists():
        raise SystemExit("the test world does not exist yet: run testkit.py world")
    return json.loads((FOLDER / "about.json").read_text())


def layout(village):
    """Areas and places for a village at these block coordinates. The Nether area is where the portal leads."""
    center = [value >> 4 for value in village]
    below = [value >> 3 for value in center]
    yard = [(value + 3) * 16 for value in center]
    return {
        # the last one because a library (Scena) reads the block at 0 0 0 whenever a player uses an item
        "areas": [area(OVERWORLD, center, 8), area(NETHER, below, 5), area(END, [0, 0], 5), area(OVERWORLD, [0, 0], 0)],
        "village": village,
        "yard": yard,
        "room": [value // 8 for value in yard],
    }


def area(dimension, center, radius):
    return {"dimension": dimension, "from": [value - radius for value in center], "to": [value + radius for value in center]}


def wider(area, chunks):
    return {**area, "from": [value - chunks for value in area["from"]], "to": [value + chunks for value in area["to"]]}


def building(place):
    """The console commands that build the yard and its counterpart in the Nether."""
    x0, z0 = place["yard"]
    commands = []

    def at(x, y, z):
        return f"{x0 + x} {YARD_HEIGHT + y} {z0 + z}"

    def block(x, y, z, state):
        commands.append(f"setblock {at(x, y, z)} {state}")

    def fill(x, y, z, x2, y2, z2, state):
        commands.append(f"fill {at(x, y, z)} {at(x2, y2, z2)} {state}")

    def ring(x, z, x2, z2, state, height=1):
        for ax, az, bx, bz in ((x, z, x2, z), (x, z2, x2, z2), (x, z, x, z2), (x2, z, x2, z2)):
            fill(ax, 0, az, bx, height - 1, bz, state)

    def animals(kind, count, x, z, data=""):
        for number in range(count):
            commands.append(f"summon {kind} {x0 + x + number % 3 + 0.5} {YARD_HEIGHT} {z0 + z + number // 3 + 0.5} {data}".strip())

    fill(0, -1, 0, YARD_SIZE - 1, -1, YARD_SIZE - 1, "stone")
    ring(0, 0, YARD_SIZE - 1, YARD_SIZE - 1, "glass", height=2)

    # Two observers that watch each other are a clock. Each powers a block, and the pistons around that block move in the same tick.
    block(5, 0, 4, "observer[facing=east]")
    block(6, 0, 4, "observer[facing=west]")
    for x, outside, sign in ((4, 3, "note_block"), (7, 8, "redstone_lamp")):
        block(x, 0, 4, "stone")
        block(x, 0, 3, "sticky_piston[facing=north]")
        block(x, 0, 5, "sticky_piston[facing=south]")
        block(x, 1, 4, "sticky_piston[facing=up]")
        for y, z, state in ((0, 2, "slime_block"), (0, 6, "stone"), (2, 4, "stone")):
            block(x, y, z, state)
        fill(outside, 0, 4, outside, 0, 8, "redstone_wire")
        block(outside, 0, 9, sign)

    # a ring of hoppers with comparators
    for number, (x, z, facing) in enumerate([(12, 3, "east"), (13, 3, "south"), (13, 4, "west"), (12, 4, "north")]):
        block(x, 0, z, f'hopper[facing={facing}]{{Items:[{{Slot:0b,id:"minecraft:cobblestone",count:{number + 3}}}]}}')
    block(11, 0, 3, "comparator[facing=east]")
    block(10, 0, 3, "redstone_wire")
    block(14, 0, 4, "comparator[facing=west]")
    block(15, 0, 4, "redstone_lamp")

    # a dropper that throws items over hoppers, which bring them back to it through a second one
    block(3, 0, 13, "observer[facing=north]")
    block(3, 0, 12, "observer[facing=south]")
    block(3, 0, 14, "stone")
    block(3, 1, 14, "redstone_wire[north=side,east=side,south=side,west=side]")
    block(4, 0, 14, "dropper[facing=up]")
    block(4, 1, 14, 'dropper[facing=east]{Items:[{Slot:0b,id:"minecraft:egg",count:16},{Slot:4b,id:"minecraft:arrow",count:40},{Slot:8b,id:"minecraft:stick",count:9}]}')
    for x in range(5, 11):
        for z, facing in ((13, "south"), (14, "west"), (15, "north")):
            block(x, 0, z, f"hopper[facing={facing}]")

    # smelting and brewing with hoppers
    block(20, 0, 3, "chest")
    block(20, 1, 3, "hopper")
    block(20, 2, 3, "furnace")
    block(20, 3, 3, 'hopper{Items:[{Slot:0b,id:"minecraft:raw_iron",count:64},{Slot:1b,id:"minecraft:beef",count:64}]}')
    block(21, 2, 3, 'hopper[facing=west]{Items:[{Slot:0b,id:"minecraft:coal",count:32}]}')
    block(24, 0, 3, 'brewing_stand{Fuel:20b,Items:[{Slot:0b,id:"minecraft:potion",count:1,components:{"minecraft:potion_contents":{potion:"minecraft:water"}}},'
                    '{Slot:3b,id:"minecraft:nether_wart",count:8}]}')
    block(26, 0, 3, 'campfire{Items:[{Slot:0b,id:"minecraft:porkchop",count:1}]}')

    # plants
    fill(3, -1, 20, 13, -1, 30, "farmland[moisture=7]")
    fill(8, -1, 20, 8, -1, 30, "water")
    fill(3, 0, 20, 5, 0, 30, "wheat")
    fill(6, 0, 20, 6, 0, 30, "pumpkin_stem[age=5]")
    fill(9, -1, 20, 10, -1, 30, "sand")
    fill(9, 0, 20, 9, 0, 30, "sugar_cane")
    fill(11, 0, 20, 13, 0, 30, "carrots")
    fill(16, -1, 20, 26, -1, 30, "grass_block")
    fill(17, 0, 21, 25, 0, 21, "oak_sapling")
    fill(17, 0, 23, 25, 0, 23, "bamboo_sapling")
    fill(16, -1, 26, 26, -1, 26, "sand")
    for x in range(17, 26, 2):
        block(x, 0, 26, "cactus")
    fill(17, 0, 29, 25, 0, 30, "sweet_berry_bush[age=1]")

    # pens
    for x in (30, 38):
        for z in (3, 12, 21):
            ring(x, z, x + 6, z + 6, "oak_fence")
            fill(x + 1, -1, z + 1, x + 5, -1, z + 5, "grass_block")
    animals("cow", 9, 32, 5)
    animals("sheep", 6, 40, 5)
    animals("chicken", 9, 32, 14)
    animals("pig", 6, 40, 14)
    animals("rabbit", 4, 32, 23)
    animals("wolf", 3, 40, 23)
    block(36, 0, 32, 'bee_nest[facing=south]{bees:[{entity_data:{id:"minecraft:bee"},min_ticks_in_hive:20,ticks_in_hive:0}]}')
    animals("bee", 3, 36, 34)

    # rails with carts in a loop
    x1, z1, x2, z2 = 30, 38, 44, 45
    fill(x1 + 1, 0, z1, x2 - 1, 0, z1, "rail[shape=east_west]")
    fill(x1 + 1, 0, z2, x2 - 1, 0, z2, "rail[shape=east_west]")
    fill(x1, 0, z1 + 1, x1, 0, z2 - 1, "rail[shape=north_south]")
    fill(x2, 0, z1 + 1, x2, 0, z2 - 1, "rail[shape=north_south]")
    for x, z, shape in ((x1, z1, "south_east"), (x2, z1, "south_west"), (x1, z2, "north_east"), (x2, z2, "north_west")):
        block(x, 0, z, f"rail[shape={shape}]")
    for x in (x1 + 3, x1 + 9):
        for z in (z1, z2):
            block(x, -1, z, "redstone_block")
            block(x, 0, z, "powered_rail[shape=east_west,powered=true]")
    for number, cart in enumerate(("minecart", "chest_minecart", "hopper_minecart", "furnace_minecart")):
        data = 'Items:[{Slot:0b,id:"minecraft:cobblestone",count:20}],' if cart in ("chest_minecart", "hopper_minecart") else ""
        commands.append(f"summon {cart} {x0 + x1 + 4.5 + 2 * number} {YARD_HEIGHT} {z0 + z1 + 0.5} {{{data}Motion:[0.4,0.0,0.0]}}")

    # a dark room with a spawner, a beacon, sensors
    fill(16, 0, 34, 26, 4, 44, "stone hollow")
    block(21, 0, 39, 'spawner{SpawnData:{entity:{id:"minecraft:zombie"}},Delay:20s}')
    fill(4, -1, 36, 6, -1, 38, "iron_block")
    block(5, 0, 37, 'beacon{primary_effect:"minecraft:speed"}')
    block(10, 0, 36, "sculk_sensor")
    block(12, 0, 36, "daylight_detector")

    # a portal with a dropper in front of it, and the other end in the Nether
    def portal(x, y, z, dimension):
        prefix = f"execute in {dimension} run "
        commands.append(f"{prefix}fill {x} {y} {z} {x + 3} {y + 4} {z} obsidian")
        commands.append(f"{prefix}fill {x + 1} {y + 1} {z} {x + 2} {y + 3} {z} air")
        commands.append(f"{prefix}setblock {x + 1} {y + 1} {z} fire")

    room_x, room_z = place["room"]
    commands.append(f"execute in {NETHER} run fill {room_x - 8} {ROOM_HEIGHT - 1} {room_z - 8} {room_x + 12} {ROOM_HEIGHT + 7} {room_z + 12} nether_bricks hollow")
    commands.append(f"execute in {NETHER} run fill {room_x - 3} {ROOM_HEIGHT} {room_z - 8} {room_x + 7} {ROOM_HEIGHT + 3} {room_z - 8} air")
    portal(x0 + 40, YARD_HEIGHT - 1, z0 + 34, OVERWORLD)
    portal(room_x + 5, ROOM_HEIGHT - 1, room_z + 4, NETHER)
    block(41, 1, 32, 'dropper[facing=south]{Items:[{Slot:0b,id:"minecraft:apple",count:64},{Slot:1b,id:"minecraft:bone",count:64}]}')
    block(41, 0, 32, "stone")
    block(41, 1, 31, "observer[facing=north]")
    block(41, 1, 30, "daylight_detector")
    return commands


def scenario(ticks, seed):
    """Six players: two in the yard, one in the village, one walks, one each in the Nether and in the End."""
    place = load()
    yard_x, yard_z = place["yard"]
    room_x, room_z = place["room"]
    village_x, village_z = place["village"]

    def ground(x, z, command):
        return f"execute in {OVERWORLD} positioned {x} 0 {z} positioned over motion_blocking_no_leaves run {command}"

    start = (village_x - 70, village_z - 70)  # of the walker
    players = {
        "yard1": f"player yard1 spawn at {yard_x + 22} {YARD_HEIGHT} {yard_z + 16} facing 0 0 in {OVERWORLD} in survival",
        "yard2": f"player yard2 spawn at {yard_x + 28} {YARD_HEIGHT} {yard_z + 40} facing 90 0 in {OVERWORLD} in survival",
        "village": ground(village_x + 8, village_z + 8, "player village spawn in survival"),
        "walker": ground(*start, "player walker spawn in survival"),
        "nether": f"player nether spawn at {room_x} {ROOM_HEIGHT} {room_z} facing 180 0 in {NETHER} in survival",
        "end": f"execute in {END} positioned 40 0 20 positioned over motion_blocking run player end spawn in survival",
    }
    commands = collections.defaultdict(list, {
        # they have to stay alive for the whole run, and the dragon throws everybody without a roof into the void
        1: [f"effect give {name} {effect} infinite 4 true" for name in players for effect in ("resistance", "saturation", "fire_resistance", "water_breathing")]
           + ["execute at end run fill ~-4 ~-1 ~-4 ~4 ~4 ~4 obsidian hollow"],
        2: [
            "give yard1 egg 16", "player yard1 use interval 37",
            "give yard2 bow", "give yard2 arrow 64", "player yard2 turn 15 0",
            "give village diamond_pickaxe", "player village look down", "player village attack continuous",
            "give walker iron_sword", "player walker move forward", "player walker jump interval 11", "player walker attack interval 13",
            "give nether netherite_sword", "player nether attack interval 13",
            "give end ender_pearl 16", "player end jump interval 50",
        ],
        100: [f"summon tnt {yard_x + 24} {YARD_HEIGHT + 30} {yard_z + 24} {{fuse:200}}"],
        150: [f"setblock {village_x - 20} 120 {village_z} water", f"setblock {village_x} 120 {village_z - 20} lava"],
        210: [f"fill {village_x} 110 {village_z} {village_x + 3} 112 {village_z + 3} sand"],
        300: ["weather thunder"],
        700: ["weather clear"],
        1010: ["time set 12000"],
        1510: ["execute at village run summon lightning_bolt ~5 ~ ~5"],
        2010: [f"execute in {NETHER} run summon piglin {room_x} {ROOM_HEIGHT} {room_z - 3}"],
        3010: ["execute at village run summon pillager ~10 ~ ~10 {PatrolLeader:1b,Patrolling:1b}"],
        5010: ["weather rain"],
    })
    for tick in range(40, ticks, 40):
        commands[tick] += ["player walker turn 25 0", "player nether turn 40 0", f"player yard2 {'use continuous' if tick % 80 else 'stop'}"]
    for tick in range(500, ticks, 500):
        commands[tick].append(ground(*start, "tp walker ~ ~ ~"))  # otherwise it leaves the area sooner or later
    return {"seed": seed, "ticks": ticks, "areas": place["areas"], "players": players, "commands": commands}
