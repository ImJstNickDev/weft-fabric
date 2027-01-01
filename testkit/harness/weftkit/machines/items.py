"""Hoppers, droppers, minecarts and items on the ground (group B).

A run has two halves, and the second one goes on with a saved world. So these machines have work for both of them. If a part of
it is done in time, a block of gold appears: a machine at half speed gets none.
"""
from . import EVERYWHERE, machine

FEW = EVERYWHERE[::5]  # every position once, each in another direction
STRAIGHT = ("border along z", 0), ("border along x", 1), ("border along z", 2), ("border along x", 3)  # then a length of 4 chunks begins at a border
COLOURS = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()
WATER = 'minecraft:potion[minecraft:potion_contents="minecraft:water"]'


def items(*stacks):
    """The contents of a container from (slot, item, number)."""
    return "{Items:[" + ",".join(f'{{Slot:{slot}b,id:"minecraft:{item}",count:{count}}}' for slot, item, count in stacks) + "]}"


def place(plot, x, y, z):
    return " ".join(map(str, plot.at(x, y, z)))


def put(plot, x, y, z, slot, stack, tick):
    """Puts a stack into a container, whatever was in this slot before."""
    plot.run(f"item replace block {place(plot, x, y, z)} container.{slot} with {stack}", tick)


def arrived(plot, x, y, z, slot, stack, tick, marker):
    """A block of gold appears if the container has this stack when the tick begins. At least 5: "stone[count={min:5}]"."""
    plot.run(f"execute if items block {place(plot, x, y, z)} container.{slot} {stack} run setblock {place(plot, *marker)} gold_block", tick, unsure=True)


@machine("B1", "item sorter", (7, 6, 4), works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["events"]["tick"] > 40)
def sorter(plot):
    plot.fill(0, 0, 0, 6, 0, 3, "stone")
    # input chest, transport hopper, filter, lower hopper, output chest. The lower hopper and the chest are full at first
    full = [(slot, "cobblestone", 64) for slot in range(27) if slot != 13]
    plot.block(0, 1, 1, "chest[facing=west]" + items(*full, (13, "dirt", 1)))
    plot.block(0, 2, 1, "hopper[facing=down]" + items(*((slot, "iron_ingot", 64) for slot in range(5))))
    plot.block(0, 3, 1, "hopper[facing=east]" + items((0, "iron_ingot", 41), *((slot, "stick", 1) for slot in range(1, 5))))
    plot.fill(1, 1, 1, 5, 2, 1, "stone")
    plot.block(1, 3, 1, "comparator[facing=west]")
    plot.fill(2, 3, 1, 4, 3, 1, "redstone_wire")
    plot.block(5, 3, 1, "repeater[facing=west]")
    plot.block(6, 3, 1, "stone")
    # the way back: a torch locks the lower hopper as long as the filter has no iron to give
    plot.fill(0, 1, 2, 6, 1, 3, "stone")
    plot.block(6, 2, 2, "redstone_wire")
    plot.fill(0, 2, 3, 6, 2, 3, "redstone_wire")
    plot.block(0, 2, 2, "redstone_wire")
    plot.block(6, 3, 2, "redstone_wall_torch[facing=south]")
    plot.block(0, 3, 0, "chest[facing=west]", 10)
    plot.block(0, 4, 0, "hopper[facing=down]", 10)
    plot.block(0, 4, 1, "hopper[facing=north]", 10)
    mixed = [(slot, "iron_ingot" if slot % 2 else "cobblestone", 2 if slot % 2 else 3) for slot in range(18)]
    plot.block(0, 5, 1, "chest[facing=west]" + items(*mixed), 10)
    arrived(plot, 0, 3, 0, 0, "cobblestone[count=27]", 400, (6, 5, 0))
    # one slot of the output becomes free, and the iron that waits in the filter goes down. Later more comes in
    for start in range(700, 2 * plot.restart, 1000):
        put(plot, 0, 1, 1, 13, "air", start)
    arrived(plot, 0, 1, 1, 13, "iron_ingot[count={min:18}]", 840, (6, 5, 3))
    for start in range(1000, 2 * plot.restart, 200):
        put(plot, 0, 5, 1, 0, "cobblestone 9", start)
        put(plot, 0, 5, 1, 1, "iron_ingot 16", start)


@machine("B2", "hopper clock", (6, 2, 3), works=lambda seen: seen["events"]["blockEvent"] > 12 and seen["items"]["cobblestone"] == 20)
def hopper_clock(plot):
    plot.fill(0, 0, 0, 5, 0, 2, "stone")
    # each comparator holds the block of redstone in front of the other hopper for as long as its own one has items
    plot.block(1, 1, 2, "sticky_piston[facing=east]")
    plot.block(4, 1, 2, "sticky_piston[facing=west]")
    plot.block(2, 1, 2, "redstone_block")
    for x in (0, 5):
        plot.block(x, 1, 1, "stone")
        plot.block(x, 1, 2, "redstone_wire[north=side,south=side,east=side,west=side]")
    plot.block(1, 1, 1, "comparator[facing=east]")
    plot.block(4, 1, 1, "comparator[facing=west]")
    plot.block(3, 1, 1, "hopper[facing=west]")
    plot.block(2, 1, 1, 'hopper[facing=east]{Items:[{Slot:0b,id:"minecraft:cobblestone",count:20}]}')


@machine("B2", "chain of hoppers, built from its beginning", (9, 3, 3), works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["items"]["cobblestone"] == 7 * 64)
def chain_forward(plot):
    _chain(plot, range(8))


@machine("B2", "chain of hoppers, built from its end", (9, 3, 3), works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["items"]["cobblestone"] == 7 * 64)
def chain_backward(plot):
    _chain(plot, reversed(range(8)))


def _chain(plot, order):
    for x in order:
        plot.block(x, 1, 1, "hopper[facing=east]")
    plot.block(8, 1, 1, "barrel")
    plot.block(0, 2, 1, "barrel" + items((0, "cobblestone", 40), (5, "cobblestone", 24), *((slot, "cobblestone", 64) for slot in range(9, 15))))
    arrived(plot, 8, 1, 1, 0, "cobblestone[count=64]", 565, (8, 0, 2))


@machine("B3", "comparator on a chest above a full hopper", (6, 4, 3), works=lambda seen: seen["events"]["blockEvent"] >= 12 and seen["events"]["items"] > 1500)
def full_hopper(plot):
    _read_by_comparator(plot, "chest[facing=west]" + items((0, "cobblestone", 64), (13, "cobblestone", 60)), "cobblestone", {0: "cobblestone 64"})


@machine("B4", "comparator on a furnace above a full hopper", (6, 4, 3), works=lambda seen: seen["events"]["blockEvent"] >= 12 and seen["blocks"]["gold_block"] == 1)
def full_hopper_furnace(plot):
    # the furnace only computes the time that it needs when somebody puts something in
    fresh = {0: "raw_iron 4", 1: "coal 1", 2: "iron_ingot 9"}
    _read_by_comparator(plot, "furnace[facing=west]" + items((1, "coal", 2), (2, "iron_ingot", 9)), "iron_ingot", fresh)
    put(plot, 1, 2, 1, 0, fresh[0], 5)
    arrived(plot, 1, 2, 1, 0, "raw_iron[count=3]", 210, (0, 3, 0))


@machine("B4", "comparator on a brewing stand above a full hopper", (6, 4, 3), works=lambda seen: seen["events"]["tick"] >= 12 and seen["items"]["potion"] == 3)
def full_hopper_brewing(plot):
    water = ",".join(f'{{Slot:{slot}b,id:"minecraft:potion",count:1,components:{{"minecraft:potion_contents":"minecraft:water"}}}}' for slot in range(3))
    stand = 'brewing_stand{Items:[' + water + ',{Slot:3b,id:"minecraft:nether_wart",count:2},{Slot:4b,id:"minecraft:blaze_powder",count:1}]}'
    _read_by_comparator(plot, stand, "cobblestone", {0: WATER, 1: WATER, 2: WATER, 3: "nether_wart 2"})
    for start in range(100, 2 * plot.restart, 200):
        put(plot, 1, 2, 1, 2, "air", start)  # a potion never fits into the hopper


@machine("B4", "comparator on a double chest above a full hopper", (6, 4, 3), works=lambda seen: seen["events"]["blockEvent"] >= 12)
def full_hopper_double(plot):
    plot.block(1, 2, 2, "chest[facing=west,type=left]" + items((4, "cobblestone", 64), (9, "cobblestone", 55)))
    _read_by_comparator(plot, "chest[facing=west,type=right]" + items((0, "cobblestone", 64), (5, "cobblestone", 64)), "cobblestone", {0: "cobblestone 64"})


def _read_by_comparator(plot, container, item, fresh):
    """The hopper has no space for what is above it, but it is not full to the last item, so it tries in every tick.

    With each try the signal of the comparator is one lower for a moment. From time to time the hopper really gets one
    item, which moves the piston, and the container gets it back.
    """
    plot.fill(0, 0, 0, 5, 0, 2, "stone")
    plot.block(1, 1, 1, "hopper[facing=down]" + items(*((slot, item, 64) for slot in range(4)), (4, "stick", 1)))
    plot.block(1, 2, 1, container)
    plot.fill(2, 1, 1, 4, 1, 1, "stone")
    plot.block(2, 2, 1, "comparator[facing=west]")
    plot.fill(3, 2, 1, 4, 2, 1, "redstone_wire")
    plot.block(5, 2, 1, "piston[facing=up]")
    for start in range(100, 2 * plot.restart, 200):
        # a hopper below takes one item away, then there is space for one
        plot.block(1, 0, 1, "hopper[facing=down]", start)
        plot.block(1, 0, 1, "stone", start + 5)
        for slot, stack in fresh.items():
            put(plot, 1, 2, 1, slot, stack, start + 100)


@machine("B5", "minecart with hopper between a full and an empty chest", (11, 5, 3), works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["entities"]["hopper_minecart"] == 1)
def hopper_minecart(plot):
    plot.fill(0, 1, 1, 10, 1, 1, "stone")
    for x in (3, 7):
        plot.block(x, 0, 1, "barrel")
        plot.block(x, 1, 1, "hopper[facing=down]")
    # it goes to and fro between two blocks, under the barrel and over the hoppers. Redstone beside a hopper would lock it
    plot.fill(1, 2, 1, 9, 2, 1, "rail[shape=east_west]")
    for x in (1, 5, 9):
        plot.block(x, 1, 1, "redstone_block")
        plot.block(x, 2, 1, "powered_rail[shape=east_west,powered=true]")
    plot.block(0, 2, 1, "stone")
    plot.block(10, 2, 1, "stone")
    plot.block(5, 3, 1, "barrel" + items(*((slot, "cobblestone", 64) for slot in range(8))))
    plot.summon("hopper_minecart", 2.5, 2.0, 1.5, motion=(0.3, 0, 0), tick=10)
    for x in (3, 7):
        arrived(plot, x, 0, 1, 0, "cobblestone[count={min:34}]", 1000, (x, 4, 0))


@machine("B6", "items on four hoppers at height 0", (6, 5, 6), at=("minecraft:overworld", (48000 - 3, -2, -3)),
         works=lambda seen: seen["items"]["cobblestone"] + seen["ground"]["cobblestone"] == 48 and seen["blocks"]["gold_block"] == 4)
@machine("B6", "items on four hoppers", (6, 5, 6), works=lambda seen: seen["items"]["cobblestone"] + seen["ground"]["cobblestone"] == 48 and seen["blocks"]["gold_block"] == 4)
def items_on_hoppers(plot):
    plot.fill(0, 0, 0, 5, 0, 5, "stone")
    plot.fill(1, 1, 1, 4, 3, 4, "glass")
    plot.fill(2, 2, 2, 3, 3, 3, "air")
    for x in (2, 3):
        for z in (2, 3):
            # no two items have the same number, so the slots of the barrel show in which order they came
            plot.block(x, 0, z, "barrel")
            plot.block(x, 1, z, "hopper[facing=down]")
            arrived(plot, x, 0, z, 7, "cobblestone", 290, (5 * (x - 2), 4, 5 * (z - 2)))
    # they lie on the borders between the hoppers, in an order that depends on the sections of the chunk
    for number in range(48):
        x, z = 2.3 + number % 5 * 0.35, 2.3 + number % 7 * 0.23
        plot.summon("item", x, 2.3 + number % 3 * 0.4, z, f"Item:{plot.item()},PickupDelay:0", tick=10 + number // 24 * 200)
        if number < 16:
            plot.summon("item", x, 2.3 + number % 3 * 0.4, z, f'Item:{{id:"minecraft:{COLOURS[number]}_wool",count:1}},PickupDelay:0', tick=plot.restart + 100)


@machine("B7", "two minecarts with chests under one hopper", (5, 4, 3), random=True, works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["items"]["cobblestone"] == 6 * 64)
def two_minecarts(plot):
    plot.fill(0, 0, 0, 4, 0, 2, "stone")
    plot.block(2, 1, 1, "rail[shape=east_west]")
    plot.block(1, 1, 1, "stone")
    plot.block(3, 1, 1, "stone")
    plot.block(2, 2, 1, "hopper[facing=down]", 10)
    plot.block(2, 3, 1, "barrel" + items(*((slot, "cobblestone", 64) for slot in range(6))), 10)
    for number, name in enumerate(("one", "other")):
        plot.summon("chest_minecart", 2.5, 1.0, 1.5, f'Tags:["{name}"]', tick=5)
        # 136 items by then, and each of them had the same chance
        cart = f"@e[type=chest_minecart,tag={name},{plot.within(0, 0, 0, 4, 3, 2)}]"
        plot.run(f"execute if items entity {cart} container.0 cobblestone[count={{min:40}}] run setblock {place(plot, 4 * number, 3, 0)} gold_block", 1100, unsure=True)


@machine("B8", "double chest with hoppers at both halves", (4, 4, 6), works=lambda seen: seen["blocks"]["gold_block"] == 2 and seen["items"]["stone"] == 40)
def double_chest(plot):
    plot.fill(0, 0, 0, 3, 0, 5, "stone")
    # the first half is full, so everything has to go into the second one, which lies in another chunk
    plot.block(1, 2, 2, "chest[facing=west,type=right]" + items(*((slot, "cobblestone", 64) for slot in range(27))))
    plot.block(1, 2, 3, "chest[facing=west,type=left]")
    plot.block(1, 3, 2, "hopper[facing=down]" + items((0, "stone", 40)))
    plot.block(2, 2, 3, "comparator[facing=west]", 5)
    plot.block(2, 1, 3, "stone")
    arrived(plot, 1, 2, 3, 0, "stone[count=40]", 340, (3, 3, 0))
    # this one begins with the first half, although it stands below the second one
    plot.block(1, 1, 3, "hopper[facing=down]", 600)
    arrived(plot, 1, 1, 3, 0, "cobblestone[count=64]", 1110, (3, 3, 5))


@machine("B9", "droppers, dispenser and crafter", (10, 4, 5),
         works=lambda seen: seen["items"]["iron_block"] + seen["ground"]["iron_block"] >= 6 and seen["appeared"]["arrow"] >= 6 and seen["events"]["tick"] > 500)
def droppers(plot):
    plot.fill(0, 0, 0, 9, 0, 4, "stone")
    for x in range(4):
        plot.block(x, 1, 1, "dropper[facing=east]" + (items(*((slot, "iron_ingot", 64) for slot in range(7))) if x == 0 else ""))
        plot.block(x, 2, 1, "stone")
    plot.block(4, 1, 1, "crafter[orientation=east_up]")
    plot.block(5, 1, 1, "barrel")
    plot.block(1, 1, 3, "dispenser[facing=east]" + items((0, "arrow", 20)))
    plot.block(6, 1, 3, "target")
    for start in range(20, 2 * plot.restart, 8):
        plot.fill(0, 1, 0, 3, 1, 0, "redstone_block", start)
        plot.fill(0, 1, 0, 3, 1, 0, "air", start + 4)
    for start in range(120, 2 * plot.restart, 180):
        plot.pulse(4, 2, 1, start)
        plot.pulse(1, 1, 4, start)


@machine("B10", "items in running water", (12, 4, 3), works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["blocks"]["water"] > 5)
def water_stream(plot):
    plot.fill(0, 0, 0, 11, 2, 2, "glass")
    plot.fill(1, 1, 1, 9, 2, 1, "air")
    plot.block(9, 0, 1, "hopper[facing=east]")
    plot.block(10, 0, 1, "barrel")
    plot.block(1, 1, 1, "water", 5)
    for start in range(60, 2 * plot.restart, 540):
        for number in range(40):
            plot.summon("item", 1.5 + number % 4 * 0.2, 2.2, 1.5, 'Item:{id:"minecraft:cobblestone",count:1},PickupDelay:0', tick=start + number * 3)
    arrived(plot, 10, 0, 1, 0, "cobblestone[count=40]", 420, (11, 3, 0))


@machine("B10", "items on the ground", (13, 4, 11), copies=FEW,
         works=lambda seen: seen["blocks"]["gold_block"] == 2 and not seen["blocks"]["lapis_block"] and not seen["ground"]["clock"] and seen["ground"]["compass"] == 2)
def resting_items(plot):
    plot.fill(0, 0, 0, 12, 0, 10, "stone")

    def lie(item, x, z, y=1.0, count=1, age=0):
        plot.summon("item", x, y, z, f'Item:{{id:"minecraft:{item}",count:{count}}},Age:{age}s', tick=10)

    # only the first pair is close enough, at the same height and not too much for one stack
    plot.block(10, 1, 1, "stone_slab")
    for first, second in ((("apple", 1.5, 1.5), ("apple", 2.2, 1.5)), (("carrot", 5.5, 1.5), ("carrot", 6.3, 1.5)), (("potato", 9.8, 1.5), ("potato", 10.2, 1.5, 1.5)),
                          (("stick", 1.5, 4.5, 1.0, 40), ("stick", 2.0, 4.5, 1.0, 25))):
        lie(*first)
        lie(*second)
    # after 6000 ticks an item is gone, but one that meets a new one gets the time of that one
    lie("bread", 5.5, 4.5, age=5900)
    lie("bread", 5.8, 4.5)
    for number, left in enumerate((100, 1000, plot.restart + 100, plot.restart + 900)):
        lie("clock" if left < plot.restart else "compass", 1.5 + 3 * number, 7.5, age=6000 - left)
    # a heap of three kinds: which ones come together depends on their order
    for number in range(60):
        lie(("flint", "bone", "string")[number % 3], 8.0 + number % 7 * 0.45, 4.0 + number % 5 * 0.4)
    for number, (item, count, block) in enumerate((("apple", 2, "gold_block"), ("bread", 2, "gold_block"), ("carrot", 2, "lapis_block"), ("potato", 2, "lapis_block"), ("stick", 64, "lapis_block"))):
        heap = f'@e[type=item,{plot.within(0, 0, 0, 12, 3, 10)},nbt={{Item:{{id:"minecraft:{item}",count:{count}}}}}]'
        plot.run(f"execute if entity {heap} run setblock {place(plot, 2 * number, 3, 10)} {block}", 900, unsure=True)


@machine("B11", "experience orbs", (5, 4, 5), works=lambda seen: seen["appeared"]["experience_orb"] > 120 and 0 < seen["entities"]["experience_orb"] < 60)
def orbs(plot):
    plot.fill(0, 0, 0, 4, 3, 4, "glass")
    plot.fill(1, 1, 1, 3, 3, 3, "air")
    # a furnace that gives 14000 points at once when it is broken, and later 9000
    for start, smelted in ((5, 20000), (plot.restart + 105, 12858)):
        plot.block(3, 1, 3, f'furnace{{RecipesUsed:{{"minecraft:iron_ingot_from_smelting_raw_iron":{smelted}}}}}', start)
        plot.smash(3, 1, 3, start + 395)
    for number in range(120):
        plot.summon("experience_orb", 1.3 + number % 7 * 0.2, 1.5, 1.3 + number % 5 * 0.3, f"Value:{3 + number % 2 * 4},Count:1", tick=10 + number // 20)


@machine("B12", "items on locked hoppers while their chunk comes and goes", (6, 3, 6), copies=FEW, group="flows", ticks=1600, loaded=False,
         works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["ground"]["cobblestone"] == 12)
def saved_items(plot):
    land = f"{plot.at(0, 0, 0)[0]} {plot.at(0, 0, 0)[2]} {plot.at(5, 0, 5)[0]} {plot.at(5, 0, 5)[2]}"
    plot.run(f"forceload add {land}", 1)
    for x, unlocked in ((4, plot.restart + 150), (1, 550)):
        # no two items have the same number, so the slots of the barrel show in which order they came
        plot.fill(x - 1, 0, x - 1, x + 1, 2, x + 1, "glass", 8)
        plot.block(x, 2, x, "air", 8)
        plot.block(x, 0, x, "barrel", 8)
        plot.block(x, 1, x - 1, "redstone_block", 8)
        plot.block(x, 1, x, "hopper[facing=down]", 8)
        for number in range(12):
            plot.summon("item", x + 0.2 + number % 5 * 0.15, 2.0, x + 0.2 + number % 7 * 0.1, f"Item:{plot.item()},PickupDelay:0", tick=10)
        plot.block(x, 1, x - 1, "stone", unlocked)
    arrived(plot, 1, 0, 1, 11, "cobblestone", 700, (5, 2, 0))
    for start in (100, 300):
        plot.run(f"forceload remove {land}", start)
        plot.run(f"forceload add {land}", start + 100)


@machine("B13", "hopper and double chest at the edge of the loaded land", (64, 3, 5), copies=STRAIGHT, group="flows", ticks=1600, loaded=False,
         works=lambda seen: seen["blocks"]["gold_block"] == 2)
def edge(plot):
    """The hoppers stand in the third chunk, and what they look at is in the fourth one, which nobody keeps loaded.

    The third chunk has to begin its work in the middle of a tick, by a command block, and the fourth one must have left the memory
    before. Then the hoppers work while that chunk is still on its way.
    """
    plot.load(8, 2, 1)
    plot.load(40, 2, 1)
    x, _, z = plot.at(40, 0, 2)
    plot.block(8, 1, 2, f'command_block{{Command:"forceload add {x} {z}",TrackOutput:0b}}', 8)
    plot.block(47, 1, 1, "hopper[facing=east]", 8)
    plot.block(48, 1, 1, "barrel", 8)
    plot.block(47, 0, 3, "barrel", 8)
    plot.block(47, 1, 3, "hopper[facing=down]", 8)
    plot.block(47, 2, 3, "chest[facing=north,type=left]", 8)
    plot.block(48, 2, 3, "chest[facing=north,type=right]", 8)
    for turn, start in enumerate((100, 700, plot.restart + 100, plot.restart + 700)):
        # whoever looks first loads the chunk for both. So they take turns, and the one below the chest is locked in between
        if turn % 2:
            plot.block(46, 1, 3, "air", start)
            put(plot, 48, 2, 3, 0, "cobblestone 20", start)
        else:
            plot.block(46, 1, 3, "redstone_block", start)
            put(plot, 47, 1, 1, 0, "cobblestone 20", start + 200)
        plot.unload(8, 2, start)
        plot.run(f"forceload remove {x} {z}", start, unsure=True)  # the probe does not ask again for what the command block loads
        plot.load(8, 2, start + 100)
        plot.pulse(9, 1, 2, start + 300)
    # one item moves in the very tick in which the third chunk begins to work
    arrived(plot, 48, 1, 1, 0, "cobblestone[count=1]", 401, (46, 0, 0))
    arrived(plot, 47, 1, 3, 0, "cobblestone[count=1]", 1001, (45, 0, 0))


@machine("B14", "chest that is broken above a hopper", (3, 5, 3), copies=FEW,
         works=lambda seen: seen["items"]["cobblestone"] == 16 and seen["items"]["white_carpet"] == 2 and seen["blocks"]["gold_block"] == 1)
def broken_chest(plot):
    plot.fill(0, 0, 0, 2, 4, 2, "glass")
    plot.fill(1, 2, 1, 1, 4, 1, "air")
    plot.block(1, 0, 1, "barrel")
    plot.block(1, 1, 1, "hopper[facing=down]")
    wool = items(*((slot, f"{COLOURS[slot]}_wool", 1) for slot in range(8)))
    for start in (10, 210, plot.restart + 110):
        # the carpet falls off when the chest is gone. The slots of the barrel show what the hopper got first
        plot.block(1, 2, 1, "chest" + (wool if start > plot.restart else "{Items:[" + ",".join(plot.item(slot=slot) for slot in range(8)) + "]}"), start)
        plot.block(1, 3, 1, "white_carpet", start)
        plot.smash(1, 2, 1, start + 40)
    arrived(plot, 1, 0, 1, 17, "*", 345, (0, 4, 0))


@machine("B15", "copper golem that sorts a copper chest", (10, 4, 9), copies=FEW, random=True, works=lambda seen: seen["blocks"]["gold_block"] == 1 and seen["entities"]["copper_golem"] == 1)
def copper_golem(plot):
    plot.fill(0, 0, 0, 9, 3, 8, "glass")
    plot.fill(1, 1, 1, 8, 3, 7, "air")
    # it goes to the nearest chest that is empty or already has such an item. The first two are equally far away
    stacks = [plot.item(slot=slot, count=16) if name is None else f'{{Slot:{slot}b,id:"minecraft:{name}",count:16}}'
              for slot, name in enumerate((None, "iron_ingot", None, "iron_ingot", "gold_ingot", None))]
    plot.block(1, 1, 4, f"waxed_copper_chest[facing=east]{{Items:[{','.join(stacks)}]}}")
    for x, z in ((7, 2), (7, 6), (8, 4)):
        plot.block(x, 1, z, "chest[facing=west]")
    plot.summon("copper_golem", 3.5, 1.0, 4.5, "PersistenceRequired:1b", tick=5)
    # a stack needs about 250 ticks, and 100 more if it was in the wrong chest first
    plot.run(f"execute unless items block {place(plot, 1, 1, 4)} container.3 * run setblock {place(plot, 0, 3, 0)} gold_block", 1190, unsure=True)
    # into other places than before, because the golem may have left something
    for slot in range(6):
        put(plot, 1, 1, 4, 6 + slot, f"{('iron_ingot', 'gold_ingot', 'cobblestone')[slot % 3]} 16", plot.restart + 100)


@machine("B16", "hoppers at a furnace, a composter, a pot, a bookshelf and a jukebox", (5, 5, 2), copies=FEW, random=True, works=lambda seen: seen["blocks"]["gold_block"] == 4)
def special_containers(plot):
    books = "{Items:[" + ",".join(plot.item("book", slot) for slot in range(12)) + "]}"
    for x, (block, source) in enumerate((("furnace[facing=south]" + items((1, "coal", 4)), items((0, "raw_iron", 16))), ("composter", items((0, "wheat", 64))),
                                         ("decorated_pot", items((0, "cobblestone", 64))), ("chiseled_bookshelf[facing=south]", books),
                                         ("jukebox", items((0, "music_disc_11", 1), (1, "music_disc_11", 1))))):
        plot.block(x, 0, 0, "barrel")
        plot.block(x, 1, 0, "hopper[facing=down]")
        plot.block(x, 2, 0, block)
        plot.block(x, 3, 0, "hopper[facing=down]")
        plot.block(x, 4, 0, "barrel" + source, 10)
        plot.block(x, 1, 1, "stone")
        plot.block(x, 2, 1, "comparator[facing=north]")
    # the jukebox locks both of its hoppers as long as it plays, which is 1420 ticks
    for x, slot, stack, tick in ((0, 0, "iron_ingot[count={min:5}]", 1060), (1, 0, "bone_meal[count={min:4}]", 660), (2, 0, "cobblestone[count=64]", 570), (3, 11, "book", 150)):
        arrived(plot, x, 0, 0, slot, stack, tick, (x, 4, 1))
    put(plot, 1, 4, 0, 0, "wheat 64", plot.restart + 100)
    put(plot, 2, 4, 0, 0, "cobblestone 64", plot.restart + 100)
    for slot in range(12):
        put(plot, 3, 4, 0, slot, "book", plot.restart + 100)
