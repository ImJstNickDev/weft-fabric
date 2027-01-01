"""Redstone, pistons and duplication tricks (group A)."""
from . import EVERYWHERE, machine

CYCLES = 3
CORNER_FIRST = tuple(sorted(EVERYWHERE, key=lambda copy: copy[0] != "corner of chunks"))  # then even a single copy lies in four chunks


@machine("A10", "repeater, comparator, observer and torch due in one tick", (9, 3, 9), copies=CORNER_FIRST,
         works=lambda seen: seen["events"]["tick"] == 1386 and seen["events"]["blockEvent"] == 963)
def due_in_one_tick(plot):
    plot.fill(0, 0, 0, 8, 0, 8, "stone")
    # a loop of two repeaters and dust, started with a short pulse
    plot.block(1, 1, 1, "redstone_wire[east=side,west=side]")
    plot.block(2, 1, 1, "repeater[facing=west,delay=2]")
    plot.block(3, 1, 1, "redstone_wire[west=side,south=side]")
    plot.block(3, 1, 2, "redstone_wire[north=side,south=side]")
    plot.block(3, 1, 3, "redstone_wire[north=side,west=side,south=side]")
    plot.block(2, 1, 3, "repeater[facing=east,delay=2]")
    plot.block(1, 1, 3, "redstone_wire[east=side,north=side]")
    plot.block(1, 1, 2, "redstone_wire[north=side,south=side]")
    # the same signal reaches a repeater, a comparator, an observer and a torch
    plot.fill(3, 1, 4, 3, 1, 6, "redstone_wire[north=side,south=side,east=side]")
    plot.block(4, 1, 4, "repeater[facing=west,delay=1]")
    plot.block(4, 1, 5, "comparator[facing=west]")
    plot.block(4, 1, 6, "observer[facing=west]")
    plot.block(3, 1, 7, "stone")
    plot.block(4, 1, 7, "redstone_wall_torch[facing=east]")
    for z in range(4, 8):
        plot.block(5, 1, z, "sticky_piston[facing=east]")
        plot.block(6, 1, z, "slime_block" if z % 2 else "stone")
    plot.pulse(0, 1, 1, tick=20, length=3)
    # It rests for a while and starts again shortly before the restart. So it does the same in every run, however long that is,
    # and a comparator, an observer and a torch that are due together are saved.
    plot.block(1, 1, 2, "air", 1000)
    plot.block(1, 1, 2, "redstone_wire[north=side,south=side]", 1020)
    plot.pulse(0, 1, 1, tick=plot.restart - 20, length=3)
    # Three observers with lamps on a border between chunks: the middle one is told first, and no order of places is like that.
    # When they notice the second change their lamps want to go out in the same tick, and the lamps have waited for longer.
    for x in (4, 3, 5):
        plot.block(x, 1, 8, "observer[facing=up]")
        plot.block(x, 0, 8, "redstone_lamp")
        for start in (100, 200):
            plot.block(x, 2, 8, "stone", start)
            plot.block(x, 2, 8, "air", start + 6)


@machine("A12", "torches that burn out", (5, 4, 7), works=lambda seen: seen["events"]["tick"] == 178)
def burn_out(plot):
    plot.fill(0, 0, 0, 4, 0, 6, "stone")
    # The torch powers the block that it hangs on. After 8 changes it stays off for good: it is due in two ticks already, so the
    # other try, after 160 ticks, gets lost.
    plot.block(1, 1, 1, "stone")
    plot.block(2, 1, 1, "redstone_wall_torch[facing=east]")
    plot.block(2, 2, 1, "stone", tick=20)
    plot.block(1, 2, 1, "redstone_wire[east=up,west=side]", tick=20)
    plot.block(2, 3, 1, "redstone_wire[west=side]", tick=20)
    # With a repeater in the loop nothing else is due, and the torch comes back after 160 ticks, again and again. At the restart
    # it waits for that.
    plot.block(1, 1, 4, "stone")
    plot.block(1, 1, 5, "stone")
    plot.block(1, 2, 4, "redstone_torch")
    plot.block(2, 1, 4, "repeater[facing=east,delay=1]")
    plot.block(3, 1, 4, "redstone_wire[south=side,west=side]")
    plot.block(3, 1, 5, "redstone_wire[north=side,west=side]")
    plot.block(2, 1, 5, "redstone_wire[east=side,west=up]")
    plot.block(1, 2, 5, "redstone_wire[east=side,north=side]", tick=20)
    plot.block(1, 2, 5, "air", tick=900)
    plot.block(1, 2, 5, "redstone_wire[east=side,north=side]", tick=plot.restart - 100)


@machine("A1", "TNT duper", (4, 5, 5), works=lambda seen: seen["appeared"]["tnt"] == 10 and seen["blocks"]["tnt"] == 1)
def tnt_duper(plot):
    _moving_pair(plot)
    # a torch lights the TNT as soon as it notices
    plot.block(2, 3, 4, "obsidian")
    plot.block(2, 3, 3, "redstone_wall_torch[facing=north]")
    for start in range(40, 440, 40):
        _move(plot, start)
        plot.block(2, 3, 2, "tnt", start - 8, strict=True)
        plot.kill("tnt", start + 2)
        plot.block(3, 3, 2, "air", start + 10)  # the block that was lit is still there; without it this command fails
    plot.block(3, 3, 2, "tnt", 440)


@machine("A2", "rail duper", (4, 5, 3), works=lambda seen: seen["blocks"]["rail"] == 1 and seen["appeared"]["item"] == 20)
def rail_duper(plot):
    _moving_pair(plot)
    plot.block(2, 3, 2, "rail[shape=east_west]")
    for start in range(40, 440, 40):
        _move(plot, start)


def _moving_pair(plot):
    """A sticky piston with two lines of blocks. The support of the torch leaves its place before the upper line moves."""
    plot.block(0, 3, 2, "sticky_piston[facing=east]")
    plot.block(1, 3, 2, "slime_block")
    plot.block(1, 2, 2, "slime_block")
    plot.block(2, 2, 2, "stone")


def _move(plot, start):
    plot.block(2, 2, 1, "redstone_wall_torch[facing=north]", start - 10)
    plot.pulse(0, 4, 2, start, length=12)


@machine("A2", "carpet duper", (4, 5, 4), works=lambda seen: seen["blocks"]["white_carpet"] == 1 and seen["appeared"]["item"] == 20)
def carpet_duper(plot):
    plot.block(0, 3, 2, "sticky_piston[facing=east]")
    plot.fill(1, 3, 2, 1, 3, 3, "slime_block")
    plot.block(1, 2, 3, "slime_block")
    plot.block(2, 2, 3, "stone")
    plot.block(3, 2, 2, "stone")
    plot.block(2, 2, 2, "stone")
    plot.block(2, 3, 2, "white_carpet")
    for start in range(40, 440, 40):
        # the carpet lies on a torch, and the block that holds the torch moves first
        plot.block(2, 2, 2, "redstone_wall_torch[facing=north]", start - 10)
        plot.pulse(0, 4, 2, start, length=12)
        plot.block(2, 2, 2, "stone", start + 13)


@machine("A3", "sand through the End portal", (3, 5, 3), group="the End", works=lambda seen: seen["appeared"]["falling_block"] == 5 and seen["blocks"]["sand"] == 1)
def sand_duper(plot):
    plot.fill(0, 0, 0, 2, 0, 2, "stone")
    plot.block(1, 1, 1, "end_portal")
    plot.visits.append(("minecraft:the_end", 100, 0))
    for start in range(20 + plot.number, 1000, 200):
        # it touches the portal and the ground in the same tick, so it leaves and lands
        plot.block(0, 1, 1, "air", start - 1, unsure=start < 200)
        plot.summon("falling_block", 0.6, 2.9, 1.5, 'BlockState:{Name:"minecraft:sand"},Time:1', motion=(0, -1, 0), tick=start)


@machine("A3", "sand arriving in the End", (13, 30, 13), group="the End", at=("minecraft:the_end", (94, 45, -6)),
         works=lambda seen: seen["appeared"]["falling_block"] in (5, 5 * len(EVERYWHERE)))
def sand_arrives(plot):
    pass  # the sand of all copies of the machine above, or of a single one


@machine("A4", "string duper", (9, 5, 3), works=lambda seen: seen["ground"]["string"] == 5 * CYCLES and seen["blocks"]["tripwire_hook"] == 2)
def string_duper(plot):
    # Water breaks two pieces of the string. A piece that breaks only wakes the hook in the south or in the west, and only
    # if nothing is missing on the way. That hook puts the piece back if it finds another gap behind it, and lets the water
    # break it again. So it depends on the direction which of the two rounds gives three strings instead of two.
    plot.fill(0, 0, 0, 8, 4, 2, "stone")
    plot.fill(1, 1, 1, 7, 2, 1, "air")
    plot.fill(1, 4, 1, 7, 4, 1, "air")  # for a string that is in the way when the stone comes back
    plot.block(1, 2, 1, "tripwire_hook[facing=east]")
    plot.block(7, 2, 1, "tripwire_hook[facing=west]")
    for x in range(2, 7):
        plot.block(x, 2, 1, "tripwire[east=true,west=true]")
    for number in range(2 * CYCLES):
        start = 20 + 100 * number
        for x, delay in ((3, 0), (5, 4)) if number % 2 else ((5, 0), (3, 4)):
            plot.block(x, 3, 1, "water", start + delay)
            plot.block(x, 3, 1, "stone", start + 40)
            plot.block(x, 2, 1, "tripwire[east=true,west=true]", start + 75)


@machine("A5", "tripwire hook duper", (7, 5, 4), works=lambda seen: seen["ground"]["tripwire_hook"] == CYCLES and seen["blocks"]["tripwire_hook"] == 2)
def hook_duper(plot):
    # The far hook is set first; its signal lights the TNT that holds the near hook, which falls and is then set as well.
    # A string only wakes the hook in the south or in the west, and that one has to be the near hook. So two of the turns are mirrored.
    mirrored = plot.turns in (1, 2)
    east, west = ("west", "east") if mirrored else ("east", "west")
    near, far = (6, 0) if mirrored else (0, 6)  # the blocks that hold the hooks
    near_hook, far_hook = (5, 1) if mirrored else (1, 5)
    plot.fill(0, 0, 0, 6, 1, 3, "stone")
    plot.fill(0, 2, 2, 6, 2, 2, "stone")
    plot.fill(near, 3, 2, far_hook, 3, 2, "redstone_wire[east=side,west=side]")
    plot.block(far, 2, 1, "stone")
    plot.block(far, 3, 2, f"redstone_wire[north=side,{west}=side]")
    plot.block(far, 3, 1, "redstone_wire[south=side,north=side]")
    plot.block(near, 2, 1, "tnt")
    plot.block(near_hook, 2, 1, f"tripwire_hook[facing={east}]")
    plot.block(far_hook, 2, 1, f"tripwire_hook[facing={west}]")
    for x in range(2, 5):
        plot.block(x, 2, 1, "tripwire[east=true,west=true]")
    for start in range(20, 20 + 100 * CYCLES, 100):
        plot.summon("item", 3.5, 2.1, 1.5, 'Item:{id:"minecraft:stick",count:1}', motion=(0, 0, 0), tick=start)
        plot.kill("tnt", start + 5)
        for item, z in (("tripwire_hook", 3.5), ("stick", 0.5)):
            plot.lift(3.5, 2.0, z, start + 6, more=f',nbt={{Item:{{id:"minecraft:{item}"}}}}')
        plot.block(near, 2, 1, "tnt", start + 50, strict=True)


@machine("A5", "dust on a trapdoor that opens", (4, 3, 3), works=lambda seen: seen["appeared"]["item"] == 2 * CYCLES and seen["blocks"]["oak_trapdoor"] == 1)
def trapdoor_dust(plot):
    plot.fill(0, 0, 0, 3, 0, 2, "stone")
    plot.block(1, 1, 1, "glass")
    plot.block(1, 2, 1, "redstone_wire[east=side,west=side]")
    plot.block(2, 1, 1, "oak_trapdoor[half=top,facing=west]")
    for number in range(2 * CYCLES):
        # the power comes through the dust on the trapdoor, or from the other side
        plot.block(2, 2, 1, "redstone_wire[east=side,west=side]", 20 + 40 * number)
        plot.pulse(*((3, 1, 1) if number % 2 else (0, 2, 1)), 30 + 40 * number, length=4)


@machine("A5", "rail that is gone before it is laid", (5, 3, 3), works=lambda seen: seen["ground"]["rail"] == CYCLES and seen["blocks"]["rail"] == 2)
def vanishing_rail(plot):
    # it lights the TNT that it lies on and falls, and only then turns the rails beside it
    plot.fill(0, 0, 0, 4, 0, 2, "stone")
    plot.block(2, 0, 1, "redstone_block")
    plot.block(1, 1, 1, "stone")
    plot.block(3, 1, 1, "stone")
    for start in range(20, 20 + 60 * CYCLES, 60):
        plot.block(1, 2, 1, "rail[shape=north_south]", start - 10, strict=True)
        plot.block(3, 2, 1, "rail[shape=north_south]", start - 10, strict=True)
        plot.block(2, 1, 1, "tnt", start - 10, strict=True)
        plot.block(2, 2, 1, "rail[shape=north_south]", start)
        plot.kill("tnt", start + 2)
        plot.expect(1, 2, 1, "rail[shape=east_west]", start + 2)
        plot.expect(3, 2, 1, "rail[shape=east_west]", start + 2)
        plot.lift(0.5, 1, 0.5, start + 2)


@machine("A6", "headless piston that removes bedrock", (4, 3, 3), works=lambda seen: seen["blocks"]["bedrock"] == 1)
def headless(plot):
    plot.fill(0, 0, 0, 3, 0, 2, "stone")
    plot.block(2, 1, 1, "bedrock")
    plot.block(3, 1, 1, "bedrock")
    plot.block(1, 1, 1, "piston[facing=east,extended=true]", strict=True)
    plot.block(1, 2, 1, "stone", 20)


@machine("A6", "piston that is turned before its event", (5, 4, 5), works=lambda seen: seen["events"]["blockEvent"] == 3 and seen["blocks"]["sticky_piston"] == 1)
def turned_piston(plot):
    # the event of the first change finds another direction, that of the second one another kind of piston
    plot.fill(0, 0, 0, 4, 0, 4, "stone")
    plot.block(2, 1, 2, "piston[facing=east]")
    plot.block(3, 1, 2, "sand")
    plot.block(2, 1, 1, "gravel")
    plot.block(2, 2, 2, "redstone_block", 20)
    plot.block(2, 1, 2, "piston[facing=north]", 20, strict=True)
    plot.block(2, 2, 2, "air", 30)
    plot.block(2, 1, 2, "sticky_piston[facing=west,extended=true]", 30, strict=True)
    plot.pulse(2, 2, 2, 40, length=1)


@machine("A6", "piston that loses its head in an explosion", (5, 3, 3), works=lambda seen: seen["blocks"]["piston"] == 1 and not seen["blocks"]["bedrock"])
def beheaded(plot):
    # the head is hit on its way out; the rest stays extended, and when it goes back it takes away what is in front of it
    plot.fill(0, 0, 0, 4, 0, 2, "obsidian")
    plot.block(1, 1, 1, "piston[facing=east]")
    plot.pulse(0, 1, 1, 20, length=20)
    plot.summon("tnt", 3.5, 1.2, 1.5, "fuse:1,explosion_power:1f", motion=(0, 0, 0), tick=20)
    plot.expect(1, 1, 1, "piston[facing=east,extended=true]", 30)
    plot.block(2, 1, 1, "bedrock", 30)


@machine("A7", "sticky pistons with short pulses", (6, 3, 11), works=lambda seen: seen["events"]["blockEvent"] == 133 and seen["blocks"]["stone"] == 66 + 5)
def short_pulses(plot):
    plot.fill(0, 0, 0, 5, 0, 10, "stone")
    for number, z in enumerate(range(1, 9, 2)):
        plot.block(1, 1, z, "sticky_piston[facing=east]")
        plot.block(2, 1, z, "stone")
        for start in range(20, 320, 30):
            plot.pulse(0, 1, z, start, length=number + 1)
    # two ticks from an observer are something else than two ticks from a command, which comes before everything else in a tick
    plot.block(1, 1, 9, "observer[facing=west]")
    plot.block(2, 1, 9, "sticky_piston[facing=east]")
    plot.block(3, 1, 9, "stone")
    for start in range(20, 320, 60):
        plot.block(0, 1, 9, "stone", start)
        plot.block(0, 1, 9, "air", start + 30)


@machine("A7", "sticky piston that loses its power when a block lands", (7, 4, 3),
         works=lambda seen: seen["events"]["blockEvent"] == 4 * CYCLES and seen["blocks"]["stone"] == 21 + 3)
def landing(plot):
    # the first piston puts a stone on the lower dust, and that cuts the way to the second one; this pulse has two ticks too,
    # but it ends while the blocks land, and then the second piston takes its stone back
    plot.fill(0, 0, 0, 6, 0, 2, "stone")
    plot.block(0, 2, 1, "sticky_piston[facing=east]")
    plot.block(1, 2, 1, "stone")
    plot.block(2, 1, 1, "redstone_wire")
    plot.block(3, 1, 1, "stone")
    plot.block(3, 2, 1, "redstone_wire")
    plot.block(4, 2, 1, "sticky_piston[facing=east]")
    plot.block(5, 2, 1, "stone")
    for start in range(20, 20 + 40 * CYCLES, 40):
        plot.block(0, 3, 1, "redstone_block", start)
        plot.pulse(2, 1, 2, start, length=10)
        plot.expect(5, 2, 1, "stone", start + 8)
        plot.block(0, 3, 1, "air", start + 15)


@machine("A7", "sticky piston with a pulse that ends in the same tick", (4, 3, 5), works=lambda seen: seen["events"]["blockEvent"] == 50 and seen["blocks"]["stone"] == 20 + 1)
def zero_pulse(plot):
    # both pistons get their power together, and the second one pushes away what powers the first one
    plot.fill(0, 0, 0, 3, 0, 4, "stone")
    plot.block(1, 1, 3, "sticky_piston[facing=east]")
    plot.block(2, 1, 3, "stone")
    plot.block(0, 1, 2, "piston[facing=south]")
    for start in range(20, 320, 30):
        plot.block(0, 1, 3, "redstone_block", start)
        plot.pulse(0, 1, 1, start, length=4)
        # the block is left behind at once; these commands fail if something is not where it should be
        plot.expect(3, 1, 3, "stone", start + 1)
        plot.block(0, 1, 4, "air", start + 10)
        plot.block(3, 1, 3, "air", start + 10)
        plot.block(2, 1, 3, "stone", start + 15)


@machine("A8", "piston that is powered from above and waits for an update", (6, 4, 3), works=lambda seen: seen["events"]["blockEvent"] == 4)
def quasi(plot):
    plot.fill(0, 0, 0, 5, 0, 2, "stone")
    plot.block(1, 1, 1, "piston[facing=east]")
    plot.block(2, 1, 1, "slime_block")
    for start in (20, 80):
        # two blocks above the piston: it is powered, but nobody tells it until another block beside it changes
        plot.block(1, 3, 1, "redstone_block", start)
        plot.expect(1, 1, 1, "piston[facing=east,extended=false]", start + 10)
        plot.block(0, 1, 1, "stone", start + 10)
        plot.block(1, 3, 1, "air", start + 20)
        plot.expect(1, 1, 1, "piston[facing=east,extended=true]", start + 30)
        plot.block(0, 1, 1, "air", start + 30)


@machine("A9", "field of redstone dust", (9, 2, 9), works=lambda seen: seen["events"]["neighbour"] > 80000 and seen["blocks"]["redstone_wire"] == 80)
def dust_field(plot):
    # the order in which dust tells its neighbours depends on where it is
    plot.fill(0, 0, 0, 8, 0, 8, "stone")
    plot.fill(0, 1, 0, 8, 1, 8, "redstone_wire")
    for start in range(20, 120, 20):
        plot.block(4, 1, 4, "redstone_block", start)
        plot.block(4, 1, 4, "stone", start + 10)


@machine("A11", "two pistons for one block", (7, 3, 7), copies=CORNER_FIRST, works=lambda seen: seen["events"]["blockEvent"] == 120)
def two_pistons(plot):
    plot.fill(0, 0, 0, 6, 0, 6, "stone")
    # when they go back all three want to pull the same block
    plot.block(1, 1, 3, "sticky_piston[facing=east]")
    plot.block(5, 1, 3, "sticky_piston[facing=west]")
    plot.block(3, 1, 3, "slime_block")
    plot.block(3, 1, 1, "sticky_piston[facing=south]")
    plot.block(3, 1, 2, "stone")
    plot.block(3, 1, 4, "stone")
    plot.fill(0, 1, 5, 6, 1, 5, "redstone_wire")
    for start in range(20, 420, 20):
        plot.block(1, 2, 3, "redstone_block", start)
        plot.block(5, 2, 3, "redstone_block", start)
        plot.block(3, 2, 1, "redstone_block", start)
        plot.fill(1, 2, 1, 5, 2, 3, "air", start + 10)


@machine("A13", "chain of more updates than allowed", (31, 2, 31), copies=(("in a chunk", 0), ("corner of regions", 1)), group="short chains",
         works=lambda seen: 50_000 < seen["events"]["neighbour"] < 100_000)
def endless_chain(plot):
    plot.fill(0, 0, 0, 30, 0, 30, "stone")
    plot.fill(0, 1, 0, 30, 1, 30, "redstone_wire")
    plot.block(15, 1, 15, "redstone_block", 20)
    plot.block(15, 1, 15, "stone", 40)


@machine("A13", "update suppressor", (3, 4, 3), works=lambda seen: seen["events"]["tick"] == 1 and seen["blocks"]["activator_rail"] == 1)
def suppressor(plot):
    # the rail throws an error when it goes out, and so the lamp never hears that its power is gone
    plot.run("carpet updateSuppressionSimulator StackOverflowError")
    plot.block(1, 0, 1, "lapis_ore")
    plot.block(1, 1, 1, "activator_rail[shape=east_west]")
    plot.block(1, 3, 1, "redstone_lamp")
    plot.block(1, 2, 1, "redstone_block")
    plot.block(1, 2, 1, "air", 20, unsure=True)
    plot.expect(1, 3, 1, "redstone_lamp[lit=true]", 40)
    plot.block(0, 3, 1, "stone", 40)  # any other update tells it
    plot.expect(1, 3, 1, "redstone_lamp[lit=false]", 50)


@machine("A14", "pistons that are on their way at the restart", (4, 3, 9), works=lambda seen: seen["blocks"]["moving_piston"] == 4 * 2)
def halfway(plot):
    # two push and two pull, and of each pair one is in the first and one in the second tick of its way
    plot.fill(0, 0, 0, 3, 0, 8, "stone")
    for z, pulls, start in ((1, False, plot.restart - 1), (3, False, plot.restart), (5, True, plot.restart - 1), (7, True, plot.restart)):
        plot.block(1, 1, z, "sticky_piston[facing=east]")
        plot.block(2, 1, z, "stone")
        if pulls:
            plot.block(0, 1, z, "redstone_block", 20)
        for number in range(CYCLES):
            plot.block(0, 1, z, "air" if (number % 2 == 0) == pulls else "redstone_block", start + 20 * number)


@machine("A15", "note block, sculk sensor and copper bulb", (10, 3, 3), copies=CORNER_FIRST, works=lambda seen: seen["events"]["tick"] == 21)
def listening(plot):
    # the sensor hears the note from the next chunk, and every other note lights the bulb; a comparator tells the lamp
    plot.fill(0, 0, 0, 9, 0, 2, "stone")
    plot.block(1, 1, 1, "note_block")
    plot.block(5, 1, 1, "sculk_sensor")
    plot.block(6, 1, 1, "redstone_wire")
    plot.block(7, 1, 1, "copper_bulb")
    plot.block(8, 1, 1, "comparator[facing=west]")
    plot.block(9, 1, 1, "redstone_lamp")
    for start in range(20, 20 + 60 * 2 * CYCLES, 60):
        plot.pulse(0, 1, 1, start)
    plot.pulse(0, 1, 1, plot.restart - 1)  # the last note is still on its way at the restart
