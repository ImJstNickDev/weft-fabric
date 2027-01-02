"""Mobs, farms, explosions and plants (group C)."""
from . import BOTTOM, EVERYWHERE, machine
from .edges import AWAY, END, NETHER, STRAIGHT

FEW = EVERYWHERE[::5]  # four copies: every direction once, in four of the positions
SAFE = "PersistenceRequired:1b"


def pen(plot, floor="stone", wall="glass"):
    """Fills the box with walls, a floor and a roof."""
    x, y, z = plot.size
    plot.fill(0, 0, 0, x - 1, y - 1, z - 1, wall)
    if floor != wall:
        plot.fill(0, 0, 0, x - 1, 0, z - 1, floor)
    plot.fill(1, 1, 1, x - 2, y - 2, z - 2, "air")


def dark_room(plot, room, opened, built=2, roof="bedrock"):
    """A room of stone, given as (x, z, width, depth), in which the monsters of the plains appear from the tick `opened` on.

    Nothing appears on bedrock. The Nether and the End are dark everywhere, so the roof would fill up there as well.
    """
    x, z, width, depth = room
    x2, z2 = x + width - 1, z + depth - 1
    plot.fill(x, 0, z, x2, 4, z2, "stone", built)
    if roof != "stone":  # then the ground above is the roof
        plot.fill(x, 5, z, x2, 5, z2, roof, built)
    plot.run(f"fillbiome {' '.join(map(str, plot.at(x, 0, z)))} {' '.join(map(str, plot.at(x2, 5, z2)))} minecraft:plains", built)
    plot.fill(x + 1, 1, z + 1, x2 - 1, 4, z2 - 1, "air", opened)


def look(plot, room, marker, tick):
    """Shows what is in a dark room at this tick: a block of gold for monsters, lapis for nothing. Bats have a limit of their own."""
    monsters = f"@e[type=!player,type=!bat,type=!item,type=!experience_orb,{_inside(plot, room)}]"
    for word, block in (("if", "gold_block"), ("unless", "lapis_block")):
        plot.run(f"execute {word} entity {monsters} run setblock {' '.join(map(str, plot.at(*marker)))} {block}", tick, unsure=True)


def clear(plot, room, tick):
    plot.run(f"kill @e[type=!player,{_inside(plot, room)}]", tick, unsure=True)


def _inside(plot, room):
    x, z, width, depth = room
    return plot.within(x + 1, 1, z + 1, x + width - 2, 4, z + depth - 2)


def husks(plot, x, z, count):
    """Monsters that do nothing but count for the limit, 8 in a row."""
    plot.fill(x, 0, z, x + 7, 0, z + (count - 1) // 8, "stone")
    for number in range(count):
        plot.summon("husk", x + 0.5 + number % 8, 1.0, z + 0.5 + number // 8, "NoAI:1b,Silent:1b")


@machine("C1", "150 TNT in one tick", (11, 11, 11), copies=FEW, works=lambda seen: seen["appeared"]["tnt"] == 150 and not seen["entities"]["tnt"] and seen["blocks"]["dirt"] < 243)
def many_tnt(plot):
    pen(plot, "obsidian", "obsidian")
    plot.fill(1, 1, 1, 9, 3, 9, "dirt")
    for number in range(150):
        plot.summon("tnt", 5.5, 4.0, 5.5, "fuse:60", tick=20)


@machine("C2", "TNT cannon", (40, 24, 7), copies=FEW, works=lambda seen: seen["appeared"]["tnt"] == 5 * 13 and 0 < seen["blocks"]["white_wool"] < 24 * 7 - 20)
def cannon(plot):
    plot.fill(0, 0, 0, 5, 1, 6, "obsidian")
    plot.block(2, 1, 3, "water")
    plot.block(3, 1, 3, "smooth_stone_slab")
    # the wall at the other end that it has to hit
    plot.fill(38, 0, 0, 38, 23, 6, "white_wool")
    plot.fill(39, 0, 0, 39, 23, 6, "obsidian")
    for start in range(20, 520, 100):
        for number in range(12):
            plot.summon("tnt", 2.5, 1.0, 3.5, "fuse:40", tick=start)
        plot.summon("tnt", 3.5, 1.5, 3.5, "fuse:52", tick=start)


@machine("C3", "30 cows in one block", (3, 5, 3), works=lambda seen: seen["entities"]["cow"] == 24)
def cows(plot):
    pen(plot)
    for number in range(30):  # two that stand at the very same point do not push each other
        plot.summon("cow", 1.46 + number % 6 * 0.016, 1.0, 1.46 + number // 6 * 0.02, SAFE, tick=5)


@machine("C4", "stacks of boats and shulkers", (5, 9, 5), works=lambda seen: seen["entities"]["oak_boat"] == 5 and seen["entities"]["shulker"] == 2 and seen["entities"]["painting"] == 1)
def stacks(plot):
    pen(plot)
    for number in range(5):
        plot.summon("oak_boat", 1.7 + number * 0.05, 1.5 + number * 0.8, 1.7, facing="east", tick=5)
    plot.summon("shulker", 3.5, 1.0, 3.5, SAFE + ",Peek:100b", tick=5)
    plot.summon("shulker", 3.5, 2.0, 3.5, SAFE + ",Peek:0b", tick=5)
    plot.summon("oak_boat", 3.5, 4.5, 3.5, tick=10)
    plot.run(f"kill @e[type=oak_boat,{plot.within(3, 4, 3, 3, 10, 3)}]", 200)
    # a painting falls down if something hard touches it, so only the one that is not beside a shulker stays
    for x, y in ((2, 1), (1, 6)):
        plot.summon("painting", x + 0.5, y, 3.5, f'variant:"minecraft:kebab",facing:{(2 + plot.turns) % 4}b', tick=20)


@machine("C5", "zombies that walk to a hole", (64, 9, 7), copies=FEW, works=lambda seen: seen["entities"]["zombie"] == 3 and not seen["blocks"]["turtle_egg"])
def far_zombies(plot):
    # the player is at one end; how far a mob is from the player must not matter
    pen(plot, "stone", "stone")
    plot.fill(1, 1, 1, 62, 3, 5, "stone")
    plot.player(1.5, 4.0, 3.5, facing="east", mode="creative")
    for x in (10, 38, 56):
        # a corridor that ends in a hole of three blocks, with a pressure plate and an egg that they want to trample
        plot.fill(x - 1, 4, 2, x + 5, 6, 4, "glass")
        plot.fill(x, 4, 3, x + 4, 6, 3, "air")
        plot.fill(x + 3, 1, 3, x + 4, 3, 3, "air")
        plot.block(x + 3, 1, 3, "stone_pressure_plate")
        plot.block(x + 4, 1, 3, "turtle_egg")
        plot.summon("zombie", x + 0.5, 4.0, 3.5, SAFE + ",IsBaby:0b,CanPickUpLoot:0b", tick=5)
        # by the time the way is free they have stood still for a while
        plot.fill(x + 2, 4, 3, x + 2, 6, 3, "glass")
        plot.fill(x + 2, 4, 3, x + 2, 6, 3, "air", 230)


@machine("C6", "iron farm", (19, 8, 19), copies=FEW, ticks=2400, works=lambda seen: seen["appeared"]["iron_golem"] >= 3 and seen["entities"]["villager"] == 4)
def iron_farm(plot):
    pen(plot, "stone", "barrier")
    # villagers that have slept see a zombie, call a golem, and somebody takes the golem away
    for x, z in ((8, 8), (10, 8), (8, 10), (10, 10)):
        villager = f'{{id:"minecraft:villager",{SAFE},Brain:{{memories:{{"minecraft:last_slept":{{value:0L}}}}}}}}'
        plot.summon("minecart", x + 0.5, 1.0, z + 0.5, f"Passengers:[{villager}]", tick=5)
    plot.summon("zombie", 9.5, 1.0, 9.5, SAFE + ",NoAI:1b,Invulnerable:1b,IsBaby:0b", tick=5)
    for tick in range(350, 2400, 350):
        plot.kill("iron_golem", tick)


@machine("C7", "villager who cannot get out of his box", (12, 5, 5), works=lambda seen: seen["entities"]["villager"] == 1 and seen["blocks"]["gold_block"] == 4)
def boxed_villager(plot):
    pen(plot)
    plot.fill(1, 1, 1, 3, 3, 3, "glass")
    plot.fill(2, 1, 2, 3, 2, 2, "air")
    # he thinks that he fits below the trapdoor, so he gets stuck again and again on his way to the cat and to his bed
    plot.block(3, 2, 2, "oak_trapdoor[half=top,facing=west]")
    plot.block(8, 1, 2, "red_bed[part=foot,facing=east]")
    plot.block(9, 1, 2, "red_bed[part=head,facing=east]")
    plot.summon("villager", 2.5, 1.0, 2.5, SAFE, tick=5)
    plot.summon("cat", 7.5, 1.0, 2.5, SAFE + ",NoAI:1b", facing="west", tick=5)
    farmer = f'@e[type=villager,{plot.within(2, 1, 2, 3, 1, 2)},nbt={{VillagerData:{{profession:"minecraft:farmer"}}}}]'
    for number in range(4):
        # there is work now and then, and he must have found it after 45 ticks
        start = 300 + number * 230
        plot.block(1, 1, 2, "composter", start)
        plot.run(f"execute if entity {farmer} run setblock {' '.join(map(str, plot.at(4 + number, 4, 4)))} gold_block", start + 45, unsure=True)
        plot.block(1, 1, 2, "glass", start + 60)


@machine("C8", "raid", (91, 14, 91), copies=FEW[:2], group="raid", ticks=2450, random=True, level=BOTTOM,
         works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["blocks"]["lapis_block"] == 1 and seen["blocks"]["emerald_block"] == 1
         and seen["appeared"]["pillager"] >= 70 + 10 + 4 and seen["appeared"]["ravager"] and seen["entities"]["pillager"] >= 4)
def raid(plot):
    room = (0, 0, 18, 91)
    ground = 5
    plot.fill(0, ground, 0, 90, ground, 90, "stone")
    for wall in ((0, 0, 90, 0), (0, 90, 90, 90), (0, 0, 0, 90), (90, 0, 90, 90)):  # a wave appears in one place near the edge, and its raiders push each other
        plot.fill(wall[0], ground + 1, wall[1], wall[2], ground + 3, wall[3], "glass")
    dark_room(plot, room, opened=150, roof="stone")
    # a village is a villager with a job
    plot.fill(43, ground + 1, 43, 47, ground + 4, 47, "glass")
    plot.fill(44, ground + 1, 44, 46, ground + 3, 46, "air")
    plot.block(46, ground + 1, 45, "composter", 2)
    plot.summon("villager", 44.5, ground + 1.0, 45.5, SAFE + ",Invulnerable:1b", tick=5)
    # the player stands on the box and is too high up for all that come
    plot.fill(44, ground + 7, 44, 46, ground + 7, 46, "stone")
    player = plot.player(45.5, ground + 8.0, 45.5, mode="creative")

    def omen(level, tick):
        """A bottle. If the omen turns into that of a raid at once, the raid begins after one second instead of 30."""
        plot.run(f"effect give {player} bad_omen 6000 {level - 1}", tick)
        hurry(level, tick + 4)

    def hurry(level, tick):
        plot.run(f"effect clear {player} raid_omen", tick, unsure=True)
        plot.run(f"effect give {player} raid_omen 1 {level - 1}", tick)

    # raiders do not count for the limit of 70 monsters, until they are too far away from the village
    omen(1, 100)
    for number in range(70):
        plot.summon("pillager", 20.5 + number % 14, ground + 1.0, 40.5 + number // 14, "NoAI:1b,Silent:1b,CanJoinRaid:1b", tick=130)
    look(plot, room, (0, 13, 0), 258)
    plot.run(f"execute as @e[type=pillager,{plot.within(20, ground + 1, 40, 34, ground + 2, 45)}] at @s run tp @s ~ ~113 ~", 260)
    clear(plot, room, 285)
    look(plot, room, (0, 13, 1), 430)
    plot.run(f"kill @e[type=pillager,{plot.within(20, ground + 114, 40, 34, ground + 115, 45)}]", 432)
    clear(plot, room, 432)
    plot.fill(1, 1, 1, 16, 4, 89, "stone", 433)
    # the leader of the first wave dies, and another one takes his banner, also where mobs may not change the world
    plot.run("gamerule mobGriefing false", 560)
    plot.run(f"kill @e[type=#minecraft:raiders,nbt={{PatrolLeader:1b}},{plot.within(0, 0, 0, 90, 13, 90)}]", 590)
    banner = 'nbt={equipment:{head:{id:"minecraft:white_banner"}}}'
    plot.run(f"execute if entity @e[type=#minecraft:raiders,{banner},{plot.within(0, 0, 0, 90, 13, 90)}] run setblock {' '.join(map(str, plot.at(0, 13, 2)))} emerald_block", 745, unsure=True)
    plot.run("gamerule mobGriefing true", 750)
    # victory after three waves. A raid that is over still takes the omen, and has enough of it. So the next one waits until the raid is gone
    for tick in range(750, 1450, 20):
        plot.kill("#minecraft:raiders", tick)
    omen(5, 1470)
    omen(1, 1510)
    hurry(1, 2070)


@machine("C9", "gold farm with a portal", (57, 23, 17), copies=FEW, group="spawning", random=True, level=BOTTOM,
         works=lambda seen: seen["appeared"]["zombified_piglin"] >= 60 and seen["blocks"]["lapis_block"] == 1 and seen["blocks"]["gold_block"] == 1)
def gold_farm(plot):
    plot.run("gamerule randomTickSpeed 900")
    plot.fill(0, 0, 0, 22, 0, 6, "obsidian")
    plot.fill(0, 0, 3, 22, 22, 3, "obsidian")
    plot.fill(1, 1, 3, 21, 21, 3, "nether_portal[axis=x]")
    plot.player(11.5, 1.0, 5.5, mode="creative")
    x, _, z = plot.at(11, 1, 3)
    plot.visits.append((NETHER, x // 8, z // 8))  # what they drop falls through the portal
    # nothing appears in the dark as long as the piglins fill what the others leave of the limit
    husks(plot, 26, 0, 62)
    room = (40, 0, 17, 17)
    dark_room(plot, room, opened=200)
    look(plot, room, (24, 1, 0), 290)
    plot.kill("husk", 292)
    look(plot, room, (24, 1, 1), 500)
    for tick in range(292, 1200, 200):  # before they may use the portal
        plot.kill("zombified_piglin", tick)


@machine("C11", "limits of players who are alone or share land", (48, 7, 17), copies=FEW, group="spawning", random=True, level=BOTTOM,
         works=lambda seen: seen["blocks"]["lapis_block"] == 1 and seen["there blocks"]["gold_block"] == 2)
def two_players(plot):
    x, y, z = plot.corner
    far = z + 40_000
    alone = plot.beside("minecraft:overworld", (x, y, far), plot.size)
    shared = plot.beside(NETHER, (x, 4, far), (160, 7, 17))
    for place, start in ((plot, 30), (alone, 30), (shared, 64)):
        room = (start, 0, 18, 17)
        place.fill(0, 0, 0, 5, 0, 16, "stone")
        place.player(2.5, 1.0, 8.5, facing="east", mode="creative")
        dark_room(place, room, opened=60)
        look(place, room, (0, 1, 0), 600)
        clear(place, room, 601)
    husks(plot, 6, 0, 75)
    husks(shared, 6, 0, 75)
    # the second player near this room is too far away from the husks of the first one, and one player with room for more is enough
    shared.fill(148, 0, 0, 153, 0, 16, "stone")
    shared.player(150.5, 1.0, 8.5, facing="west", mode="creative")


@machine("C12", "where monsters appear around a player", (304, 7, 16), copies=STRAIGHT, group="spawning", random=True, level=BOTTOM, loaded=False,
         works=lambda seen: seen["blocks"]["gold_block"] == 4 and seen["blocks"]["lapis_block"] == 3)
def circle(plot):
    # the player is in the middle of 19 chunks. With a view distance of 6 and a simulation distance of 4 mobs only move up to
    # 4 chunks away from him, but they appear up to 6 chunks away
    middle = 9 * 16
    plot.fill(middle + 5, 0, 5, middle + 10, 0, 10, "stone")
    plot.player(middle + 8.0, 1.0, 8.0, facing="east", mode="creative")
    for away in (-9, -7, 8):
        plot.load(middle + 16 * away + 8, 8, 1)
    # too near, right, mobs do not move, nothing moves; then beside a chunk that is kept at work, in such a chunk, and too far away
    for number, away in enumerate((1, 3, 5, 6, 7, -7, -9)):
        room = (middle + 16 * away, 0, 16, 16)
        dark_room(plot, room, opened=60, built=8)
        look(plot, room, (middle + 5 + number // 6, 1, 5 + number % 6), 600)
        clear(plot, room, 601)


@machine("C10", "spawner farm beside a dark one", (76, 7, 48), copies=FEW, group="spawning", random=True, level=BOTTOM,
         works=lambda seen: seen["appeared"]["zombie"] >= 8 and seen["blocks"]["lapis_block"] == 1 and seen["blocks"]["gold_block"] == 1)
def spawner(plot):
    plot.fill(0, 0, 0, 12, 6, 12, "stone")
    plot.fill(1, 1, 1, 11, 5, 11, "air")
    plot.block(6, 3, 6, 'spawner{SpawnData:{entity:{id:"minecraft:zombie"}},Delay:20s,MinSpawnDelay:20s,MaxSpawnDelay:40s,SpawnCount:4s,MaxNearbyEntities:10s,RequiredPlayerRange:16s,SpawnRange:4s}')
    plot.player(1.5, 1.0, 1.5, mode="creative")
    # with the zombies of the spawner there are 70 monsters, so nothing appears in the dark
    husks(plot, 15, 0, 62)
    room = (28, 0, 48, 48)
    dark_room(plot, room, opened=200)
    look(plot, room, (14, 1, 0), 480)
    # now there are 8 free places for several chunks: the order in which they are asked decides who gets them
    plot.block(6, 3, 6, "air", 482)
    plot.kill("zombie", 482)
    look(plot, room, (14, 1, 1), 519)
    for tick in range(520, 1200, 20):
        clear(plot, room, tick)


@machine("C22", "monsters far away from all players", (48, 7, 17), at=(END, (AWAY, 4, AWAY)), group="spawning", random=True,
         works=lambda seen: seen["blocks"]["lapis_block"] == 1 and seen["blocks"]["gold_block"] == 1)
def world_limit(plot):
    # shulkers never leave, so they fill the limit of the whole world although nobody is near them
    x, y, z = plot.corner
    there = plot.beside(END, (x, y, z + 1024), (16, 7, 16))
    there.fill(0, 0, 0, 15, 0, 15, "stone")
    for number in range(75):
        there.summon("shulker", 0.5 + number % 15, 1.0, 0.5 + number // 15, "NoAI:1b,Silent:1b")
    plot.fill(0, 0, 0, 5, 0, 16, "stone")
    plot.player(2.5, 1.0, 8.5, facing="east", mode="creative")
    room = (30, 0, 18, 17)
    dark_room(plot, room, opened=60)
    look(plot, room, (0, 1, 0), 500)
    there.kill("shulker", 501)
    look(plot, room, (0, 1, 1), 1000)


@machine("C13", "despawning", (60, 5, 5), copies=FEW, ticks=2400, random=True,
         works=lambda seen: 0 < seen["entities"]["skeleton"] < 60 and seen["entities"]["husk"] == 5 and seen["there blocks"]["gold_block"] == 1)
def despawning(plot):
    pen(plot, "stone", "stone")
    plot.player(1.5, 1.0, 2.5, facing="east", mode="creative")
    # near the player they stay, far away one after the other disappears
    plot.fill(30, 1, 1, 34, 3, 3, "stone")
    for number in range(5):
        plot.summon("husk", 20.5 + number, 1.0, 2.5, "IsBaby:0b", tick=5)
    for number in range(60):
        plot.summon("skeleton", 40.5 + number % 18, 1.0, 1.5 + number % 3, tick=5)
    # above the player are two floors: 125 blocks away, and 129 blocks, where they disappear at once
    x, y, z = plot.at(1, 0, 2)
    there = plot.beside("minecraft:overworld", (x - 2, y + 125, z - 2), (5, 9, 5))
    pen(there, "stone", "stone")
    there.fill(1, 4, 1, 3, 4, 3, "stone")
    for number in range(18):
        there.summon("skeleton", 1.5 + number % 3, 1.0 + number // 9 * 4, 1.5 + number // 3 % 3, tick=5)
    near, far = (f"@e[type=skeleton,{there.within(1, y, 1, 3, y + 1, 3)}]" for y in (1, 5))
    there.run(f"execute if entity {near} unless entity {far} run setblock {' '.join(map(str, there.at(0, 8, 0)))} gold_block", 300, unsure=True)


@machine("C14", "plants", (15, 12, 11), copies=FEW, group="fast growth", random=True,
         works=lambda seen: seen["blocks"]["bamboo"] > 11 and seen["blocks"]["sugar_cane"] > 11 and seen["blocks"]["kelp_plant"] > 2 and seen["blocks"]["oak_log"] + seen["blocks"]["birch_log"] > 0)
def plants(plot):
    plot.run("gamerule randomTickSpeed 60")
    plot.fill(0, 0, 0, 14, 0, 10, "dirt")
    plot.fill(0, 1, 0, 14, 1, 10, "farmland[moisture=7]")
    plot.fill(7, 1, 0, 7, 1, 10, "water")
    for row, crop in enumerate(("wheat", "carrots", "potatoes", "beetroots", "melon_stem", "pumpkin_stem")):
        plot.fill(row, 2, 0, row, 2, 4, crop)
    plot.fill(8, 1, 0, 8, 1, 10, "grass_block")
    plot.fill(8, 2, 0, 8, 2, 10, "sugar_cane")
    plot.fill(10, 1, 0, 14, 1, 10, "grass_block")
    plot.fill(10, 2, 0, 10, 2, 10, "bamboo_sapling")
    plot.block(12, 2, 3, "oak_sapling[stage=1]")
    plot.block(13, 2, 8, "birch_sapling[stage=1]")
    plot.fill(0, 1, 6, 5, 6, 10, "glass")
    plot.fill(1, 1, 7, 4, 1, 9, "sand")
    plot.fill(1, 2, 7, 4, 6, 9, "water")
    plot.fill(2, 2, 7, 3, 2, 9, "kelp", 5)
    for x in range(15):
        plot.block(x, 11, 5, "glowstone")


@machine("C15", "lava beside wood", (9, 6, 9), copies=FEW, group="fast growth", random=True,
         works=lambda seen: seen["blocks"]["oak_planks"] < 36 and seen["blocks"]["crafting_table"] == 7 and seen["events"]["tick"] > 300)
def lava(plot):
    plot.fill(0, 0, 0, 8, 0, 8, "stone")
    plot.fill(1, 0, 1, 7, 0, 7, "lava")
    plot.fill(0, 1, 0, 8, 1, 0, "oak_planks")
    plot.fill(0, 1, 8, 8, 3, 8, "oak_planks")
    plot.fill(0, 1, 1, 0, 2, 7, "white_wool")
    plot.fill(8, 1, 1, 8, 1, 7, "crafting_table")  # lava sets them on fire, but they do not burn away
    plot.block(4, 4, 4, "glass")
    plot.player(4.5, 5.0, 4.5, mode="creative")  # without a player near it lava does not light anything


@machine("C16", "beehive with a blocked front", (7, 6, 7), works=lambda seen: seen["appeared"]["bee"] == 3)
def bees(plot):
    pen(plot)
    bee = '{entity_data:{id:"minecraft:bee"},ticks_in_hive:0,min_ticks_in_hive:80}'
    plot.block(3, 2, 3, f"bee_nest[facing=south]{{bees:[{bee},{bee},{bee}]}}")
    plot.block(3, 2, 4, "stone")
    plot.block(5, 1, 5, "poppy")
    plot.block(3, 2, 4, "air", 300)


@machine("C17", "wandering trader and patrol", (97, 6, 97), copies=EVERYWHERE[:1], group="visitors", random=True,
         works=lambda seen: seen["appeared"]["wandering_trader"] and seen["appeared"]["trader_llama"] and seen["appeared"]["pillager"] > 1)
def visitors(plot):
    plot.fill(0, 0, 0, 96, 0, 96, "stone")
    for x in (0, 49):
        plot.run(f"fillbiome {' '.join(map(str, plot.at(x, 0, 0)))} {' '.join(map(str, plot.at(x + 47, 2, 96)))} minecraft:plains", 2)
    plot.run("time set 121000")  # patrols come from the fifth day on
    plot.player(48.5, 1.0, 48.5, mode="creative")
    plot.player(48.5, 4.0, 50.5, mode="spectator")  # the timer of the patrols goes on for him as well
    # one try in five brings a patrol, one in thirteen the trader
    for tick in range(20, 1200, 40):
        plot.run("weft-testkit patrol-in 20", tick)
    for tick in range(20, 1200, 10):
        plot.run("weft-testkit trader-in 5", tick)


@machine("C18", "arrow that stays in the air", (5, 6, 5), ticks=1600, works=lambda seen: seen["entities"]["arrow"] == 1)
def arrow(plot):
    pen(plot)
    plot.summon("arrow", 2.5, 3.0, 2.5, "NoGravity:1b,pickup:1b", tick=5)
    plot.summon("arrow", 2.5, 4.0, 1.5, "pickup:1b", tick=5)


@machine("C19", "player in a hole full of cows", (3, 5, 3), copies=FEW, works=lambda seen: not seen["entities"]["player"] and seen["entities"]["cow"] == 24)
def crushed_player(plot):
    pen(plot)
    plot.player(1.5, 1.0, 1.5)
    for number in range(24):
        plot.summon("cow", 1.46 + number % 6 * 0.016, 1.0, 1.46 + number // 6 * 0.02, SAFE + ",Invulnerable:1b", tick=5)


@machine("C20", "bees that make wheat grow", (9, 6, 9), copies=FEW, works=lambda seen: seen["entities"]["bee"] == 2 and seen["blocks"]["gold_block"] == 1)
def gardeners(plot):
    pen(plot, "dirt")
    plot.fill(1, 0, 1, 7, 0, 7, "farmland[moisture=7]")
    plot.fill(1, 1, 1, 7, 1, 7, "wheat")
    plot.block(4, 4, 4, "bee_nest[facing=south]")
    # they carry pollen and may not go home yet, so they fly around above the wheat; each has five of its ten plants left
    nest = ",".join(map(str, plot.at(4, 4, 4)))
    for x in (2.5, 6.5):
        plot.summon("bee", x, 2.5, 2.5, f"{SAFE},HasNectar:1b,CropsGrownSincePollination:5,CannotEnterHiveTicks:5000,hive_pos:[I;{nest}]", tick=5)
    done = f"@e[type=bee,{plot.within(0, 0, 0, 8, 5, 8)},nbt={{CropsGrownSincePollination:10}}]"
    plot.run(f"execute if entity {done} run setblock {' '.join(map(str, plot.at(0, 5, 0)))} gold_block", 1190, unsure=True)


@machine("C21", "zombies that kill villagers", (21, 4, 5), copies=FEW, group="spawning", random=True, level=BOTTOM,
         works=lambda seen: 0 < seen["appeared"]["zombie_villager"] < 10 and not seen["entities"]["villager"])
def infection(plot):
    # in normal difficulty every second villager comes back as a zombie
    plot.fill(0, 0, 0, 20, 3, 4, "stone")
    plot.player(10.5, 4.0, 2.5, mode="creative")  # not needed here, but each player adds 70 to the limit of the world, so the other machines do not reach it
    for x in range(1, 20, 2):
        plot.fill(x, 1, 1, x, 2, 3, "air")
        plot.summon("zombie", x + 0.5, 1.0, 1.5, SAFE + ",IsBaby:0b,CanPickUpLoot:0b", tick=5)
        plot.summon("villager", x + 0.5, 1.0, 3.5, SAFE + ",NoAI:1b", tick=5)


@machine("C23", "monster farm far below its player", (10, 7, 16), copies=FEW, group="far mobs", random=True, level=BOTTOM, works=lambda seen: seen["blocks"]["gold_block"] == 1)
def farm_below(plot):
    # height does not count for mobs that are far from all players, so this has to be the same in every tick
    x, y, z = plot.at(3, 0, 7)
    there = plot.beside("minecraft:overworld", (x - 1, y + 59, z - 1), (3, 4, 3))
    there.fill(0, 0, 0, 2, 0, 2, "stone")
    plot.player(3.5, 60.0, 7.5, mode="creative")
    dark_room(plot, (0, 0, 10, 16), opened=60)
    # water washes the monsters to the other side
    plot.fill(1, 1, 1, 1, 1, 14, "water", 600)
    look(plot, (6, 0, 4, 16), (0, 6, 0), 900)


@machine("C24", "mobs 40 blocks beside the player", (60, 7, 5), copies=FEW, group="far mobs", changes=True, works=lambda seen: seen["blocks"]["gold_block"] == 5)
def mobs_beside(plot):
    plot.fill(0, 0, 0, 59, 6, 4, "stone")
    plot.fill(1, 3, 2, 1, 4, 2, "air")
    plot.player(1.5, 3.0, 2.5, facing="east", mode="creative")
    marks = iter(range(5))

    def check(entity, x, y, x2, tick, more=""):
        """A block of gold on the roof if this mob is there in this tick."""
        mark = " ".join(map(str, plot.at(next(marks), 6, 0)))
        plot.run(f"execute if entity @e[type={entity},{plot.within(x, y, 2, x2, y + 1, 2)}{more}] run setblock {mark} gold_block", tick, unsure=True)

    # everybody has stood still for a while when it begins at tick 600: a trapdoor opens under a zombie
    plot.fill(42, 1, 2, 42, 5, 2, "air")
    plot.block(42, 3, 2, "oak_trapdoor[half=top]")
    plot.summon("zombie", 42.5, 4.0, 2.5, SAFE + ",IsBaby:0b", tick=5)
    plot.block(42, 3, 2, "oak_trapdoor[half=top,open=true]", 600)
    check("zombie", 42, 1, 42, 640)
    # water carries a husk to the end of its corridor
    plot.fill(44, 3, 2, 50, 5, 2, "air")
    plot.summon("husk", 45.5, 3.0, 2.5, SAFE + ",IsBaby:0b", tick=5)
    plot.block(44, 3, 2, "water", 600)
    check("husk", 49, 3, 50, 900)
    # a cow is hurt: 10 turns later its wound is over, so it has woken up at once
    plot.fill(52, 3, 2, 52, 5, 2, "air")
    plot.summon("cow", 52.5, 3.0, 2.5, SAFE, tick=5)
    plot.run(f"damage @e[type=cow,{plot.within(52, 3, 2, 52, 4, 2)},limit=1] 1 generic", 600)
    check("cow", 52, 3, 52, 615, ",nbt={HurtTime:0s}")
    # a calf grows up after exactly 900 ticks
    plot.fill(54, 3, 2, 54, 5, 2, "air")
    plot.summon("cow", 54.5, 3.0, 2.5, SAFE + ",Age:-900", tick=5)
    check("cow", 54, 3, 54, 904, ",nbt={Age:-1}")
    check("cow", 54, 3, 54, 905, ",nbt={Age:0}")
