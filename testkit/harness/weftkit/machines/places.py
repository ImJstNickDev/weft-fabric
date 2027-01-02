"""Machines that stand in two places at once (group P).

Later a server will run places that are far from each other at the same time, and items get lost or doubled where two of them
meet. So each of these machines has two parts or more with no loaded land between them. Something goes from one part to the
other, or both use the same thing. Numbered items are on their way all the time, and it happens again and again at other moments.

One rule for everybody who writes such a machine: within one tick it must not matter which of two places is first. So
- whatever arrives in a place meets nobody there in the same tick, except hoppers. Their turn comes after all entities.
- two things from different places never arrive at the same point in the same tick.
- whoever is carried away had his turn before, see `_first`.
"""
from ..plot import turned
from . import EVERYWHERE, machine
from .edges import _portal, owner
from .flows import FEW, QUIET, TICKS, contents, moments
from .mods import COLOURS, REST, SORTER, WHITELIST

GROUP = "places"
TWICE = FEW[::3]  # in a chunk and on the corner of four. More is too slow, because there are so many players
NETHER, END = "minecraft:the_nether", "minecraft:the_end"
TAME = "PersistenceRequired:1b,Tame:1b"
KEPT = "PersistenceRequired:1b,NoAI:1b"
ALL_FALLS = "drop_chances:{mainhand:2.0f,body:2.0f}"  # what it wears is dropped for sure when it dies


def _id(plot, number):
    """A unique id for an entity that somebody else has to know."""
    return f"[I;{0x77656674},{plot.number},{number},1]"


def _room(place, floor="stone"):
    """A box of glass. Its floor is one block above the lowest layer, so there is space for something below."""
    x, y, z = place.size
    place.fill(0, 0, 0, x - 1, y - 1, z - 1, "glass")
    place.fill(1, 1, 1, x - 2, 1, z - 2, floor)
    place.fill(1, 2, 1, x - 2, y - 2, z - 2, "air")


def _hoppers(place, x, z, x2, z2):
    """A part of the floor where everything that lies on it ends up in barrels."""
    place.fill(x, 0, z, x2, 0, z2, "barrel")
    place.fill(x, 1, z, x2, 1, z2, "hopper[facing=down]")


def _first(place, tick=1):
    """Somebody who was in this place before everybody else, without a body.

    A server with threads gives some turns, like the one of a pearl, to one entity after the other while no place works. In each
    place they wait for those who were there earlier. With him in front no pearl comes before the turn of the one it brings.
    """
    place.summon("armor_stand", 0.5, 0.5, 0.5, "Marker:1b,NoGravity:1b,Invisible:1b", tick=tick)


def _pearl(place, thrower, x, y, z, tick, motion=(0, -1.5, 0)):
    """An ender pearl that breaks in its first turn, at the end of this tick, and brings the thrower to this point. Any entity can be one."""
    place.summon("ender_pearl", x, y, z, f"Owner:{thrower}", motion=motion, tick=tick)


def _drop(place, x, y, z, tick, count=1, name="cobblestone", components=""):
    place.summon("item", x, y, z, f"Item:{place.item(name, components=components, count=count)}", tick=tick)


# the pearl kills whoever has only 4 points of health. A chest in which somebody looks stays open until the next turn of that player
@machine("P1", "ender pearl for a player who dies or has a chest open", (7, 6, 7), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["events"]["blockEvent"] >= 10 and seen["there appeared"]["ender_pearl"] == 13 and seen["there items"]["cobblestone"] > 1000)
def pearl_for_a_player(plot):
    random = plot.random
    there = plot.apart(plot.size, plot.turns)
    _room(plot)
    _room(there)
    _first(there)
    _hoppers(there, 1, 1, 5, 5)
    plot.block(3, 1, 5, "barrel")
    plot.block(3, 2, 5, "hopper[facing=down]")
    plot.block(3, 3, 5, f"chest[facing=north]{{{contents(plot, range(27), 16)}}}")
    name = plot.player(3.5, 2.0, 3.5)
    for number, start in enumerate(range(10, TICKS - QUIET, 110)):
        if number:  # he comes back as the first one in an empty room
            plot.run(f"tp @e[type=item,{plot.within(1, 2, 1, 5, 4, 5)}] {' '.join(map(str, there.at(2, 3, 2)))}", start - 1, unsure=True)
            plot.run(plot.players[name], start)
        for _ in range(random.choice((36, 36, 20, 5))):
            _drop(plot, 3.5, 2.2, 3.5, start + 5, random.randint(1, 64))
        dies = number % 3 != 2
        plot.run(f"attribute {name} minecraft:max_health base set {4 if dies else 20}", start + 5)
        arrives = start + 70 + random.randrange(8)
        if number % 2 or not dies:
            plot.run(f"player {name} use once", arrives - 4)
            plot.run(f"weft-testkit click {name} {random.randrange(27)} 0 PICKUP", arrives - 2)
        for _ in range(3):
            _drop(there, 3.5, 2.2, 3.5, arrives, random.randint(1, 64))
        _pearl(there, owner(name), 3.5, 2.5, 3.5, arrives)
        if not dies:
            plot.death(name, arrives + random.randint(2, 12))


def _station(place, x, z, source=None, tick=1):
    """A rail between two containers. The cart on it gets an item from above every 8 ticks, and a hopper takes one from below."""
    place.block(x, 0, z, "barrel", tick)
    place.block(x, 1, z, "hopper[facing=down]", tick)
    place.block(x, 2, z, "rail[shape=east_west]", tick)
    if source:
        place.block(x, 3, z, "barrel", tick)
        place.block(x, 4, z, "hopper[facing=down]", tick)
        place.block(x, 5, z, f"barrel{{{source}}}", tick)


@machine("P2", "carts and boats that go to another place while hoppers empty them", (13, 6, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["events"]["items"] > 500 and seen["there events"]["items"] > 500 and seen["appeared"]["ender_pearl"] > 50 and seen["there appeared"]["ender_pearl"] > 50)
def travelling_carts(plot):
    random = plot.random
    sides = plot, plot.apart(plot.size, plot.turns + 1)
    for side in sides:
        _first(side)
        side.fill(0, 0, 0, 12, 5, 4, "stone")
        for x in (1, 3):
            _station(side, x, 2, contents(side, range(27), 16))
        side.fill(5, 3, 2, 5, 4, 2, "air")
        _station(side, 5, 2)
        _station(side, 7, 2)
        side.fill(9, 2, 1, 11, 4, 3, "air")
        side.block(10, 1, 2, "hopper[facing=down]")
        side.block(10, 0, 2, "barrel")
    rider = f'Passengers:[{{id:"minecraft:donkey",{TAME},NoAI:1b,ChestedHorse:1b,{contents(plot, range(1, 5), 64)}}}]'
    vehicles = (("hopper_minecart", 1, ""), ("hopper_minecart", 3, ""), ("hopper_minecart", 5, ""),
                ("chest_minecart", 7, contents(plot, range(27), 16)), ("oak_chest_boat", 10, f"{rider},{contents(plot, range(27), 16)}"))
    for number, (kind, x, data) in enumerate(vehicles):
        where = number % 2
        sides[where].summon(kind, x + 0.5, 2.1, 2.5, ",".join(filter(None, (f"UUID:{_id(plot, number)}", data))), tick=5)
        for tick in moments(plot, 40 + number, 45):
            where = 1 - where
            if x == 5:  # this one finds its items on the rail
                for _ in range(3):
                    _drop(sides[where], x + 0.5, 2.3, 2.5, tick - random.randrange(2), random.randint(1, 4))
            _pearl(sides[where], _id(plot, number), x + 0.5, 2.3, 2.5, tick)


@machine("P2", "pets, leashed animals and donkeys that go to another place", (13, 6, 7), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["appeared"]["wolf"] == 11 and seen["there ground"]["stick"] + seen["there items"]["stick"] == 11 and not seen["ground"]["stick"]
         and seen["ground"]["lead"] + seen["items"]["lead"] == 3 * 11)
def travelling_animals(plot):
    random = plot.random
    there = plot.apart(plot.size, plot.turns + 1)
    for side in (plot, there):
        _room(side)
        _hoppers(side, 7, 1, 11, 5)
    stand = _id(plot, 0)
    there.summon("armor_stand", 3.5, 2.0, 3.5, f"UUID:{stand}")
    for number, start in enumerate(range(20, TICKS - QUIET, 130)):
        donkey, cow = _id(plot, 2 * number + 1), _id(plot, 2 * number + 2)
        plot.summon("donkey", 9.5, 2.2, 1.9, f"UUID:{donkey},{TAME},ChestedHorse:1b,{contents(plot, range(1, 5), 64)}", tick=start)
        plot.summon("oak_chest_boat", 9.5, 2.1, 4.7, f"leash:{{UUID:{donkey}}},{contents(plot, range(9), 16)}", tick=start)
        plot.summon("sheep", 6.0, 2.0, 1.7, f"leash:{{UUID:{donkey}}},PersistenceRequired:1b", tick=start)
        plot.summon("cow", 6.0, 2.0, 5.3, f"UUID:{cow},leash:{{UUID:{stand}}},PersistenceRequired:1b", tick=start)
        # the wolf goes by itself, in a turn of its own
        plot.summon("wolf", 2.5, 2.0, 3.5, f"Owner:{stand},{ALL_FALLS},equipment:{{mainhand:{plot.item('stick')},body:{plot.item('wolf_armor')}}}", tick=start)
        leaves = start + 20 + random.randrange(16)
        _pearl(there, donkey, 9.5, 2.4, 1.9, leaves)
        _pearl(there, cow, 9.5, 2.3, 4.5, leaves + random.randrange(3))
        for side in (plot, there):
            for kind in ("donkey", "oak_chest_boat", "sheep", "cow", "wolf"):
                side.kill(kind, leaves + random.randint(8, 60))


@machine("P3", "items, carts and donkeys through portals in two places in the same tick", (11, 7, 11), copies=TWICE, group=GROUP, ticks=TICKS, areas=3,
         works=lambda seen: seen["appeared"]["chest_minecart"] == 2 * 23 and seen["appeared"]["item"] > 23 * 12 and seen["there appeared"]["chest_minecart"] == 3 * 2 * 23)
def portals(plot):
    random = plot.random
    places = [plot, plot.apart(plot.size, plot.turns + 1)]
    for place in tuple(places):
        x, y, z = place.at(5, 1, 5)
        places.append(plot.beside(NETHER, (x // 8 - 5, y - 1, z // 8 - 5), (11, 7, 11)))
    for place in places:
        _room(place)
        place.fill(1, 1, 1, 9, 1, 9, "air")
        place.block(2, 0, 2, "hopper[facing=west]")
        place.block(1, 0, 2, "barrel")
        place.block(8, 0, 2, "hopper[facing=east]")
        place.block(9, 0, 2, "barrel")
        _portal(place, 5, 5, 1)
    for start in range(20, TICKS - QUIET, 60):
        start += random.randrange(8)
        for place in places:
            for _ in range(6):
                _drop(place, 5.5, 1.5, 5.5, start, random.randint(1, 64))
            place.summon("chest_minecart", 5.5, 1.2, 5.5, contents(plot, range(3), 64), tick=start)
            place.summon("donkey", 5.5, 1.2, 5.5, f"{TAME},NoAI:1b,ChestedHorse:1b,{contents(plot, range(1, 5), 64)}", tick=start)
            # whoever has arrived leaves the portal
            place.lift(2.5, 1.5, 2.5, start + 2)
            place.lift(8.5, 1.2, 2.5, start + 2, "chest_minecart")
            place.lift(2.5, 1.2, 8.5, start + 2, "donkey")
            place.kill("chest_minecart", start + random.randint(30, 50))
            place.kill("donkey", start + random.randint(5, 50))


# as in A3, each block of sand that touches portal and ground in the same tick is there twice afterwards
@machine("P3", "sand and items through two End portals", (4, 5, 3), copies=EVERYWHERE[:1], group=GROUP, ticks=TICKS, areas=3,
         works=lambda seen: seen["blocks"]["sand"] == 1 and seen["appeared"]["falling_block"] == 14 and seen["there appeared"]["falling_block"] == 3 * 14
         and seen["there ground"]["sand"] + seen["there blocks"]["sand"] == 2 * 14 + 1)
def end_portals(plot):
    gates = plot, plot.apart(plot.size, plot.turns)
    end = plot.beside(END, (94, 45, -6), (13, 30, 13))
    end.fill(0, 3, 4, 2, 3, 8, "stone")
    for gate in gates:
        gate.fill(0, 0, 0, 3, 0, 2, "stone")
        gate.block(1, 1, 1, "end_portal")
    for start in range(20, TICKS - QUIET, 20):
        wait = plot.random.randrange(8)
        for number, gate in enumerate(gates):  # both arrive at the same point, so not in the same tick
            tick = start + 3 * number
            if start % 100 == 20:
                gate.block(0, 1, 1, "air", tick - 1, unsure=True)
                gate.summon("falling_block", 0.6, 2.9, 1.5, 'BlockState:{Name:"minecraft:sand"},Time:1', motion=(0, -1, 0), tick=tick)
            else:
                for _ in range(3):
                    _drop(gate, 1.5, 1.7, 1.5, tick + wait, plot.random.randint(1, 64))
    for tick in range(35, TICKS - QUIET, 20):
        end.lift(1.5, 4.2, 6.5, tick)


def _channel(plot, kind):
    """A linked chest. All chests and pouches with these colours have the same items."""
    number = plot.number
    return f'"linkedchests:dye_channel":{{colors:["{COLOURS[number % 16]}","{COLOURS[number // 16 % 16]}","{kind}"]}}'


def _linked(channel):
    return f"linkedchests:linked_chest[facing=south]{{{channel}}}"


def _jams(place, x, y, z, every):
    """Now and then a hopper beside this place stops for a few ticks, so it works at other moments than the others."""
    for tick in moments(place, 30, every):
        place.pulse(x, y, z, tick, length=place.random.randint(1, 7), unsure=True)


@machine("P4", "linked chest between a hopper cart, hoppers and an open pouch", (11, 7, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["items"]["cobblestone"] > 200 and seen["there items"]["cobblestone"] > 200 and seen["entities"]["hopper_minecart"] == 1)
def linked_chest(plot):
    random = plot.random
    there = plot.apart(plot.size, plot.turns + 1)
    one, two = _channel(plot, "pink"), _channel(plot, "lime")
    for side in (plot, there):
        side.fill(0, 0, 0, 10, 6, 4, "stone")
    # here a cart takes from the first channel, and a hopper fills the second one
    _station(plot, 2, 2)
    plot.block(2, 3, 2, _linked(one))
    plot.summon("hopper_minecart", 2.5, 2.1, 2.5, tick=5)
    plot.block(6, 2, 2, _linked(two))
    plot.block(6, 3, 2, "hopper[facing=down]")
    plot.block(6, 4, 2, f"barrel{{{contents(plot, range(27), 16)}}}")
    _jams(plot, 7, 3, 2, 40)
    # there three hoppers fill the first channel and one empties it, another one empties the second channel
    there.block(2, 2, 2, _linked(one))
    there.block(2, 1, 2, "hopper[facing=down]")
    there.block(2, 0, 2, "barrel")
    for x, z, facing in ((1, 2, "east"), (3, 2, "west"), (2, 1, "south")):
        there.block(x, 2, z, f"hopper[facing={facing}]")
        there.block(x, 3, z, f"barrel{{{contents(there, range(27), 16)}}}")
    _jams(there, 2, 1, 1, 40)
    there.block(5, 2, 2, _linked(two))
    there.block(5, 1, 2, "hopper[facing=down]")
    there.block(5, 0, 2, "barrel")
    _jams(there, 5, 1, 1, 40)
    # and a player takes stacks out of the first channel and puts them back at another place
    there.fill(7, 2, 1, 9, 4, 3, "air")
    name = there.player(8.5, 2.0, 2.5)
    _drop(there, 8.5, 2.2, 2.5, 5, name="linkedchests:linked_pouch", components=f",{one}")
    there.run(f"player {name} use once", 10)
    for tick in moments(plot, 40, 8):
        there.run(f"weft-testkit click {name} {random.randrange(27)} 0 PICKUP", tick)


def _sorter(place, x, root, outlets):
    """A sorter with its first container at x, 2, 4 and a pipe to the east. Outlets: (item, None for everything else; the container)."""
    place.block(x, 2, 4, root)
    place.block(x + 1, 2, 4, f'{SORTER}:sorter_controller[facing=west]{{Items:[{{Slot:0b,id:"{SORTER}:sorter_amplifier",count:40}}]}}')
    place.fill(x + 2, 2, 4, x + 1 + 2 * len(outlets), 2, 4, f"{SORTER}:pipe")
    for number, (item, container) in enumerate(outlets):
        step = 1 if number % 2 else -1
        allowed = f'FilterType:{WHITELIST},Items:[{{Slot:0b,id:"minecraft:{item}",count:1}}]' if item else f"FilterType:{REST}"
        place.block(x + 3 + 2 * number, 2, 4 + step, f"{SORTER}:filter[facing={'south' if step > 0 else 'north'}]{{{allowed}}}")
        place.block(x + 3 + 2 * number, 2, 4 + 2 * step, container)


@machine("P5", "sorters in two places that share linked chests", (12, 5, 9), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["items"]["iron_ingot"] > 100 and seen["there items"]["sand"] + seen["there items"]["dirt"] > 100)
def sorters(plot):
    random = plot.random
    there = plot.apart(plot.size, plot.turns + 1)
    one, two = _channel(plot, "cyan"), _channel(plot, "gray")
    for side in (plot, there):
        side.fill(0, 0, 0, 11, 4, 8, "glass")
    # three hoppers fill the first channel, and the sorter here brings what it does not keep into the second one
    _sorter(plot, 1, _linked(one), (("iron_ingot", "barrel"), ("gold_ingot", "barrel"), ("cobblestone", "barrel"), (None, _linked(two))))
    for y, z, facing in ((3, 4, "down"), (2, 3, "south"), (2, 5, "north")):
        mixed = ",".join(plot.item(random.choice(("iron_ingot", "gold_ingot", "cobblestone", "dirt", "sand")), slot, count=random.randint(1, 64)) for slot in range(27))
        plot.block(1, y, z, f"hopper[facing={facing}]")
        plot.block(1, y + 1, z, f"barrel{{Items:[{mixed}]}}")
    _jams(plot, 0, 2, 3, 30)
    # there a hopper empties the first channel and a second sorter the other one
    there.block(1, 2, 1, _linked(one))
    there.block(1, 1, 1, "hopper[facing=down]")
    there.block(1, 0, 1, "barrel")
    _jams(there, 0, 1, 1, 30)
    _sorter(there, 1, _linked(two), (("dirt", "barrel"), (None, "barrel")))


SHAFT = 17


@machine("P6", "shulker boxes and chests that break in 16 places in the same tick", (9, 20, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=16,
         works=lambda seen: seen["appeared"]["tnt"] == 10 and seen["there appeared"]["tnt"] == 15 * 10 and seen["there events"]["items"] > 15 * 1000)
def breaking(plot):
    random = plot.random
    places = [plot, *(plot.apart(plot.size, plot.turns + number) for number in range(1, 16))]
    for place in places:
        place.fill(0, 0, 0, 8, 6, 4, "obsidian")
        place.fill(1, 7, 1, 7, 19, 3, "glass")
        for x in (2, 6):
            # what lies around falls down this shaft into the barrel from which it came, so it is far away when something explodes
            place.fill(x, 7, 2, x, SHAFT, 2, "air")
            place.block(x, 6, 2, "hopper[facing=down]")
            place.block(x, 5, 2, f"barrel{{{contents(place, range(20), 32)}}}")
            place.fill(x, 1, 2, x, 4, 2, "air")
            place.block(x, 3, 1, "air")
        place.block(1, 3, 2, "air")
        place.block(3, 3, 2, f"dispenser[facing=west]{{Items:[{','.join(_box(place, slot) for slot in range(9))}]}}")
    for number, bang in enumerate(range(70, TICKS - QUIET, 140)):
        bang += random.randrange(8)
        for place in places:
            for x in (2, 6):
                for y, block in ((1, "barrel"), (2, "hopper[facing=down]"), (4, "hopper[facing=down]")):
                    _again(place, x, y, 2, block, bang - 60)
            _again(place, 1, 3, 2, "piston[facing=east]", bang - 60)
            _again(place, 6, 3, 2, f"{random.choice(('chest', 'barrel', 'trapped_chest'))}{{{contents(place, range(3), 64)}}}", bang - 60)
            place.pulse(4, 3, 2, bang - random.randint(40, 55))
            box, chest = (number + places.index(place)) % 2, bang + random.randint(1, 30)
            place.lift(random.choice((2.5, 6.5)), SHAFT + 0.5, 2.5, bang)
            # in every place something explodes in this tick. The small TNT only breaks the box
            if box:
                place.summon("tnt", 2.5, 3.0, 1.5, "fuse:1,explosion_power:1.2f", tick=bang)
                place.smash(6, 3, 2, chest)
            else:
                place.summon("tnt", 6.5, 3.0, 1.5, "fuse:1", tick=bang)
                place.pulse(0, 3, 2, chest)


def _again(place, x, y, z, state, tick):
    """Puts a block there if the last explosion has broken it."""
    place.run(f"setblock {' '.join(map(str, place.at(x, y, z)))} {turned(state, place.turns)} keep", tick, unsure=True)


def _box(plot, slot):
    """A full shulker box. It has no number itself, because it loses that when it is placed."""
    inside = ",".join(f"{{slot:{place},item:{plot.item(count=plot.random.randint(1, 64))}}}" for place in plot.random.sample(range(27), 6))
    return f'{{Slot:{slot}b,id:"minecraft:shulker_box",count:1,components:{{"minecraft:container":[{inside}]}}}}'


def _reward(function, *kinds):
    """An advancement for killing one of these mobs. The function takes it back, so it comes every time."""
    victim = {"condition": "minecraft:entity_properties", "entity": "this", "predicate": {"type": [f"minecraft:{kind}" for kind in kinds]}}
    return {"criteria": {"kill": {"trigger": "minecraft:player_killed_entity", "conditions": {"entity": [victim]}}}, "rewards": {"function": f"weft:{function}"}}


REWARD = "loot give @s loot weft:reward", "scoreboard players add @s weft_kills 1"
CREDIT = {
    "weft/advancement/plain.json": _reward("plain", "cow"),
    "weft/advancement/rich.json": _reward("rich", "pig", "skeleton"),
    "weft/function/plain.mcfunction": "\n".join(("advancement revoke @s only weft:plain", *REWARD)),
    # the victim drops as many diamonds as the score says, 1 to 4
    "weft/function/rich.mcfunction": "\n".join((
        "advancement revoke @s only weft:rich", *REWARD, "scoreboard players add @s weft_loot 1",
        "execute if score @s weft_loot matches 5.. run scoreboard players set @s weft_loot 1")),
    "weft/loot_table/reward.json": {"pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:emerald"}]}]},
    "weft/loot_table/rich.json": {"type": "minecraft:entity", "pools": [{
        "rolls": {"type": "minecraft:score", "target": {"type": "minecraft:context", "target": "attacking_player"}, "score": "weft_loot"},
        "entries": [{"type": "minecraft:item", "name": "minecraft:diamond"}]}]},
}


@machine("P7", "arrows, tridents, fire, TNT and a wolf whose owner is far away", (15, 6, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=3, pack=CREDIT,
         works=lambda seen: seen["ground"]["emerald"] == 123 and seen["there items"]["diamond"] + seen["there ground"]["diamond"] == 250)
def far_owner(plot):
    random = plot.random
    there, elsewhere = plot.apart(plot.size, plot.turns + 1), plot.apart((5, 6, 5), plot.turns + 2)
    plot.fill(0, 0, 0, 6, 4, 4, "glass")
    plot.fill(1, 1, 1, 5, 3, 3, "air")
    name = plot.player(3.5, 1.0, 2.5)
    thrower = owner(name)
    for score in ("weft_kills", "weft_loot"):
        plot.run(f"scoreboard objectives add {score} dummy", unsure=True)  # once for all copies
        plot.run(f"scoreboard players set {name} {score} 0", 2)
    for place, pits in ((there, (1, 3, 5, 13)), (elsewhere, (2,))):
        x, y, z = place.size
        place.fill(0, 0, 0, x - 1, y - 1, z - 1, "obsidian")
        for x in pits:
            place.fill(x, 2, 2, x, 4, 2, "air")
            _hoppers(place, x, 2, x, 2)
    there.fill(7, 2, 1, 11, 4, 3, "air")
    _hoppers(there, 7, 1, 11, 3)
    there.block(8, 2, 2, "oak_fence")
    there.summon("wolf", 9.5, 2.0, 2.5, f"Owner:{thrower},PersistenceRequired:1b,leash:[I;{','.join(map(str, there.at(8, 2, 2)))}]", tick=5)

    def victim(place, x, health, tick, kind="pig", loot="weft:rich"):
        # the chance is exactly 1: it only drops what it holds if a player killed it
        held = f"drop_chances:{{mainhand:1.0f}},equipment:{{mainhand:{place.item('stick')}}}"
        place.summon(kind, x + 0.5, 2.0, 2.5, f'{KEPT},Health:{health}f,DeathLootTable:"{loot}",{held}', tick=tick)

    def arrow(place, x, tick, more):
        place.summon("arrow", x + 0.5, 4.5, 2.5, f"Owner:{thrower},{more}", motion=(0, -1.5, 0), tick=tick)

    for start in range(20, TICKS - QUIET, 60):
        kills = [start + 5 + random.randrange(8) for _ in range(4)]
        for x, health in ((1, 1), (3, 1), (5, 3), (13, 1)):
            victim(there, x, health, start)
        arrow(there, 1, kills[0], "damage:5.0d")
        there.summon("trident", 3.5, 4.5, 2.5, f"Owner:{thrower}", motion=(0, -1.5, 0), tick=kills[1])
        arrow(there, 5, kills[2], "damage:0.1d,Fire:200s")
        there.summon("tnt", 13.5, 3.5, 2.5, f"owner:{thrower},fuse:1,explosion_power:1.2f", tick=kills[3])
        # in the same tick he gets another reward for a kill in a third place
        victim(elsewhere, 2, 1, start, "cow", "minecraft:empty")
        arrow(elsewhere, 2, kills[0], "damage:5.0d")
    for start in range(30, TICKS - QUIET, 180):
        victim(there, 10, 1, start, "skeleton")
    plot.run(f"execute if score {name} weft_kills matches 123", TICKS - 20)
    plot.run(f"player {name} dropStack all", TICKS - 20)


@machine("P8", "spikes in one place and a mob farm in another", (7, 12, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["appeared"]["pig"] == 360 and not seen["entities"]["pig"] and not seen["ground"]["porkchop"] and seen["there items"]["stick"] + seen["there ground"]["stick"] == 360)
def spikes_and_farm(plot):
    there = plot.apart(plot.size, plot.turns + 1)
    for side in (plot, there):
        side.fill(0, 0, 0, 6, 11, 4, "glass")
        for x in (1, 3, 5):
            side.fill(x, 2, 2, x, 10, 2, "air")
            _hoppers(side, x, 2, x, 2)
    for x, kind in ((1, "golden"), (3, "stone"), (5, "golden")):
        plot.block(x, 1, 2, "stone")
        plot.block(x, 2, 2, f"spikyspikes:{kind}_spike[facing=up]")
    # in nearly every tick of these times somebody dies in both places
    for start in range(40, TICKS - QUIET, 350):
        for tick in range(start, start + 90):
            x = 1.5 + 2 * (tick % 3)
            plot.summon("pig", x, 3.5, 2.5, "PersistenceRequired:1b,Health:1f", tick=tick)
            there.summon("pig", x, 9.0, 2.5, f"PersistenceRequired:1b,Health:1f,{ALL_FALLS},equipment:{{mainhand:{there.item('stick')}}}", tick=tick)
    plot.run("scoreboard objectives add weft_rule dummy", unsure=True)  # once for all copies
    plot.run("execute store result score weft weft_rule run gamerule doMobLoot", TICKS - 20)
    plot.run("execute if score weft weft_rule matches 1", TICKS - 20)


@machine("P9", "players with a backpack who die in two places in the same tick", (11, 7, 7), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["appeared"]["arrow"] == 10 and seen["there appeared"]["arrow"] == 10 and seen["appeared"]["backpack"] >= 9 and seen["there items"]["cobblestone"] > 500)
def backpacks(plot):
    random = plot.random
    sides = plot, plot.apart(plot.size, plot.turns + 1)
    names = []
    for side in sides:
        _room(side)
        _hoppers(side, 1, 1, 9, 5)
        names.append(side.player(5.5, 2.0, 3.5))
    for number, start in enumerate(range(10, TICKS - QUIET, 150)):
        dies = start + 80 + random.randrange(20)
        for side, name in zip(sides, names):
            side.lift(random.choice((1.5, 9.5)), 2.5, 3.5, start - 1)  # away from here, because his hands have to be empty
            if number:
                side.smash(5, 2, 3, start - 20)  # the backpack of last time
                side.run(plot.players[name], start)
            inside = ",".join(f"{{slot:{slot},item:{side.item(count=random.randint(1, 64))}}}" for slot in random.sample(range(27), 6))
            _drop(side, 5.5, 2.2, 3.5, start + 4, name="travelersbackpack:standard", components=f',"travelersbackpack:backpack_container":[{inside}]')
            side.run(f"weft-testkit wear-backpack {name}", start + 10)
            for _ in range(random.randint(3, 12)):
                _drop(side, 5.5, 2.2, 3.5, start + 12, random.randint(1, 64))
            side.summon("arrow", 5.5, 4.8, 3.5, "damage:100.0d", motion=(0, -1.5, 0), tick=dies)


BRIDGE, FURTHER = ((300, 500), (800, 1350)), 768  # a chunk stays as long as something loaded is less than 14 chunks away
RAILS = FURTHER - 90
GONE, BACK = 600, 680


def _keep(place, x, z, x2, z2, tick, word="add"):
    """Loads this part of the land from now on, or lets it go ("remove")."""
    (x, _, z), (x2, _, z2) = place.at(x, 0, z), place.at(x2, 0, z2)
    place.run(f"forceload {word} {x} {z} {x2} {z2}", tick)


# the second cart sometimes bounces off the first one and rolls back, on stock Fabric too
@machine("P10", "places that meet, part and are unloaded while items flow", (13, 6, 5), copies=TWICE, group=GROUP, ticks=TICKS, loaded=False, areas=(2, 1, 2, 1, 2),
         works=lambda seen: seen["events"]["items"] > 300 and seen["there events"]["items"] > 300 and seen["there entities"]["chest_minecart"] >= 1)
def meeting(plot):
    random = plot.random
    there = plot.beside(plot.dimension, tuple(map(min, plot.at(FURTHER, 0, 0), plot.at(FURTHER + 12, 0, 4))), plot.size, plot.turns)
    there.random = random
    sides = plot, there
    for side in sides:
        _keep(side, -1, -1, 13, 5, 1)
        _first(side, 60)
        side.fill(0, 0, 0, 12, 5, 4, "stone", 60)
        for x in (4, 6, 8):
            _station(side, x, 2, contents(side, range(27), 16), 60)
    # the land between them comes and goes, with a railway at the end. Two carts are on their way when it is unloaded
    for meets, parts in BRIDGE:
        _keep(plot, 29, 2, FURTHER - 17, 2, meets)
        _keep(plot, 29, 2, FURTHER - 17, 2, parts, "remove")
    for x in range(29, FURTHER, 16):
        plot.visits.append((plot.dimension, *plot.at(x, 0, 2)[::2]))
    built = BRIDGE[0][0] + 60
    plot.fill(RAILS, 1, 2, FURTHER + 2, 1, 2, "stone", built)
    plot.fill(FURTHER, 2, 2, FURTHER + 2, 4, 2, "air", built)
    for x in range(RAILS, FURTHER, 6):
        plot.block(x, 1, 2, "redstone_block", built)
        plot.block(x, 2, 2, "powered_rail[shape=east_west]", built)
        plot.fill(x + 1, 2, 2, x + 5, 2, 2, "rail[shape=east_west]", built)
    # without power they are a brake. Otherwise the second cart bounces off the first one and rolls all the way back
    there.fill(0, 2, 2, 2, 2, 2, "powered_rail[shape=east_west]", built)
    there.fill(1, 1, 2, 2, 1, 2, "hopper[facing=down]", built)
    there.fill(1, 0, 2, 2, 0, 2, "barrel", built)
    for start in (built + 5, BRIDGE[0][1] - 20):
        plot.summon("chest_minecart", RAILS + 0.5, 2.1, 2.5, contents(plot, range(27), 16), motion=(0.3, 0, 0), tick=start)
    # one of them is unloaded and comes back
    _keep(there, -1, -1, 13, 5, GONE, "remove")
    _keep(there, -1, -1, 13, 5, BACK)
    for tick in (GONE - 5, BRIDGE[1][0] + random.randrange(300)):
        plot.run("save-all", tick)
    often = [tick for bridge in BRIDGE for tick in bridge] + [GONE]
    for number, x in enumerate((4, 6, 8)):
        where = number % 2
        sides[where].summon("hopper_minecart", x + 0.5, 2.1, 2.5, f"UUID:{_id(plot, number)}", tick=65)
        for tick in sorted({*moments(plot, 100 + number, 45), *(tick + random.randrange(-1, 4) for tick in often)}):
            if not GONE < tick < BACK + 20:
                where = 1 - where
                _pearl(sides[where], _id(plot, number), x + 0.5, 2.3, 2.5, tick)


@machine("P11", "a player whose turn breaks off in the middle while others work", (13, 6, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["events"]["items"] > 500 and seen["there events"]["items"] > 500 and seen["entities"]["player"] == 1)
def stumbling(plot):
    random = plot.random
    there = plot.apart(plot.size, plot.turns + 1)
    for side in (plot, there):
        side.fill(0, 0, 0, 12, 5, 4, "glass")
        for x in (1, 3):
            _station(side, x, 2, contents(side, range(27), 16))
            side.summon("hopper_minecart", x + 0.5, 2.1, 2.5, tick=5)
        for x in (5, 9):
            side.fill(x, 2, 1, x + 2, 4, 3, "air")
        _hoppers(side, 9, 1, 11, 3)
        for tick in moments(side, 30, 6):
            _drop(side, 9.5 + random.randrange(3), 4.5, 1.5 + random.randrange(3), tick, random.randint(1, 8))
    name = plot.player(5.5, 2.0, 2.5, facing="east")
    plot.run(f"player {name} dropStack interval 7", 20)
    for tick in moments(plot, 30, 10):
        _drop(plot, 5.5, 2.2, 2.5, tick, random.randint(1, 64))
        plot.run(f"weft-testkit stumble {name}", tick + random.randrange(7))


# where the rods are it rains, so the weather can also send a bolt of its own. That happens about once per player in such a time
@machine("P12", "lightning in two places in the same tick", (17, 9, 7), copies=TWICE, group=GROUP, ticks=TICKS, areas=2,
         works=lambda seen: seen["appeared"]["lightning_bolt"] >= 80 and seen["there appeared"]["lightning_bolt"] >= 80 and seen["items"]["cobblestone"] > 0)
def storm(plot):
    random = plot.random
    sides = plot, plot.apart(plot.size, plot.turns + 1)
    plot.run("weather thunder 1000000")
    for side in sides:
        side.fill(0, 0, 0, 16, 3, 6, "stone")
        low, high = zip(*(sorted(pair) for pair in zip(side.at(0, 0, 0), side.at(8, 8, 6))))
        side.run(f"fillbiome {' '.join(map(str, low))} {' '.join(map(str, high))} plains")
        for x in (2, 5):  # a rod makes the dropper below give one item away
            side.block(x, 0, 3, "barrel")
            side.block(x, 1, 3, "hopper[facing=down]")
            side.block(x, 2, 3, f"dropper[facing=down]{{{contents(side, range(9), 64)}}}")
            side.block(x, 4, 3, "lightning_rod[facing=up]")
        side.fill(12, 4, 1, 16, 8, 5, "glass")
        side.fill(13, 4, 2, 15, 7, 4, "air")
        side.player(14.5, 4.0, 3.5)
    tick = 20
    while tick < TICKS - QUIET:
        for side in sides:
            side.summon("lightning_bolt", random.choice((2.5, 5.5)), 5.0, 3.5, tick=tick)
        tick += random.randint(9, 20)


JOB = 'nbt={VillagerData:{profession:"minecraft:farmer"},Brain:{memories:{"minecraft:home":{}}}}'


@machine("P12", "villagers who die far from their job and their bed", (9, 10, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=3,
         works=lambda seen: seen["appeared"]["villager"] == 8 and not seen["there entities"]["villager"] and seen["there appeared"]["villager"] == 4)
def emigrants(plot):
    random = plot.random
    _room(plot)
    plot.block(6, 2, 1, "red_bed[part=foot,facing=east]")
    plot.block(7, 2, 1, "red_bed[part=head,facing=east]")
    plot.block(7, 2, 3, "composter")
    there = plot.apart(plot.size, plot.turns)
    x, y, z = plot.at(4, 0, 2)
    graves = there, plot.beside(NETHER, (x // 8 - 4, y, z // 8 - 2), (9, 10, 5))
    for grave in graves:
        _room(grave)
        _first(grave)
    # one after the other takes the job and the bed, leaves and dies in a fall. If he kept them the next one would get nothing
    for number, start in enumerate(range(10, TICKS - QUIET, 175)):
        villager = _id(plot, number)
        plot.summon("villager", 2.5, 2.0, 2.5, f"UUID:{villager},PersistenceRequired:1b,Health:1f", tick=start)
        leaves = start + 145 + random.randrange(8)
        plot.run(f"execute if entity @e[type=villager,{plot.within(1, 1, 1, 7, 8, 3)},{JOB}]", leaves - 1)
        _pearl(graves[number % 2], villager, 1.5, 8.0, 2.5, leaves, motion=(-1.5, 0, 0))


# who was brought here has his turns alone for a while, as every pearl has, and then it is free who of them comes first
@machine("P12", "fox, allay and copper golem who carry things to another place", (15, 7, 9), copies=TWICE, group=GROUP, ticks=TICKS, areas=2, is_ordered=False,
         works=lambda seen: seen["appeared"]["ender_pearl"] > 30 and seen["there appeared"]["ender_pearl"] > 30 and seen["items"]["cobblestone"] > 300 and seen["there items"]["cobblestone"] > 300)
def carriers(plot):
    random = plot.random
    sides = plot, plot.apart(plot.size, plot.turns + 1)
    # the allay needs a turn alone while his note block is far away, so he has to be in front of everybody
    people = ("allay", f"equipment:{{mainhand:{plot.item('stick')}}}"), ("fox", "CanPickUpLoot:1b"), ("copper_golem", "")
    for number, (kind, data) in enumerate(people):
        sides[number % 2].summon(kind, 4.5 + number, 2.0, 4.5, ",".join(filter(None, (f"UUID:{_id(plot, number)},PersistenceRequired:1b", data))))
        if not number:
            for side in sides:
                _first(side)
    for side in sides:
        _room(side)
        side.block(1, 2, 1, f"copper_chest[facing=south]{{{contents(side, range(18), 64)}}}")
        side.block(1, 2, 7, "chest[facing=north]")
        side.block(7, 1, 4, "note_block")
        for tick in moments(side, 40, 60):  # the allay who hears it brings his things to this note block for the next 30 seconds
            side.pulse(7, 0, 4, tick)
        for tick in moments(side, 20, 40):
            _drop(side, 7.5 + random.randrange(6), 2.2, 1.5 + random.randrange(7), tick, random.randint(1, 4), "stick")
    for number in range(len(people)):
        where = number % 2
        for tick in moments(plot, 60 + number, 40):
            where = 1 - where
            _pearl(sides[where], _id(plot, number), 4.5 + number, 2.4, 3.5, tick)


# an item that touches a hopper or falls into a chute sets it to work in its own turn, and the chest below is the same one in all places.
# In one tick the same falls everywhere, so the chest looks the same whoever was first
@machine("P13", "items that fall into one linked chest in four places in the same tick", (7, 8, 5), copies=TWICE, group=GROUP, ticks=TICKS, areas=4, is_ordered=False,
         works=lambda seen: seen["appeared"]["item"] > 30 and seen["there appeared"]["item"] > 90 and seen["items"]["cobblestone"] > 20)
def funnels(plot):
    random = plot.random
    places = [plot, *(plot.apart(plot.size, plot.turns + number) for number in range(1, 4))]
    chest = _linked(_channel(plot, "orange"))
    for place in places:
        place.fill(0, 0, 0, 6, 7, 4, "glass")
        for x, funnel in ((1, "hopper"), (3, "hoppergadgetry:chute"), (5, "hoppergadgetry:grated_hopper")):
            place.fill(x, 3, 2, x, 6, 2, "air")
            place.block(x, 2, 2, f"{funnel}[facing=down]")
            place.block(x, 1, 2, chest)
            place.block(x, 0, 2, "hopper[facing=east]")
            place.block(x + 1, 0, 2, "barrel")
    for tick in moments(plot, 20, 30):  # few and single ones, because each number needs its own slots
        x = random.choice((1, 3, 3, 3, 5))
        item = plot.item(count=len(places)).replace(f"count:{len(places)},", "count:1,", 1)
        for place in places:
            place.summon("item", x + 0.5, 5.0, 2.5, "Item:" + item, tick=tick)


# a zombie villager that is being made has no place yet, so it asks for the biome at 0, 0, 0. On easy there would be none
@machine("P14", "villagers who become zombies while another place is at 0, 0 and an operator watches the tick times", (21, 4, 5), copies=TWICE[:1], group="spawning", areas=2,
         works=lambda seen: seen["appeared"]["zombie_villager"] > 5 and not seen["entities"]["villager"])
def infection(plot):
    zero = plot.beside("minecraft:overworld", (-12, 96, -12), (3, 3, 3))
    zero.fill(0, 0, 0, 2, 0, 2, "stone")
    plot.fill(0, 0, 0, 20, 3, 4, "stone")
    operator = plot.player(10.5, 4.0, 2.5, mode="creative")
    plot.run(f"weft-testkit watch-ticks {operator}", 2)
    plot.run(f"execute as {operator} run log tps", 2)
    for number, x in enumerate(range(1, 20, 2)):
        plot.fill(x, 1, 1, x, 2, 3, "air")
        plot.summon("zombie", x + 0.5, 1.0, 1.5, "PersistenceRequired:1b,IsBaby:0b,CanPickUpLoot:0b", tick=5)
        for tick in range(10 + 37 * number, 1000, 400):
            # the one before is dead by now, or stands here as a zombie that nobody attacks
            plot.summon("villager", x + 0.5, 1.0, 3.5, KEPT, tick=tick)


HUNTERS = (
    ("skeleton", 'equipment:{mainhand:{id:"minecraft:bow"}}'),
    ("zombie", "IsBaby:0b"),
    ("pillager", 'equipment:{mainhand:{id:"minecraft:crossbow"}}'),
    ("creeper", ""),
    ("piglin", 'IsBaby:0b,IsImmuneToZombification:1b,CannotHunt:1b,equipment:{mainhand:{id:"minecraft:golden_sword"}}'),
    ("zombified_piglin", "IsBaby:0b"),
)


# whoever aims at a player keeps him as his target for a moment after he was carried away, and looks for a way to him over there
@machine("P15", "mobs that aim at a player who is carried to another place again and again", (15, 6, 9), copies=TWICE[:1], group=GROUP, areas=2,
         works=lambda seen: seen["appeared"]["arrow"] > 10 and seen["there appeared"]["arrow"] > 10)
def carried(plot):
    random = plot.random
    sides = plot, plot.apart(plot.size, plot.turns + 1)
    name = plot.player(7.5, 1.0, 4.5)
    for effect in ("resistance", "regeneration"):
        plot.run(f"effect give {name} {effect} infinite 3", 2)
    plot.run(f"attribute {name} minecraft:knockback_resistance base set 1", 2)  # he stands still, so nobody sees whether his turn was before
    for side in sides:
        side.fill(0, 0, 0, 14, 5, 8, "stone")
        side.fill(1, 1, 1, 13, 4, 7, "air")
        for number, (kind, more) in enumerate(HUNTERS):
            still = 'PersistenceRequired:1b,attributes:[{id:"minecraft:movement_speed",base:0.0d},{id:"minecraft:knockback_resistance",base:1.0d}]'
            side.summon(kind, (1.5, 13.5)[number % 2], 1.0, 1.5 + number // 2 * 3, ",".join(filter(None, (still, more))), tick=5)
    for number, tick in enumerate(range(60, 1100, 60)):
        tick += random.randint(-15, 15)
        before, after = sides[number % 2], sides[(number + 1) % 2]
        x, y, z = after.point(7.5, 1.0, 4.5)
        plot.run(f"tp {name} {x} {y} {z}", tick)
        before.run(f"damage @e[type=zombified_piglin,{before.within(1, 1, 1, 13, 4, 7)},limit=1] 1 player_attack by {name}", tick + random.randint(-2, 2), unsure=True)
