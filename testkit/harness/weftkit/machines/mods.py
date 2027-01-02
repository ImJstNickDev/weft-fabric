"""Blocks of mods that move items, place blocks or kill mobs (group E).

Two of them reach beyond their own place: linked chests of one colour share their items in the whole world, and spikes and the
brilliant lantern switch the game rule for loot off while they kill something.
"""
from . import EVERYWHERE, machine
from .items import COLOURS, arrived, items, place, put

FEW = EVERYWHERE[::5]
SORTER = "automaticsorter"
WHITELIST, IN_INVENTORY, REST = range(3)  # what a filter lets through


def everywhere(seen, name):
    """How many of an item there are, in containers and on the ground."""
    return seen["items"][name] + seen["ground"][name]


@machine("E1", "sorter with pipes, filters and a network that changes", (12, 3, 7),
         works=lambda seen: seen["blocks"]["gold_block"] == 3 and everywhere(seen, "copper_ingot") == 5 * 64 + 1 and seen["appeared"]["item"] > 5)
def pipes(plot):
    plot.fill(0, 0, 0, 11, 0, 6, "stone")
    # more than a thousand items move in the first half. The order of the stacks says who gets something first
    source = [(slot, name, 64) for slot, name in enumerate(("iron_ingot", "gold_ingot", "copper_ingot") * 4 + ("copper_ingot",))]
    numbered = ",".join(plot.item(slot=slot, count=64) for slot in range(len(source), 27))
    plot.block(0, 1, 3, "chest[facing=north]" + items(*source)[:-2] + f",{numbered}]}}")
    plot.block(1, 1, 3, f'{SORTER}:sorter_controller[facing=west]{{Items:[{{Slot:0b,id:"{SORTER}:sorter_amplifier",count:64}}]}}')
    plot.fill(2, 1, 3, 10, 1, 3, f"{SORTER}:pipe")
    _outlet(plot, 3, "south", WHITELIST, items((0, "iron_ingot", 1), (1, "dirt", 1)))
    _outlet(plot, 5, "south", IN_INVENTORY, items(), items((4, "gold_ingot", 9)))
    _outlet(plot, 8, "north", REST, items())
    _outlet(plot, 10, "south", WHITELIST, items((3, "copper_ingot", 1)))
    plot.fill(9, 1, 6, 11, 2, 6, "glass")
    plot.fill(9, 1, 4, 9, 2, 5, "glass")
    plot.fill(11, 1, 3, 11, 2, 5, "glass")
    # the gold has to wait for a pipe, then a filter gets another item, and a barrel is broken with its contents
    plot.block(4, 1, 3, "air", 200)
    plot.block(4, 1, 3, f"{SORTER}:pipe", 320)
    arrived(plot, 5, 1, 5, 0, "gold_ingot[count=64]", 390, (0, 2, 0))
    put(plot, 3, 1, 4, 0, "gold_ingot", 440)
    arrived(plot, 10, 1, 5, 0, "copper_ingot[count=64]", 655, (1, 2, 0))
    plot.smash(10, 1, 5, 660)
    plot.block(10, 1, 5, "barrel", 780)
    arrived(plot, 8, 1, 1, 6, "cobblestone", 1190, (2, 2, 0))
    for slot, name in enumerate(("iron_ingot", "gold_ingot", "copper_ingot", "dirt")):
        put(plot, 0, 1, 3, slot, f"{name} 64", plot.restart + 100)


def _outlet(plot, x, side, kind, contents, chest=""):
    """A filter beside the pipe and a barrel behind it."""
    step = 1 if side == "south" else -1
    plot.block(x, 1, 3 + 2 * step, "barrel" + chest)
    plot.block(x, 1, 3 + step, f"{SORTER}:filter[facing={side}]{{FilterType:{kind},{contents[1:]}")


@machine("E2", "linked chests that share their items with the next copy", (4, 4, 3), works=lambda seen: seen["blocks"]["gold_block"] == 1)
def linked(plot):
    number = plot.number // 2
    chest = f'linkedchests:linked_chest[facing=south]{{"linkedchests:dye_channel":{{colors:["{COLOURS[number % 16]}","{COLOURS[number // 16 % 16]}","red"]}}}}'
    numbered = ",".join(plot.item(slot=slot) for slot in range(27))
    plot.block(0, 3, 1, f"barrel{{Items:[{numbered}]}}")
    plot.block(0, 1, 1, chest)
    plot.block(3, 2, 1, chest)
    plot.block(0, 2, 1, "hopper[facing=down]")
    plot.block(3, 1, 1, "hopper[facing=down]")
    plot.block(3, 0, 1, "barrel")
    arrived(plot, 3, 0, 1, 16, "cobblestone", 148, (3, 3, 0))
    # one of the two places is broken while items travel; what it shows belongs to all of them
    plot.block(3, 2, 1, "stone", 150)
    plot.block(3, 2, 1, chest, 300)
    for slot in range(27):
        put(plot, 0, 3, 1, slot, f"{COLOURS[slot % 16]}_wool 8", plot.restart + 100)


@machine("E3", "chute, ducts and a hopper with a filter", (6, 5, 3),
         works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["items"]["gold_ingot"] == 14 and not seen["ground"]["cobblestone"])
def ducts(plot):
    plot.fill(0, 0, 0, 5, 0, 2, "stone")
    mixed = ",".join(plot.item("iron_ingot" if slot % 2 else "gold_ingot", slot) for slot in range(27))
    plot.block(0, 3, 1, f"barrel{{Items:[{mixed}]}}")
    plot.block(0, 2, 1, 'hoppergadgetry:grated_hopper[facing=east]{"hoppergadgetry:filter":[{Slot:0b,id:"minecraft:iron_ingot",count:1}]}')
    plot.block(1, 2, 1, "hoppergadgetry:duct[facing=up]")
    plot.block(1, 3, 1, "hoppergadgetry:duct[facing=east]")
    plot.block(2, 3, 1, "hoppergadgetry:duct[facing=down]")
    plot.block(2, 2, 1, "barrel")
    arrived(plot, 2, 2, 1, 12, "iron_ingot", 130, (0, 4, 0))
    # items fall into the chute
    plot.fill(3, 1, 0, 5, 4, 2, "glass")
    plot.fill(4, 3, 1, 4, 4, 1, "air")
    plot.block(4, 1, 1, "barrel")
    plot.block(4, 2, 1, "hoppergadgetry:chute[facing=down]")
    for number in range(20):
        plot.summon("item", 4.5, 3.5, 1.5, f"Item:{plot.item()},PickupDelay:0", tick=20 + 9 * number)
    arrived(plot, 4, 1, 1, 19, "cobblestone", 195, (1, 4, 0))
    put(plot, 0, 3, 1, 1, "iron_ingot 40", plot.restart + 100)
    for number in range(20):
        plot.summon("item", 4.5, 3.5, 1.5, 'Item:{id:"minecraft:cobblestone",count:3},PickupDelay:0', tick=plot.restart + 100 + 9 * number)


@machine("E4", "item collectors", (9, 5, 9), works=lambda seen: seen["items"]["cobblestone"] == 40 and seen["blocks"]["gold_block"] == 1)
def collectors(plot):
    plot.fill(0, 0, 0, 8, 4, 8, "glass")
    plot.fill(1, 1, 1, 7, 3, 7, "air")
    for x, kind in ((3, "basic"), (5, "advanced")):
        plot.block(x, 1, 4, "barrel")
        plot.block(x, 2, 4, f"itemcollectors:{kind}_collector[facing=down]")
    for start in (20, plot.restart + 100):
        for number in range(40):
            item = plot.item() if start == 20 else '{id:"minecraft:cobblestone",count:1}'
            plot.summon("item", 1.5 + number % 7, 2.5, 1.5 + number % 3 * 2.5, f"Item:{item},PickupDelay:0", tick=start + number // 4 * 25)
    plot.run(f"execute unless entity @e[type=item,{plot.within(0, 0, 0, 8, 4, 8)}] run setblock {place(plot, 0, 4, 0)} gold_block", 260, unsure=True)


@machine("E5", "block placer and block breaker", (5, 3, 3), works=lambda seen: everywhere(seen, "cobblestone") + seen["blocks"]["cobblestone"] == 90 and seen["blocks"]["gold_block"] == 1)
def breaker(plot):
    plot.fill(0, 0, 0, 4, 0, 2, "stone")
    plot.block(1, 1, 1, "breakerplacer:placer[facing=east]" + items((0, "cobblestone", 50), (3, "cobblestone", 40)))
    plot.block(3, 1, 1, "breakerplacer:breaker[facing=west]" + '{Items:[{Slot:9b,id:"minecraft:iron_pickaxe",count:1}]}')
    plot.block(3, 0, 1, "hopper[facing=west]")
    plot.block(2, 0, 1, "barrel")
    for start in range(20, 2 * plot.restart, 40):
        plot.pulse(1, 2, 1, start)
        plot.pulse(3, 2, 1, start + 20)
    arrived(plot, 2, 0, 1, 0, "cobblestone[count={min:24}]", 1020, (0, 2, 0))


@machine("E6", "spikes and a lantern that kill without loot", (11, 6, 11), copies=FEW, random=True,
         works=lambda seen: seen["appeared"]["cow"] == 24 and not seen["entities"]["cow"] and seen["ground"]["beef"] > 0)
def spikes(plot):
    plot.fill(0, 0, 0, 10, 5, 10, "glass")
    plot.fill(0, 0, 0, 10, 0, 10, "stone")
    plot.fill(1, 1, 1, 9, 5, 9, "air")
    for number, kind in enumerate(("golden", "iron", "diamond", "netherite")):
        x, z = 2 + 4 * (number % 2), 2 + 4 * (number // 2)
        plot.fill(x - 1, 1, z - 1, x + 1, 3, z + 1, "glass")
        plot.fill(x, 2, z, x, 3, z, "air")
        plot.block(x, 1, z, f"spikyspikes:{kind}_spike[facing=up]")
        for start in (*range(20, 900, 150), *range(plot.restart + 100, plot.restart + 600, 150)):
            plot.summon("cow", x + 0.5, 2.5, z + 0.5, "PersistenceRequired:1b", tick=start + 7 * number)
    plot.block(9, 1, 9, "arcanelanterns:brilliant_lantern")


@machine("E6", "cows beside them that must drop their loot", (3, 26, 3), copies=FEW, random=True,
         works=lambda seen: seen["appeared"]["cow"] == 48 and not seen["entities"]["cow"] and seen["ground"]["beef"] >= 48)
def falling_cows(plot):
    plot.fill(0, 0, 0, 2, 3, 2, "glass")
    plot.fill(1, 1, 1, 1, 3, 1, "air")
    for start in (*range(5, 1100, 23), *range(plot.restart + 100, plot.restart + 600, 23)):  # at least one piece of beef for each
        plot.summon("cow", 1.5, 25.0, 1.5, "PersistenceRequired:1b", tick=start)


@machine("E7", "basket, cutting board and cooking pot", (10, 5, 3), works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["ground"]["stripped_oak_log"] >= 19)
def kitchen(plot):
    plot.fill(0, 0, 0, 9, 0, 2, "stone")
    # items fall into a basket, and a hopper takes them out again
    plot.fill(0, 1, 0, 2, 3, 2, "glass")
    plot.fill(1, 2, 1, 1, 3, 1, "air")
    plot.block(1, 1, 1, "farmersdelight:basket[facing=up]")
    plot.block(1, 0, 1, "hopper[facing=east]")
    plot.block(2, 0, 1, "barrel")
    for number in range(12):
        plot.summon("item", 1.5, 2.8, 1.5, f"Item:{plot.item()},PickupDelay:0", tick=20 + 11 * number)
        plot.summon("item", 1.5, 2.8, 1.5, 'Item:{id:"minecraft:cobblestone",count:3},PickupDelay:0', tick=plot.restart + 100 + 11 * number)
    arrived(plot, 2, 0, 1, 11, "cobblestone", 165, (0, 4, 0))
    # rice comes from above, bowls from the side, and a hopper that passes the heat on takes the meals
    plot.block(4, 1, 1, "farmersdelight:stove[facing=south,lit=true]")
    plot.block(4, 2, 1, "hopper[facing=west]")
    plot.block(3, 2, 1, "barrel")
    plot.block(4, 3, 1, "farmersdelight:cooking_pot[facing=south]")
    plot.block(4, 4, 1, 'hopper[facing=down]{Items:[{Slot:0b,id:"farmersdelight:rice",count:40}]}')
    plot.block(5, 3, 1, "hopper[facing=west]" + items((0, "bowl", 40)))
    arrived(plot, 3, 2, 1, 0, "farmersdelight:cooked_rice[count={min:11}]", 1150, (1, 4, 0))
    # a dispenser with an axe works on what lies on the board
    plot.block(6, 1, 1, "dispenser[facing=east]" + items((0, "iron_axe", 1)))
    plot.block(7, 1, 1, "farmersdelight:cutting_board[facing=east]")
    plot.block(7, 2, 1, "hopper[facing=down]" + items((0, "oak_log", 64)))
    for x, z in ((7, 0), (8, 1), (7, 2)):
        plot.block(x, 1, z, "glass")
    for start in range(20, 2 * plot.restart, 60):
        plot.pulse(6, 2, 1, start)


@machine("E8", "super hopper of a data pack", (3, 3, 1), copies=FEW, works=lambda seen: seen["blocks"]["gold_block"] == 1)
def super_hopper(plot):
    """Before every tick a function takes away the waiting time of the hoppers that have such a marker, so they move an item in each."""
    plot.block(1, 0, 0, "barrel")
    plot.block(1, 1, 0, 'hopper[facing=down]{CustomName:{text:"",extra:[{text:"Super Hopper",italic:0b,color:"yellow"}]}}')
    plot.summon("marker", 1.5, 1.0, 0.5, 'Tags:["super_hopper"]', tick=5)
    numbered = ",".join(plot.item(slot=slot, count=64) for slot in range(10))
    plot.block(1, 2, 0, f"barrel{{Items:[{numbered}]}}", 10)
    arrived(plot, 1, 0, 0, 9, "cobblestone[count=64]", 655, (0, 0, 0))
    for slot in range(10):
        put(plot, 1, 2, 0, slot, f"{COLOURS[slot]}_wool 64", plot.restart + 100)


@machine("E12", "piglins at a bartering station", (5, 4, 3), copies=FEW, random=True, works=lambda seen: seen["blocks"]["gold_block"] == 3 and seen["entities"]["piglin"] == 2)
def bartering(plot):
    plot.fill(0, 0, 0, 4, 3, 2, "glass")
    plot.fill(1, 1, 1, 3, 3, 1, "air")
    # each piglin gets a piece of gold every 300 ticks, and what it gives for that lands in the station
    plot.block(1, 0, 1, "barrel")
    plot.block(2, 0, 1, "hopper[facing=west]")
    plot.block(2, 1, 1, "barteringstation:bartering_station" + items((0, "gold_ingot", 64), (1, "gold_ingot", 64)), 10)
    for x in (1.5, 3.5):
        plot.summon("piglin", x, 1.0, 1.5, "PersistenceRequired:1b,IsImmuneToZombification:1b", tick=5)
    for slot in range(2):
        arrived(plot, 2, 1, 1, slot, "gold_ingot[count=60]", 1190, (4 * slot, 3, 0))
    arrived(plot, 1, 0, 1, 0, "*", 1190, (2, 3, 0))


@machine("E13", "nether chest between hoppers", (3, 5, 3), copies=FEW, works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["items"]["cobblestone"] == 16 + 80)
def nether_chest(plot):
    """It is no container of the game, so hoppers reach it through the storages of Fabric. 512 items fit into one slot."""
    plot.block(1, 0, 1, "barrel")
    plot.block(1, 1, 1, "hopper[facing=down]")
    plot.block(0, 1, 1, "redstone_block")
    plot.block(1, 2, 1, "netherchested:nether_chest[facing=north]")
    plot.block(2, 1, 1, "stone")
    plot.block(2, 2, 1, "comparator[facing=west]")
    for z, side in ((0, "south"), (2, "north")):
        plot.block(1, 2, z, f"hopper[facing={side}]" + items((0, "cobblestone", 40)))
    plot.block(1, 3, 1, "hopper[facing=down]")
    plot.block(1, 4, 1, "barrel{Items:[" + ",".join(plot.item(slot=slot) for slot in range(16)) + "]}")
    # all of it lies in the chest before the first item leaves it
    plot.block(0, 1, 1, "stone", 330)
    arrived(plot, 1, 0, 1, 17, "*", 1130, (0, 4, 0))
    for slot in range(4):
        put(plot, 1, 4, 1, slot, f"{COLOURS[slot]}_wool 16", plot.restart + 100)


@machine("E14", "echo chest that takes items and experience from afar", (11, 4, 3), copies=FEW, random=True, works=lambda seen: seen["blocks"]["gold_block"] == 1)
def echo_chest(plot):
    plot.fill(0, 0, 0, 10, 3, 2, "glass")
    plot.fill(1, 1, 1, 9, 2, 1, "air")
    plot.block(1, 1, 1, "echochest:echo_chest[facing=north]" + items((0, "glass_bottle", 16)))
    plot.block(1, 0, 1, "hopper[facing=east]")
    plot.block(2, 0, 1, "barrel")
    for start in (20, plot.restart + 100):
        # it hears an item when that falls down, and from time to time as long as it lies there
        for number in range(20):
            item = plot.item() if start == 20 else f'{{id:"minecraft:{COLOURS[number % 16]}_wool",count:2}}'
            plot.summon("item", 2.5 + number % 7, 1.0 + number % 2, 1.5, f"Item:{item},PickupDelay:0", tick=start + number)
        # players stand far away in some groups, and the game takes away what is far from all of them
        for x in (4.5, 5.5, 6.5, 7.5):
            plot.summon("blaze", x, 1.0, 1.5, "PersistenceRequired:1b,NoAI:1b", tick=start)
        plot.run(f"kill @e[type=blaze,{plot.within(0, 0, 0, 10, 3, 2)}]", start + 200)
    # 40 points are enough for five bottles
    arrived(plot, 2, 0, 1, 20, "experience_bottle[count=5]", 340, (0, 3, 0))


# The mod keeps a worn backpack in two places: it works with the first one, and only saving the player writes the second one.
# Players who have never left share the second place, so on a server of today it shows the backpack of the one who was saved last.
@machine("E9", "worn backpacks, and what the file of the player says about them", (9, 6, 5), copies=FEW, works=lambda seen: seen["items"]["standard"] == 1)
def worn(plot):
    plot.fill(0, 0, 0, 8, 5, 4, "glass")
    plot.fill(1, 1, 1, 7, 4, 3, "air")
    plot.fill(4, 1, 1, 4, 4, 3, "glass")
    plot.block(2, 5, 2, "barrel")
    first, second = (plot.player(x, 1.0, 2.5) for x in (2.5, 6.5))
    for x, item in ((2.5, "cobblestone"), (6.5, "dirt")):
        inside = f'{{slot:0,item:{{id:"minecraft:{item}",count:64}}}}'
        plot.summon("item", x, 1.2, 2.5, f'Item:{{id:"travelersbackpack:standard",count:1,components:{{"travelersbackpack:backpack_container":[{inside}]}}}}', tick=20)
    plot.run(f"weft-testkit wear-backpack {second}", 30)
    plot.run(f"weft-testkit wear-backpack {first}", 32)
    saved = '"fabric:attachments"."travelersbackpack:travelers_backpack"'
    # all players share this copy, so it is that of whoever was saved last. The selector saves him, as those of data packs do
    plot.run(f'execute if entity @a[name={second},nbt=!{{Tags:["nobody"]}}]', 34)
    plot.run(f"data modify block {place(plot, 2, 5, 2)} Items append from entity {first} {saved}", 34)


# One item moves in every round. The lower filter takes it, and then the mod still looks into the chest behind the upper one.
@machine("E10", "sorter that looks into a chest which nobody has opened yet", (4, 4, 4), works=lambda seen: seen["items"]["iron_ingot"] >= 64 and seen["items"]["golden_apple"] > 0)
def unopened(plot):
    plot.fill(0, 0, 0, 3, 0, 3, "stone")
    plot.block(0, 1, 0, "chest[facing=north]" + items((0, "iron_ingot", 63)))
    plot.block(1, 1, 0, f"{SORTER}:sorter_controller[facing=west]")
    plot.fill(2, 1, 0, 2, 2, 0, f"{SORTER}:pipe")
    plot.block(2, 1, 2, "barrel")
    plot.block(2, 1, 1, f"{SORTER}:filter[facing=south]{{FilterType:{WHITELIST},{items((0, 'iron_ingot', 1))[1:]}")
    plot.block(2, 2, 2, 'barrel{LootTable:"minecraft:chests/igloo_chest",LootTableSeed:1L}')
    plot.block(2, 2, 1, f"{SORTER}:filter[facing=south]{{FilterType:{IN_INVENTORY},{items()[1:]}")


# as long as the filter below the first pipe takes an item in every round, the mod does not walk on and nothing behind it is loaded
@machine("E11", "sorter whose pipes lead into land that is not there", (80, 4, 5), copies=EVERYWHERE[:4], group="flows", loaded=False,
         works=lambda seen: seen["items"]["iron_ingot"] == 41 and seen["items"]["gold_ingot"] == 21)
def far_pipes(plot):
    for x in range(8, 80, 16):
        plot.load(x, 2, 1)
    plot.fill(0, 1, 2, 3, 1, 2, "stone", 8)
    plot.block(0, 2, 2, "chest[facing=north]", 8)
    plot.block(1, 2, 2, f"{SORTER}:sorter_controller[facing=west]", 8)
    plot.fill(2, 2, 2, 72, 2, 2, f"{SORTER}:pipe", 8)
    plot.block(2, 0, 2, "barrel", 8)
    plot.block(2, 1, 2, f"{SORTER}:filter[facing=down]{{FilterType:{WHITELIST},{items((0, 'iron_ingot', 1))[1:]}", 8)
    plot.block(73, 2, 2, f"{SORTER}:filter[facing=east]{{FilterType:{WHITELIST},{items((0, 'gold_ingot', 1))[1:]}", 8)
    plot.block(74, 2, 2, "barrel", 8)
    for x in range(24, 80, 16):
        plot.unload(x, 2, 20)
    for slot, item, count in ((0, "iron_ingot", 40), (1, "gold_ingot", 20)):
        plot.run(f"item replace block {place(plot, 0, 2, 2)} container.{slot} with {item} {count}", 60)
