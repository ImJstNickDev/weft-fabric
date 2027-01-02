"""Numbered items on their way through everything that moves them, while somebody breaks it at the wrong moment (group F).

No copy is like another one: what it is made of, when something breaks and what breaks comes from `plot.random`, which only
depends on the seed and on the name of the copy. Nothing here has to be useful, but in the end every item has to be there once.
"""
from . import EVERYWHERE, machine
from .edges import STRAIGHT, _portal
from .mods import COLOURS, IN_INVENTORY, REST, SORTER, WHITELIST

TICKS = 1600
HALVES = 0, TICKS  # the second one begins with the restart
QUIET = 200  # at the end of each half nothing is broken any more
AROUND = ("north", "east", "south", "west")
FEW = EVERYWHERE[::5]


def contents(plot, slots, most=1, more=()):
    """Items for a container; with `most` above 1 they are stacks of a random size. `more` are further items."""
    return "Items:[" + ",".join([*(plot.item(slot=slot, count=plot.random.randint(1, most)) for slot in slots), *more]) + "]"


def moments(plot, first, every, halves=HALVES):
    """Random ticks in each half, on average `every` ticks apart."""
    for start in halves:
        tick = start + first
        while tick < start + TICKS - QUIET:
            yield tick
            tick += plot.random.randint(1, 2 * every - 1)


def shell(plot, inside="air"):
    """Glass around the whole machine, and a tub around that: an item that is locked in by blocks moves up through all of them, also through
    the roof, and a dropper at the edge shoots through the wall."""
    x, y, z = plot.size
    plot.fill(-4, -4, -4, x + 3, y + 2, z + 3, "barrier")
    plot.fill(-3, -3, -3, x + 2, y + 2, z + 2, "air")
    plot.fill(0, 0, 0, x - 1, y - 1, z - 1, "glass")
    plot.fill(1, 1, 1, x - 2, y - 2, z - 2, inside)


def _container(plot):
    kind = plot.random.choices(("hopper", "barrel", "chest", "trapped_chest", "dropper"), (60, 12, 12, 6, 10))[0]
    if kind == "hopper":
        return plot.named(f"hopper[facing={plot.random.choice((*AROUND, 'down', 'down'))}]")
    return plot.named(f"{kind}[facing={plot.random.choice(AROUND if 'chest' in kind else (*AROUND, 'up', 'down'))}]")


def _renew(plot, cell, tick, most, block):
    """Breaks a block and puts it back within `most` ticks. Those of mods lose a name when they break, so they have no number.

    They do not fall out themselves: soon they would be half of all that moves here, and nobody would count it.
    """
    name = block.partition("[")[0].partition("{")[0]
    of_mod = ":" in name
    for start, state in ((tick, "air"), (tick + plot.random.randint(1, most), block if of_mod else plot.named(block))):
        plot.smash(*cell, start, state)
        if of_mod:
            plot.kill("item", start, more=f',nbt={{Item:{{id:"{name}"}}}}')


@machine("F1", "web of hoppers and containers", (9, 10, 9), group="flows", ticks=TICKS, works=lambda seen: seen["events"]["items"] > 1800)
def web(plot):
    random = plot.random
    shell(plot)
    cells = [(x, y, z) for y in range(1, 8) for x in range(1, 8) for z in range(1, 8)]
    used = {cell for cell in cells if random.random() < 0.65}
    stores = random.sample(sorted(cell for cell in used if cell[1] > 3), 6)
    for cell in sorted(used):
        if cell in stores:
            boxes = plot.shulker({}, slot=26, count=8)  # with the settings of the server empty ones make a stack
            plot.block(*cell, plot.named(f"barrel{{{contents(plot, range(26), 1 if stores.index(cell) < 3 else 64, [boxes])}}}"))
        else:
            plot.block(*cell, _container(plot))
    for tick in (*range(35, TICKS, 40), *range(TICKS + 35, 2 * TICKS, 40)):
        plot.lift(1.5 + random.randrange(7), 8.5, 1.5 + random.randrange(7), tick)
    for tick in moments(plot, 20, 5):
        cell = random.choice(cells)
        if cell not in used:
            plot.pulse(*cell, tick, length=random.randint(1, 6), unsure=True)  # for the droppers, and it stops hoppers
            continue
        action = random.random()
        if action < 0.4:  # another container in its place at once
            plot.smash(*cell, tick, _container(plot))
        elif action < 0.8:
            plot.smash(*cell, tick)
            plot.smash(*cell, tick + random.randint(1, 9), _container(plot))
        else:  # eight at once
            x, y, z = (min(value, 6) for value in cell)
            plot.run(f"fill {_text(plot.at(x, y, z))} {_text(plot.at(x + 1, y + 1, z + 1))} air destroy", tick, unsure=True)
            for cell in ((x, y, z), (x + 1, y, z), (x, y + 1, z + 1), (x + 1, y + 1, z + 1)):
                if cell in used:  # a pulse would delete what is in a container in its place
                    plot.smash(*cell, tick + 2, _container(plot))


def _text(place):
    return " ".join(map(str, place))


@machine("F2", "shulker boxes that are filled, emptied and broken", (9, 10, 7), group="flows", ticks=TICKS, works=lambda seen: seen["events"]["items"] > 2700)
def loader(plot):
    random = plot.random
    shell(plot)
    kinds = "shulker_box", "red_shulker_box"
    boxes = []
    for slot in range(9):
        inside = {place: plot.item(count=random.randint(1, 64)) for place in random.sample(range(27), 12)}
        boxes.append(plot.shulker(inside, random.choice(kinds), slot))
    plot.block(5, 4, 3, f"dispenser[facing=west]{{Items:[{','.join(boxes)}]}}")
    plot.block(5, 5, 3, "hopper[facing=down]")
    plot.block(2, 3, 3, "stone")
    plot.block(3, 4, 3, "piston[facing=east]")
    plot.block(4, 7, 3, "hopper[facing=down]")
    plot.block(4, 6, 3, f"barrel{{{contents(plot, range(27), 16)}}}")
    plot.block(4, 5, 3, "hopper[facing=down]")
    plot.block(4, 3, 3, "hopper[facing=down]")
    plot.block(4, 2, 3, plot.named("barrel"))
    plot.block(4, 1, 3, plot.named("hopper[facing=down]"))  # it takes out of the barrel until both break
    # the dispenser puts a box down, the hoppers fill and empty it, the piston breaks it in the middle of that, and all of it goes back to the top
    ends = 0
    for tick in moments(plot, 20, 12):
        if tick < ends:
            continue
        plot.pulse(6, 4, 3, tick, length=3)
        breaks = tick + random.randint(5, 40)
        plot.block(2, 4, 3, "redstone_torch", breaks)  # not a whole block, because the piston can carry an item to this place
        plot.block(2, 4, 3, "air", breaks + random.randint(1, 5))
        for y, block in ((2, "barrel"), (1, "hopper[facing=down]")):
            plot.smash(4, y, 3, breaks + 6)
            plot.smash(4, y, 3, breaks + 7, plot.named(block))
        only = [f'nbt={{Item:{{id:"minecraft:{kind}"}}}}' for kind in kinds]
        for kind in only:
            plot.lift(5.5, 6.2, 3.5, breaks + 8, more=f",{kind}")
        plot.lift(4.5, 8.2, 3.5, breaks + 8, more="".join(f",{kind.replace('=', '=!', 1)}" for kind in only))
        ends = breaks + 12


@machine("F3", "minecarts that are loaded, emptied and broken", (11, 8, 11), copies=EVERYWHERE[::2], group="flows", ticks=TICKS, works=lambda seen: seen["events"]["items"] > 1100 and seen["entities"]["hopper_minecart"] == 3)
def carts(plot):
    random = plot.random
    shell(plot)
    plot.fill(1, 1, 1, 9, 2, 9, "stone")
    for x, z, shape in ((2, 2, "south_east"), (8, 2, "south_west"), (8, 8, "north_west"), (2, 8, "north_east")):
        plot.block(x, 3, z, f"rail[shape={shape}]", 2)
    for i in range(3, 8):
        for x, z, shape in ((i, 2, "east_west"), (i, 8, "east_west"), (2, i, "north_south"), (8, i, "north_south")):
            under = "redstone_block" if i % 2 else "hopper[facing=down]"
            plot.block(x, 2, z, under)
            plot.block(x, 3, z, f"powered_rail[shape={shape}]" if i % 2 else f"rail[shape={shape}]", 2)
            if not i % 2:
                plot.block(x, 1, z, plot.named("barrel"))
                plot.block(x, 4, z, "hopper[facing=down]")
                plot.block(x, 5, z, plot.named(f"barrel{{{contents(plot, range(9), 16)}}}"))
    plot.fill(4, 3, 4, 6, 6, 6, "stone")
    for number, kind in enumerate(("hopper", "chest", "hopper", "chest", "hopper")):
        _cart(plot, kind, 3 + number, 5)
    barrels = [(x, z) for i in (4, 6) for x, z in ((i, 2), (i, 8), (2, i), (8, i))]
    for tick in moments(plot, 40, 25):
        action = random.random()
        x, z = random.choice(barrels)
        if action < 0.5:  # what has arrived goes back to the top
            plot.smash(x, 1, z, tick)
            plot.smash(x, 1, z, tick + 1, plot.named("barrel"))
            up, side = random.choice(barrels)
            plot.lift(up + 0.5, 3.8, side + 0.5, tick + 2)
        elif action < 0.8:
            kind = random.choice(("hopper", "chest"))
            low, _ = plot.box
            plot.run(f"execute positioned {_text(low)} run kill @e[type={kind}_minecart,distance=..30,sort=nearest,limit=1]", tick)
            _cart(plot, kind, random.randint(3, 7), tick)
        else:
            plot.smash(x, 5, z, tick)
            plot.smash(x, 5, z, tick + random.randint(1, 5), plot.named("barrel"))
            plot.lift(x + 0.5, 3.8, z + 0.5, tick + 6)


def _cart(plot, kind, x, tick):
    side, speed = plot.random.choice(((2.5, 0.3), (8.5, -0.3)))  # all go round the same way, or soon they would only push each other
    plot.summon(f"{kind}_minecart", x + 0.5, 3.1, side, motion=(speed, 0, 0), tick=tick)


# where a player dies the backpack becomes a block if the mod finds a place for it, else it is dropped
@machine("F4", "players who die or leave with a backpack on", (9, 8, 9), copies=FEW, group="flows", ticks=TICKS, away=True,
         works=lambda seen: seen["blocks"]["standard"] > 0 and seen["appeared"]["backpack"] >= 8)
def backpacks(plot):
    random = plot.random
    shell(plot)
    plot.fill(1, 1, 1, 7, 1, 7, "stone")
    name = plot.player(4.5, 2.0, 4.5)
    spawn = f"player {name} spawn at {_text(plot.point(4.5, 2.0, 4.5))} facing 0 0 in {plot.dimension} in survival"
    for start in (half + 20 + 170 * number for half in HALVES for number in range(8)):
        if start < TICKS:
            inside = {slot: plot.item(count=random.randint(1, 64)) for slot in random.sample(range(27), 9)}
            backpack = plot.shulker(inside, "travelersbackpack:standard", holds="travelersbackpack:backpack_container")
            plot.summon("item", 4.5, 2.2, 4.5, f"Item:{backpack}", tick=start)
        else:  # by now there are enough of them: he takes all, and puts one on
            plot.run(f"fill {_text(plot.at(1, 1, 1))} {_text(plot.at(7, 6, 7))} air replace travelersbackpack:standard destroy", start, unsure=True)
            for kind in "item", "travelersbackpack:backpack":  # what lies there is an entity of the mod
                plot.lift(4.5, 2.2, 4.5, start + 1, kind)
        plot.run(f"weft-testkit wear-backpack {name}", start + 14)  # nobody can take anything from the ground for 10 ticks
        if random.random() < 0.5:  # with the backpack in the file of the player, and back
            plot.run(f"player {name} kill", start + 20)
            plot.run(spawn, start + 30)
        dies = start + random.randint(95, 140)
        plot.death(name, dies)
        plot.run(spawn, dies + random.randint(5, 20))


@machine("F5", "players who die, leave and come back", (9, 6, 9), copies=FEW, group="flows", ticks=TICKS, away=True,
         works=lambda seen: seen["entities"]["player"] == 2 and seen["appeared"]["item"] > 280)
def players(plot):
    random = plot.random
    shell(plot)
    plot.fill(1, 1, 1, 7, 1, 7, "stone")
    names = [plot.player(2.5 + 4 * number, 2.0, 4.5, facing="east") for number in range(2)]
    for number in range(60):
        plot.summon("item", 1.5 + number % 7, 2.2, 1.5 + number // 7 % 7, f"Item:{plot.item(count=random.randint(1, 64))}", tick=5)
    away = {}
    for tick in moments(plot, 40, 12):
        name = random.choice(names)
        if away.get(name, 0) >= tick:
            continue
        action = random.random()
        place = _text(plot.point(1.5 + random.randrange(7), 2.0, 1.5 + random.randrange(7)))
        if action < 0.35:
            plot.run(f"tp {name} {place}", tick)
        elif action < 0.7:
            plot.run(f"player {name} dropStack {random.choice(('all', 'mainhand', '3', '12'))}", tick, unsure=True)
        else:  # dead with everything on the ground, or gone with everything in a file
            if action < 0.88 and tick > max(away.get(name, 0), tick // TICKS * TICKS) + 60:  # nobody can be hurt just after he came
                plot.death(name, tick)
            else:
                plot.run(f"player {name} kill", tick)
            away[name] = tick + random.randint(3, 20)
            plot.run(f"player {name} spawn at {place} facing 0 0 in {plot.dimension} in survival", away[name])
            away[name] += 3


# a villager keeps what it has when it dies, a piglin trades its gold: so some of it is gone, in the original game too
@machine("F6", "mobs that pick things up and die", (11, 6, 11), copies=EVERYWHERE[::2], group="flows", ticks=TICKS, loses=True,
         works=lambda seen: seen["appeared"]["item"] > 220 and len(seen["holders"]) > 3)
def thieves(plot):
    random = plot.random
    shell(plot, "stone")
    plot.fill(1, 1, 1, 9, 3, 9, "air")
    things = ("iron_sword", "iron_helmet", "golden_boots", "bow", "stick", "gold_ingot", "wheat_seeds", "shield", "diamond_chestplate")
    for number in range(70):
        plot.summon("item", 1.5 + random.randrange(9), 1.2, 1.5 + random.randrange(9), f"Item:{plot.item(random.choice(things))}", tick=5)
    kinds = {
        "zombie": "CanPickUpLoot:1b,IsBaby:0b", "skeleton": "CanPickUpLoot:1b", "piglin": "CanPickUpLoot:1b,IsImmuneToZombification:1b", "fox": "CanPickUpLoot:1b",
        "allay": 'equipment:{mainhand:{id:"minecraft:stick",count:1}}', "villager": "CanPickUpLoot:1b", "dolphin": "CanPickUpLoot:1b,Air:300",
    }
    low, _ = plot.box
    for tick in moments(plot, 10, 20):
        kind = random.choice(sorted(kinds))
        plot.summon(kind, 1.5 + random.randrange(9), 1.0, 1.5 + random.randrange(9), f"PersistenceRequired:1b,{kinds[kind]}", tick=tick)
        plot.run(f"execute positioned {_text(low)} run kill @e[type={kind},{plot.within(0, 0, 0, 10, 5, 10)},sort=nearest,limit=1]", tick + random.randint(20, 120), unsure=True)
    # these live until the end of the first half, so one can see that they have picked something up
    for number, kind in enumerate(sorted(kinds)):
        plot.summon(kind, 2.5 + number, 1.0, 5.5, f"PersistenceRequired:1b,{kinds[kind]}", tick=TICKS - 70)
    plot.lift(5.5, 1.5, 5.5, TICKS - 60)


@machine("F7", "through a Nether portal and back", (11, 7, 11), copies=STRAIGHT, group="flows", ticks=TICKS, dimension="minecraft:the_nether", loaded=False,
         works=lambda seen: seen["appeared"]["item"] > 150 and seen["there appeared"]["item"] > 150 and seen["there appeared"]["chest_minecart"] > 3)
def commuters(plot):
    random = plot.random
    x, y, z = plot.at(5, 1, 5)
    there = plot.beside("minecraft:overworld", (8 * x - 5, y - 1, 8 * z - 5), (11, 7, 11))
    sides = plot, there
    for side in sides:
        side.random = random
        side.load(5, 5, 1)
        side.fill(0, 0, 0, 10, 6, 10, "glass", 8)
        side.fill(1, 1, 1, 9, 5, 9, "air", 8)
        _portal(side, 5, 5, 9)
        for number in range(40):
            side.summon("item", 5.5, 1.5, 5.5, f"Item:{plot.item(count=random.randint(1, 64))}", tick=20 + number)
        side.summon("chest_minecart", 5.5, 1.2, 5.5, contents(plot, range(9), 64), tick=40)
        side.summon("donkey", 5.5, 1.2, 5.5, "PersistenceRequired:1b,Tame:1b,ChestedHorse:1b,NoAI:1b," + contents(plot, range(1, 5), 64), tick=45)
    # Whoever has arrived leaves the portal, and 300 ticks later he may travel again. The items of all copies do that in the same tick.
    # A portal keeps its chunk for 300 ticks after an arrival. So a chunk that nobody else wants is gone for some ticks just before they travel.
    for start in (half + 80 + 340 * number for half in HALVES for number in range(4)):
        for side in sides:
            for kind, x, z in (("item", 2.5, 2.5), ("chest_minecart", 8.5, 2.5), ("donkey", 2.5, 8.5)):
                side.lift(x, 1.2, z, start, kind)
                side.lift(5.5, 1.3, 5.5, start + (330 if kind == "item" else random.randint(322, 336)), kind)
        side = random.choice(sides)
        side.unload(5, 5, start + 100)
        side.load(5, 5, start + 305)


def _linked(plot, last):
    """A linked chest with the same inventory as in three other copies."""
    number = plot.number // 4
    return f'linkedchests:linked_chest[facing=south]{{"linkedchests:dye_channel":{{colors:["{COLOURS[number % 16]}","{COLOURS[number // 16 % 16]}","{last}"]}}}}'


@machine("F8", "linked chests that are broken in several places", (7, 8, 5), group="flows", ticks=TICKS, works=lambda seen: seen["events"]["items"] > 1800)
def channels(plot):
    random = plot.random
    shell(plot)
    chest = _linked(plot, "blue")
    parts = {(2, 5, 2): "barrel", (2, 4, 2): "hopper[facing=down]", (2, 3, 2): chest, (4, 4, 2): chest, (4, 3, 2): "hopper[facing=down]", (4, 2, 2): "barrel"}
    for cell, block in parts.items():
        full = f"barrel{{{contents(plot, range(27), 16)}}}" if cell == (2, 5, 2) else block
        plot.block(*cell, full if full == chest else plot.named(full))
    plot.block(3, 5, 2, "hopper[facing=west]")
    for tick in moments(plot, 30, 12):
        cell = random.choice([*parts, (4, 2, 2), (4, 2, 2)])
        _renew(plot, cell, tick, 8, parts[cell])
        plot.lift(3.5, 6.2, 2.5, tick + 9)


@machine("F9", "sorter whose chests and pipes are broken", (14, 5, 9), group="flows", ticks=TICKS, works=lambda seen: seen["events"]["items"] > 800)
def sorting(plot):
    random = plot.random
    shell(plot)
    kinds = ("iron_ingot", "gold_ingot", "cobblestone", "dirt", "sand")
    first = ",".join(plot.item(random.choice(kinds), slot, count=random.randint(1, 64)) for slot in range(27))
    plot.block(1, 1, 4, f"chest[facing=north]{{Items:[{first}]}}")
    plot.block(1, 2, 4, "hopper[facing=down]")
    plot.block(2, 1, 4, f'{SORTER}:sorter_controller[facing=west]{{Items:[{{Slot:0b,id:"{SORTER}:sorter_amplifier",count:40}}]}}')
    plot.fill(3, 1, 4, 12, 1, 4, f"{SORTER}:pipe")
    parts = {(x, 1, 4): f"{SORTER}:pipe" for x in range(3, 13)}
    for number, (x, step) in enumerate(((4, 1), (6, -1), (8, 1), (10, -1), (12, 1))):
        kind = REST if number == 4 else random.choice((WHITELIST, IN_INVENTORY))
        allowed = f'Items:[{{Slot:{number}b,id:"minecraft:{kinds[number]}",count:1}}]'
        parts[x, 1, 4 + step] = f"{SORTER}:filter[facing={'south' if step > 0 else 'north'}]{{FilterType:{kind},{allowed}}}"
        parts[x, 1, 4 + 2 * step] = "barrel" if kind != IN_INVENTORY else f"barrel{{{allowed}}}"
    chests = [cell for cell, block in parts.items() if block.startswith("barrel")]
    for cell, block in parts.items():
        if cell[2] != 4:
            plot.block(*cell, plot.named(block) if cell in chests else block)
    for tick in moments(plot, 40, 10):
        cell = random.choice([*parts, *chests, *chests])
        _renew(plot, cell, tick, 20, parts[cell])
        plot.lift(1.5, 3.2, 4.5, tick + 21)


@machine("F10", "long chains while chunks come and go at random", (112, 5, 5), copies=STRAIGHT, group="flows", ticks=TICKS, loaded=False, works=lambda seen: seen["events"]["items"] > 14000)
def storm(plot):
    random = plot.random
    chunks = range(8, 112, 16)
    for x in chunks:
        plot.load(x, 2, 1)
    plot.fill(0, 0, 0, 111, 3, 4, "glass", 8)
    plot.fill(1, 1, 1, 110, 3, 3, "air", 8)
    plot.fill(1, 1, 2, 109, 1, 2, "hopper[facing=east]", 9)
    plot.block(110, 1, 2, "barrel", 9)
    for x in range(1, 110):
        if random.random() < 0.15:
            plot.block(x, 2, 2, f"barrel{{{contents(plot, random.sample(range(27), 8), 64)}}}", 10)
        elif random.random() < 0.1:
            plot.block(x, 1, 2, random.choice(("chest[facing=north]", "barrel", "dropper[facing=east]")), 10)
    for number in range(8):
        plot.summon("hopper_minecart", 3.5 + 13 * number, 1.2, 1.5, contents(plot, range(5), 64), motion=(random.choice((-0.4, 0.4)), 0, 0), tick=12)
        plot.summon("item", 8.5 + 13 * number, 3.0, 3.5, f"Item:{plot.item(count=random.randint(1, 64))}", tick=12)
    for half in HALVES:
        loaded = set(chunks)
        for tick in moments(plot, 60, 12, (half,)):
            x = random.choice(chunks)
            if x in loaded:
                plot.unload(x, 2, tick)
            else:
                plot.load(x, 2, tick)
            loaded ^= {x}
        for x in sorted(set(chunks) - loaded):
            plot.load(x, 2, half + TICKS - QUIET)


@machine("F11", "explosions beside chests", (13, 8, 13), copies=EVERYWHERE[::2], group="flows", ticks=TICKS, loses=True, works=lambda seen: seen["appeared"]["tnt"] > 60 and seen["appeared"]["item"] > 1700)
def explosions(plot):
    random = plot.random
    plot.fill(0, 0, 0, 12, 7, 12, "obsidian")
    plot.fill(1, 1, 1, 11, 6, 11, "air")
    spots = [(x, 1, z) for x in range(2, 12, 2) for z in range(2, 12, 2)]

    def full():
        box = plot.shulker({slot: plot.item(count=random.randint(1, 64)) for slot in range(3)}, slot=4)  # an explosion opens it
        return f"{random.choice(('chest', 'barrel', 'hopper[facing=down]', 'dropper'))}{{{contents(plot, range(4), 64, [box])}}}"

    for spot in spots:
        plot.block(*spot, full())
    for tick in moments(plot, 40, 30):
        for number in range(random.choice((1, 2, 2, 3))):
            plot.summon("tnt", 1.5 + random.randrange(11), 1.0, 1.5 + random.randrange(11), "fuse:20", tick=tick)
        for spot in random.sample(spots, 4):  # without new items nothing would be left after a few explosions
            plot.run(f"setblock {_text(plot.at(*spot))} {full()} keep", tick + 25, unsure=True)
        plot.run(f"execute as @e[type=item,limit=30,sort=nearest,{plot.within(0, 0, 0, 12, 7, 12)}] run data modify entity @s PickupDelay set value 0s", tick + 26, unsure=True)
        plot.lift(random.choice(spots)[0] + 0.5, 2.5, random.choice(spots)[2] + 0.5, tick + 27)


# hoppers never work at the same time in two areas, but these carts do: with threads two of them can reach into one inventory in the same moment
@machine("F17", "hopper minecarts that share linked chests far away", (10, 6, 8), copies=EVERYWHERE[:8], group="flows", ticks=TICKS, random=True,
         works=lambda seen: seen["events"]["items"] > 5000 and seen["entities"]["hopper_minecart"] == 8)
def shared(plot):
    random = plot.random
    shell(plot)
    chest = _linked(plot, "red")
    chests = []
    for x in range(1, 9, 2):
        for z, side, facing in ((2, 3, "south"), (5, 4, "north")):  # from the chest above into the cart, and through the hopper back into a chest
            plot.block(x, 1, z, f"hopper[facing={facing}]")
            plot.block(x, 2, z, "rail[shape=east_west]")
            chests += (x, 1, side), (x, 3, z)
            plot.summon("hopper_minecart", x + 0.5, 2.1, z + 0.5, contents(plot, range(2), 8))
    for cell in chests:
        plot.block(*cell, chest)
    for tick in moments(plot, 30, 15):
        _renew(plot, random.choice(chests), tick, 8, chest)
