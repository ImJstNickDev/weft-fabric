"""Chunks that come and go, portals, and players who travel (group D). Nobody keeps the chunks loaded for these machines.

Items get lost or doubled where one place ends and another begins, so nearly everything here has a number.
"""
import hashlib

from . import machine

TICKS = 1600
STRAIGHT = tuple(("in a chunk", turns) for turns in range(4))  # a length of 1, 3, 5 or 7 chunks then begins at a chunk border
END = "minecraft:the_end"
NETHER = "minecraft:the_nether"
AWAY = 4096  # blocks from a machine to the place where its player waits: too far to matter, and not where the dragon lives


def owner(player):
    """The unique id of a fake player as the game writes it."""
    digest = bytearray(hashlib.md5(f"OfflinePlayer:{player}".encode()).digest())
    digest[6] = digest[6] & 0x0F | 0x30
    digest[8] = digest[8] & 0x3F | 0x80
    return "[I;" + ",".join(str(int.from_bytes(digest[i:i + 4], "big", signed=True)) for i in range(0, 16, 4)) + "]"


def barrel(plot, count=27):
    return "barrel{Items:[" + ",".join(plot.item(slot=slot) for slot in range(count)) + "]}"


def clock(plot, x, z, tick):
    """Two repeaters in a loop and a piston that pushes a block, 4 x 3 blocks. What starts it comes from the block to the west."""
    plot.fill(x, 0, z, x + 3, 0, z + 2, "stone", tick)
    plot.block(x, 1, z, "redstone_wire[east=side,south=side]", tick)
    plot.block(x + 1, 1, z, "repeater[facing=west,delay=4]", tick)
    plot.block(x + 2, 1, z, "redstone_wire[west=side,south=side]", tick)
    plot.block(x + 2, 1, z + 1, "redstone_wire[north=side,south=side]", tick)
    plot.block(x + 2, 1, z + 2, "redstone_wire[north=side,west=side,east=side]", tick)
    plot.block(x + 1, 1, z + 2, "repeater[facing=east,delay=4]", tick)
    plot.block(x, 1, z + 2, "redstone_wire[east=side,north=side]", tick)
    plot.block(x, 1, z + 1, "redstone_wire[north=side,south=side]", tick)
    plot.block(x + 3, 1, z + 2, "sticky_piston[facing=up]", tick)
    plot.block(x + 3, 2, z + 2, "stone", tick)
    plot.pulse(x - 1, 1, z + 1, tick + 5, length=3)


@machine("D1", "clock that its player leaves and finds again", (12, 5, 7), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: 100 < seen["events"]["tick"] < 330 and seen["items"]["cobblestone"] == 27)
def left_alone(plot):
    clock(plot, 1, 1, 5)
    plot.fill(7, 0, 1, 11, 0, 5, "stone")
    plot.block(8, 1, 3, "barrel", 5)
    plot.block(8, 2, 3, "hopper[facing=down]", 5)
    plot.block(8, 3, 3, barrel(plot), 5)
    plot.summon("cow", 10.5, 1.0, 3.5, "PersistenceRequired:1b,NoAI:1b", tick=5)
    player = plot.player(9.5, 1.0, 5.5, mode="creative")
    x, _, z = plot.at(9, 1, 5)
    for leaves, returns in ((200, 500), (700, 1100)):
        plot.send(player, END, x, 100, z + AWAY, leaves)
        plot.run(f"execute in minecraft:overworld run tp {player} {' '.join(map(str, plot.point(9.5, 1.0, 5.5)))}", returns)


# the pearl of a player without a network connection breaks without bringing its owner back
@machine("D3", "ender pearl that loads the land it crosses", (112, 40, 5), copies=STRAIGHT[:2], group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: seen["appeared"]["ender_pearl"] == 2 and not seen["entities"]["ender_pearl"] and seen["events"]["tick"] == 2)
def pearl(plot):
    player = plot.player(3.5, 6.0, 2.5, facing="east", mode="creative")
    x, y, z = plot.at(3, 6, 2)
    plot.fill(1, 5, 0, 5, 5, 4, "stone")
    plot.fill(101, 0, 0, 101, 30, 4, "stone", 5)
    plot.fill(100, 0, 0, 100, 30, 4, "target", 5)  # both pearls have to get here: each hit is one block tick
    plot.fill(90, 5, 0, 99, 5, 4, "stone", 5)
    for start in (100, 700):
        # the owner is gone at once, so only the pearl loads the land that it crosses. It takes him to the wall
        plot.send(player, "minecraft:overworld", x, y, z, start - 60)
        plot.summon("ender_pearl", 8.5, 12.0, 2.5, f"Owner:{owner(player)}", motion=(2.2, 0.9, 0.0), tick=start)
        plot.send(player, END, x, 100, z + AWAY, start + 1)


def station(plot, x):
    """Something of everything that can stand still, in one chunk: a clock, a hopper, a minecart, an item in the air and grass."""
    clock(plot, x + 1, 1, 8)
    plot.block(x + 7, 1, 3, "barrel", 8)
    plot.block(x + 7, 2, 3, "hopper[facing=down]", 8)
    plot.block(x + 7, 3, 3, barrel(plot), 8)
    plot.fill(x + 9, 0, 1, x + 14, 0, 5, "stone", 8)
    plot.fill(x + 9, 1, 2, x + 14, 1, 2, "rail[shape=east_west]", 8)
    plot.summon("minecart", x + 10.5, 1.1, 2.5, motion=(0.1, 0, 0), tick=60)
    plot.summon("item", x + 12.5, 4.5, 4.5, f"Item:{plot.item('stick')}", tick=60)
    plot.fill(x + 9, 0, 5, x + 14, 0, 5, "grass_block", 8)


@machine("D4", "chunks that tick, only tick blocks, or do nothing", (48, 5, 7), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: seen["items"]["cobblestone"] == 3 * 27 and 700 < seen["events"]["tick"] < 1100)
def rings(plot):
    # only the first of three chunks is asked for; later the last one, and in the end both
    for x in range(8, 48, 16):
        plot.load(x, 3, 1)
    for x in range(0, 48, 16):
        station(plot, x)
    plot.unload(24, 3, 40)
    plot.unload(40, 3, 40)
    plot.load(40, 3, 500)
    plot.unload(8, 3, 510)
    plot.load(8, 3, 1000)
    plot.unload(40, 3, 1200)
    plot.load(40, 3, 1400)


@machine("D5", "what moves 4, 5 and 6 chunks away from a player", (112, 5, 7), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["blocks"]["emerald_block"] == 1 and seen["items"]["cobblestone"] == 3 * 27)
def horizon(plot):
    # with a simulation distance of 4 and a view distance of 6: everything, only blocks, nothing at all
    plot.fill(0, 0, 0, 5, 0, 6, "stone")
    plot.player(3.5, 1.0, 3.5, facing="east", mode="creative")
    for number, x in enumerate((64, 80, 96)):
        station(plot, x)
        # gold for a hopper that has moved something, and an emerald for an item that has fallen
        plot.run(f"execute if items block {' '.join(map(str, plot.at(x + 7, 1, 3)))} container.* cobblestone run setblock {' '.join(map(str, plot.at(0, 1, number)))} gold_block",
                 TICKS - 10, unsure=True)
        plot.run(f"execute unless entity @e[type=item,{plot.within(x + 12, 4, 4, x + 12, 4, 4)}] run setblock {' '.join(map(str, plot.at(1, 1, number)))} emerald_block",
                 TICKS - 10, unsure=True)


@machine("D6", "chunk loader that keeps a farm at work", (12, 5, 7), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: 200 < seen["events"]["tick"] < 330 and seen["items"]["cobblestone"] == 27)
def chunk_loader(plot):
    player = plot.player(9.5, 1.0, 5.5, mode="creative")
    x, y, z = plot.at(10, 1, 2)
    clock(plot, 1, 1, 5)
    plot.fill(7, 0, 1, 11, 0, 5, "stone")
    plot.block(8, 1, 3, "barrel", 5)
    plot.block(8, 2, 3, "hopper[facing=down]", 5)
    plot.block(10, 1, 2, "chunkloaders:single_chunk_loader", 5)
    plot.run(f"weft-testkit keep-chunk {plot.dimension} {player} {x} {y} {z}", 10)
    plot.send(player, END, x, 100, z + AWAY, 100)
    plot.block(8, 3, 3, barrel(plot), 300)  # nobody is near when the items begin to move
    plot.smash(10, 1, 2, 1000)  # from now on nobody keeps the chunk
    plot.load(8, 3, 1500)  # only what is loaded can be counted at the end


@machine("D8", "things that go through a Nether portal", (9, 6, 9), copies=STRAIGHT, group="flows", ticks=TICKS, dimension="minecraft:the_nether", loaded=False,
         works=lambda seen: seen["there entities"]["chest_minecart"] == 1 and seen["there blocks"]["sand"] + seen["there ground"]["sand"] + seen["ground"]["sand"] == 1 and seen["there items"]["cobblestone"] == 27 and seen["there ground"]["cobblestone"] + seen["there ground"]["shulker_box"] == 9)
def portal(plot):
    x, y, z = plot.at(4, 1, 4)
    there = plot.beside("minecraft:overworld", (8 * x - 6, y - 1, 8 * z - 6), (13, 6, 13))
    plot.load(4, 4, 1)
    there.load(6, 6, 1)
    _portal(plot, 4, 4, 8)
    _portal(there, 6, 6, 8)
    clock(there, 1, 0, 8)
    there.unload(6, 6, 60)
    numbered = ",".join(plot.item(slot=slot) for slot in range(27))
    plot.summon("chest_minecart", 4.5, 1.2, 4.5, f"Items:[{numbered}]", tick=100)
    for number in range(8):
        plot.summon("item", 4.5, 1.5, 4.5, f"Item:{plot.item()}", tick=110 + 9 * number)
    plot.summon("falling_block", 4.5, 2.5, 4.5, 'BlockState:{Name:"minecraft:sand"},Time:1', tick=300)
    box = plot.item("shulker_box", components=',"minecraft:container":[' + ",".join(f"{{slot:{slot},item:{plot.item('stick')}}}" for slot in range(5)) + "]")
    plot.summon("item", 4.5, 1.5, 4.5, f"Item:{box}", tick=600)
    plot.summon("horse", 4.5, 1.2, 4.5, "PersistenceRequired:1b,Tame:1b,NoAI:1b,equipment:{saddle:" + plot.item("saddle") + "}", tick=700)
    there.load(6, 6, 1300)


def _portal(place, x, z, tick):
    """A lit portal of 2 x 3 blocks whose first block is at x, 1, z."""
    place.fill(x - 3, 0, z - 3, x + 3, 0, z + 3, "stone", tick)
    place.fill(x - 1, 0, z, x + 2, 4, z, "obsidian", tick)
    place.fill(x, 1, z, x + 1, 3, z, "nether_portal[axis=x]", tick)


@machine("D10", "hoppers through chunks that come and go", (80, 4, 5), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: seen["items"]["cobblestone"] == 5 * 27 and seen["events"]["items"] > 4000)
def long_chain(plot):
    for x in range(8, 80, 16):
        plot.load(x, 2, 1)
    for x in range(79):
        plot.block(x, 1, 2, "hopper[facing=east]", 8)
    plot.block(79, 1, 2, "barrel", 8)
    for x in range(1, 80, 16):
        plot.block(x, 2, 2, barrel(plot), 8)
    # one chunk after the other is the only one that is asked for
    chunks = range(8, 80, 16)
    for x in chunks[1:]:
        plot.unload(x, 2, 100)
    for turn, (before, x) in enumerate(((8, 72), (72, 40), (40, 8), (8, 56), (56, 24))):
        plot.unload(before, 2, 300 + 200 * turn)
        plot.load(x, 2, 310 + 200 * turn)
    for x in (8, 40, 56, 72):
        plot.load(x, 2, 1300)


@machine("D11", "items in many places while the chunk comes and goes", (14, 5, 14), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False,
         works=lambda seen: seen["entities"]["chest_minecart"] == 1 and seen["entities"]["zombie"] == 1 and seen["ground"]["shulker_box"] == 1)
def everywhere(plot):
    plot.load(7, 7, 1)
    plot.fill(0, 0, 0, 13, 4, 13, "glass", 8)
    plot.fill(1, 1, 1, 12, 3, 12, "air", 8)
    keep = "PersistenceRequired:1b,NoAI:1b"
    inside = ',"minecraft:container":[' + ",".join(f"{{slot:{slot},item:{plot.item('stick')}}}" for slot in range(9)) + "]"
    plot.summon("item", 2.5, 1.0, 2.5, f"Item:{plot.item('shulker_box', components=inside)}", tick=10)
    plot.summon("item", 4.5, 1.0, 2.5, f"Item:{plot.item('diamond_sword')}", tick=10)
    plot.summon("chest_minecart", 6.5, 1.0, 2.5, "Items:[" + ",".join(plot.item(slot=slot) for slot in range(27)) + "]", tick=10)
    plot.summon("hopper_minecart", 8.5, 1.0, 2.5, "Items:[" + ",".join(plot.item(slot=slot) for slot in range(5)) + "]", tick=10)
    plot.summon("oak_chest_boat", 10.5, 1.0, 2.5, "Items:[" + ",".join(plot.item(slot=slot) for slot in range(27)) + "]", tick=10)
    plot.summon("zombie", 2.5, 1.0, 5.5, keep + ",IsBaby:0b,equipment:{mainhand:" + plot.item("iron_sword") + ",head:" + plot.item("iron_helmet") + "}", tick=10)
    plot.summon("villager", 4.5, 1.0, 5.5, keep + ",Inventory:[" + ",".join(plot.item("bread") for _ in range(3)) + "]", tick=10)
    plot.summon("armor_stand", 6.5, 1.0, 5.5, "equipment:{chest:" + plot.item("iron_chestplate") + "}", tick=10)
    plot.summon("allay", 8.5, 1.0, 5.5, keep + ",Inventory:[" + plot.item("amethyst_shard") + "]", tick=10)
    plot.block(10, 1, 5, "stone", 10)
    plot.summon("item_frame", 10.5, 2.03, 5.5, f"Facing:1b,Item:{plot.item('clock')}", tick=12)
    plot.block(2, 1, 8, "travelersbackpack:standard", 10)
    plot.summon("item", 4.5, 1.0, 8.5, f"Item:{plot.item('travelersbackpack:standard')}", tick=10)
    plot.block(6, 1, 8, barrel(plot), 10)
    plot.block(8, 1, 8, "decorated_pot{item:" + plot.item("brick") + "}", 10)
    plot.block(10, 1, 8, "chiseled_bookshelf[slot_0_occupied=true]{Items:[" + plot.item("book", 0) + "]}", 10)
    plot.block(2, 1, 11, "lectern[has_book=true]{Book:" + plot.item("written_book") + "}", 10)
    plot.block(4, 1, 11, "campfire[lit=false]{Items:[" + plot.item("beef", 0) + "]}", 10)
    plot.block(6, 1, 11, "jukebox[has_record=true]{RecordItem:" + plot.item("music_disc_cat") + "}", 10)
    for start in range(100, 1300, 300):
        plot.unload(7, 7, start)
        plot.load(7, 7, start + 100)


@machine("D12", "portal that has to be made, where bedrock is in the way", (9, 6, 9), copies=STRAIGHT, group="flows", ticks=TICKS, dimension=NETHER, loaded=False,
         works=lambda seen: seen["there blocks"]["nether_portal"] == 6 and not seen["there blocks"]["bedrock"] and seen["there ground"]["cobblestone"] == 3)
def new_portal(plot):
    x, y, z = (int(value // 1) for value in plot.point(4.5, 1.0, 4.5))
    x, z = 8 * x + 4, 8 * z + 4  # where an item in the middle of the block comes out
    there = plot.beside("minecraft:overworld", (x - 6, y - 2, z - 6), (13, 7, 13))
    plot.load(4, 4, 1)
    there.load(6, 6, 1)
    _portal(plot, 4, 4, 8)
    # in the floor, in the frame or where the air of the portal has to be, for both directions of the portal
    for block in ((6, 1, 6), (5, 1, 5), (7, 3, 6), (6, 3, 7)):
        there.block(*block, "bedrock", 8)
    there.unload(6, 6, 40)
    for tick in (100, 130, 500):  # the last one comes when the chunk on the other side is gone again
        plot.summon("item", 4.5, 1.0, 4.5, f"Item:{plot.item()}", tick=tick)
    there.load(6, 6, 1300)


# The question loads the chunk where the structure begins, and with it its points of interest. These stay, so from now on everybody near knows the village.
@machine("D13", "villager who hears of a village because somebody asked for its structure", (14, 6, 7), copies=STRAIGHT, group="flows", ticks=TICKS,
         works=lambda seen: seen["blocks"]["emerald_block"] == 1 and seen["entities"]["villager"] == 1)
def far_village(plot):
    plot.village(87, 2, 3, seen_from=(7, 2, 3))  # five chunks away: near enough to walk towards it, too far to look for a bed there
    plot.fill(0, 0, 0, 13, 5, 6, "glass")
    plot.fill(1, 1, 1, 12, 4, 5, "air")
    plot.summon("villager", 3.5, 1.0, 3.5, "PersistenceRequired:1b", tick=20)
    inside, roof = (" ".join(map(str, plot.at(7, y, 3))) for y in (2, 5))
    asked = '{condition:"minecraft:location_check",predicate:{structures:"minecraft:swamp_hut"}}'
    plot.run(f"execute positioned {inside} if predicate {asked} run setblock {roof} emerald_block", 200)
