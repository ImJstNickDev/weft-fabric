"""One numbered item in every kind of place that can have one, to test the counting itself (group F).

The list of the places comes from a program that looked at the fields of all classes of the game and of the mods: blocks,
entities, the files of a level, the components of items, and screens. If the counting does not know a place, the item in it is
missing. If it also counts a copy, such as the sample in a filter, there are two.

In the tables "@" stands for a numbered item, "@3" for one in slot 3, and "@<bow>" for one of that kind.
"""
import re

from . import EVERYWHERE, machine

GROUP = {"group": "holders", "ticks": 200}
ITEM = re.compile(r"@(?P<slot>\d+)?(?:<(?P<name>[a-z0-9_:]+)>)?")
SLOTS = (  # blocks with an ordinary list of items
    "oak_shelf", "brewing_stand", "chest", "trapped_chest", "copper_chest", "barrel", "shulker_box", "dispenser", "dropper", "furnace", "blast_furnace", "smoker",
    "hopper", "campfire[lit=false]", "chiseled_bookshelf[slot_0_occupied=true]", "crafter", "breakerplacer:breaker", "breakerplacer:placer", "auto_planter:planter",
    "auto_planter:planter_upgraded", "automaticsorter:filter", "automaticsorter:sorter_controller", "arcanelanterns:lantern_maker", "barteringstation:bartering_station",
    "easyanvils:minecraft/anvil", "easymagic:minecraft/enchanting_table", "echochest:echo_chest", "enchantinginfuser:enchanting_infuser",
    "enchantinginfuser:advanced_enchanting_infuser", "hoppergadgetry:duct", "sealife:fish_trap", "betterarcheology:archeology_table", "betterarcheology:villager_fossil",
    "farmersdelight:basket", "farmersdelight:oak_cabinet",
)
BACKPACK = ('{id:"travelersbackpack:standard",count:1,components:{"travelersbackpack:backpack_container":[{slot:0,item:@}],"travelersbackpack:tools_container":[{slot:0,item:@}],'
            '"travelersbackpack:upgrades":[{slot:0,item:{id:"travelersbackpack:crafting_upgrade",count:1,components:{"travelersbackpack:backpack_container":[{slot:0,item:@}]}}}]}}')
BLOCKS = {block: "Items:[@0]" for block in SLOTS} | {
    "jukebox[has_record=true]": "RecordItem:@",
    "lectern[has_book=true]": "Book:@",
    "decorated_pot": "item:@",
    "suspicious_sand": "item:@",
    "vault": "server_data:{items_to_eject:[@]}",
    "betterarcheology:suspicious_dirt": "item:@",
    "chiselsandbits:chiseled_printer": ",".join(f"{part}:{{slots:[{{index:0,stack:@}}]}}" for part in ("tool", "pattern", "result")),
    "farmersdelight:cooking_pot": "Inventory:{Items:[@0]}",
    "farmersdelight:cutting_board": "Inventory:{Items:[@0]}",
    "farmersdelight:skillet": "Inventory:{Items:[@0]},Skillet:@",
    "farmersdelight:stove[lit=false]": "Inventory:{Items:[@0]}",  # the fire would make it disappear
    "fastitemframes:item_frame[facing=up]": '"fastitemframes:item_frame":{Item:@}',
    "hoppergadgetry:grated_hopper": 'Items:[@0],"hoppergadgetry:filter":[@0]',
    "linkedchests:linked_chest": '"linkedchests:latch_item":@',
    "portablehole:temporary_hole": '"portablehole:source_state":{Name:"minecraft:barrel"},"portablehole:source_block_entity_tag":{Items:[@0]},"portablehole:lifetime_ticks":1000000',
    "travelersbackpack:standard": f"Backpack:{BACKPACK}",
    "villager-trading-station:trading_station": "Inputs:{Items:[@0]},Outputs:{Items:[@0]},Quotes:{Items:[@0]}",
}
RIDER = '{id:"minecraft:allay",equipment:{mainhand:@}}'
THINGS = {  # items with items in them
    "shulker_box": '"minecraft:container":[{slot:0,item:{id:"minecraft:shulker_box",count:1,components:{"minecraft:container":[{slot:0,item:@}]}}}]',
    "bundle": '"minecraft:bundle_contents":[@]',
    "crossbow": '"minecraft:charged_projectiles":[@<arrow>]',
    "donkey_spawn_egg": f'"minecraft:entity_data":{{id:"minecraft:donkey",ChestedHorse:1b,Items:[@1],Passengers:[{RIDER}]}}',
    "chest": '"minecraft:block_entity_data":{id:"minecraft:chest",Items:[@0]}',
    "stick": '"minecraft:custom_data":{kept:@}',
    "travelersbackpack:standard": BACKPACK[BACKPACK.index("components:{") + len("components:{"):-2],
    "farmersdelight:cooking_pot": '"farmersdelight:meal":@',
    "farmersdelight:skillet": '"farmersdelight:skillet_ingredient":@',
}
STILL = "NoGravity:1b,NoAI:1b,PersistenceRequired:1b,Invulnerable:1b,Silent:1b"
HANDS = "equipment:{mainhand:@,offhand:@,head:@,chest:@,legs:@,feet:@}"
ENTITIES = {
    "item": "Item:@",
    "travelersbackpack:backpack": f"Item:{BACKPACK}",
    "chest_minecart": f"Items:[@0],Passengers:[{RIDER}]",
    "hopper_minecart": "Enabled:0b,Items:[@0]",
    "hoppergadgetry:grated_hopper_minecart": 'Enabled:0b,Items:[@0],"hoppergadgetry:filter":[@0]',
    "oak_chest_boat": "Items:[@0]",
    "bamboo_chest_raft": "Items:[@0]",
    "donkey": "Tame:1b,ChestedHorse:1b,Items:[@1]",
    "mule": "Tame:1b,ChestedHorse:1b,Items:[@1]",
    "llama": "Tame:1b,ChestedHorse:1b,Strength:5,Items:[@1]",
    "horse": "Tame:1b,equipment:{saddle:@,body:@},ShoeItem:@<dopedhorses:iron_horse_shoes>",
    "wolf": "equipment:{body:@}",
    "fox": "equipment:{mainhand:@}",
    "copper_golem": "equipment:{mainhand:@}",
    "pillager": "Inventory:[@]",
    "piglin": "IsImmuneToZombification:1b,Inventory:[@]",
    "villager": "Inventory:[@]",
    "wandering_trader": "Inventory:[@]",
    "allay": "Inventory:[@]",
    "husk": HANDS,
    "armor_stand": HANDS,
    "mannequin": HANDS,
    "strawstatues:straw_statue": HANDS,
    "glow_item_frame": "Facing:1b,Item:@",
    "item_display": "item:@",
    "marker": "data:{kept:@}",
    "snowball": "Item:@",
    "small_fireball": "Item:@",
    "arrow": "pickup:1b,item:@",
    "trident": "pickup:1b,item:@",
    "firework_rocket": "FireworksItem:@,LifeTime:1000000,ShotAtAngle:1b",
    "ominous_item_spawner": "item:@,spawn_item_after_ticks:1000000L",
    "falling_block": 'Time:1,BlockState:{Name:"minecraft:barrel"},TileEntityData:{Items:[@0]}',
}
TRADER = "wandering_trader"
# on this server the anvil and the enchanting table are blocks of two mods that keep the items themselves, and the original ones do not open
SCREENS = {  # what a player puts into which slot of the screen
    "crafting_table": ("stone", 1),
    "grindstone": ("iron_sword", 0),
    "loom": ("white_banner", 0),
    "cartography_table": ("paper", 1),
    "smithing_table": ("netherite_upgrade_smithing_template", 0),
    "stonecutter": ("stone", 0),
    "beacon": ("emerald", 0),
    "experiencebottler:experience_bottler": ("glass_bottle", 0),
    "chiselsandbits:modification_table": ("stone", 0),
    TRADER: ("emerald", 0),
    None: ("stone", 1),  # the small crafting grid of the inventory
}


def filled(plot, data):
    """The data with a new numbered item for each "@"."""
    return ITEM.sub(lambda match: plot.item(match["name"] or "cobblestone", match["slot"]), data)


def short(name):
    return re.match("(?:[a-z0-9_-]+:)?([a-z0-9_/]+)", name)[1]


def cells(plot, columns):
    """Places with some air around each of them, on a floor of stone."""
    width, _, depth = plot.size
    plot.fill(0, 0, 0, width - 1, 0, depth - 1, "stone")
    for number in range(1000):
        yield 1 + 2 * (number % columns), 1 + 2 * (number // columns)


def found(table, more):
    """Whether the counting has seen as many items in each place of a table as there are."""
    expected = {short(name): data.count("@") for name, data in table.items()} | more
    return lambda seen: seen["holders"] == expected


# the item for the linked chest comes from a hopper, and goes into a file of the level
@machine("F12", "a numbered item in every kind of block", (17, 4, 15), copies=EVERYWHERE[::5], works=found(BLOCKS, {"saved_data": 1}), **GROUP)
def blocks(plot):
    places = cells(plot, 8)
    for (block, data), (x, z) in zip(BLOCKS.items(), places):
        plot.block(x, 1, z, f"{block}{{{filled(plot, data)}}}")
        if "linked_chest" in block:
            plot.block(x, 2, z, f"hopper[facing=down]{{{filled(plot, 'Items:[@0]')}}}", 2)


@machine("F13", "a numbered item in every kind of entity and in items", (17, 4, 13), copies=EVERYWHERE[::5],
         works=found(ENTITIES, {"barrel": sum(data.count("@") for data in THINGS.values()), "chest_minecart": 1, "allay": 2}), **GROUP)
def entities(plot):
    places = cells(plot, 8)
    for (kind, data), (x, z) in zip(ENTITIES.items(), places):
        plot.summon(kind, x + 0.5, 1.2, z + 0.5, f"{STILL},{filled(plot, data)}")
    inside = ",".join(f'{{Slot:{slot}b,id:"{name if ":" in name else "minecraft:" + name}",count:1,components:{{{filled(plot, data)}}}}}' for slot, (name, data) in enumerate(THINGS.items()))
    plot.block(*next((x, 1, z) for x, z in places), f"barrel{{Items:[{inside}]}}")


@machine("F14", "copies of numbered items, which must not count", (17, 4, 5), copies=EVERYWHERE[::5],
         works=lambda seen: seen["holders"] == {"barrel": 10, "nether_chest": 200, "firework_rocket": 1} and seen["entities"]["arrow"] == 1, **GROUP)
def copies(plot):
    places = cells(plot, 8)
    names = ("cobblestone", "cobblestone", "cobblestone", "bow", "trident")
    real = [plot.item(name, slot) for slot, name in enumerate(names)]
    sample, remembered, wanted, bow, trident = real
    arrow = plot.item("arrow")
    ghost = arrow.replace("components:{", 'components:{"minecraft:intangible_projectile":{},')
    rockets = plot.item("firework_rocket", 6, count=5)  # the one in the air has a copy of the whole stack, and four are left
    crossbow = f'{{Slot:5b,id:"minecraft:crossbow",count:1,components:{{"minecraft:charged_projectiles":[{arrow},{ghost},{ghost}]}}}}'
    backpack = '{{id:"travelersbackpack:standard",count:1,components:{{{}}}}}'
    memory = f'"travelersbackpack:slots":{{unsortables:[],memory:[{{index:3,item:{remembered},matchComponents:1b}}]}}'
    upgrade = f'"travelersbackpack:upgrades":[{{slot:0,item:{{id:"travelersbackpack:pickup_upgrade",count:1,components:{{"travelersbackpack:backpack_container":[{{slot:0,item:{wanted}}}]}}}}}}]'
    for (x, z), block in zip(places, (
            f"barrel{{Items:[{','.join([*real, crossbow, rockets.replace('count:5', 'count:4')])}]}}",
            f"itemcollectors:advanced_collector{{data:{{filterWhitelist:1b,filter0:{sample}}}}}",
            f"travelersbackpack:standard{{Backpack:{backpack.format(memory)}}}",
            f"travelersbackpack:standard{{Backpack:{backpack.format(upgrade)}}}",
            f"netherchested:nether_chest{{Items:[{plot.item(slot=0, count=200).replace('count:', 'Count:')}]}}")):  # a stack of 200
        plot.block(x, 1, z, block)
    for (x, z), (kind, data) in zip(places, (
            ("arrow", f"pickup:0b,item:{ghost},weapon:{bow}"),
            ("trident", f"pickup:0b,item:{trident}"),  # of a mob, which still has it in the hand
            ("firework_rocket", f"FireworksItem:{rockets},LifeTime:1000000,ShotAtAngle:1b"))):
        plot.summon(kind, x + 0.5, 1.5, z + 0.5, f"{STILL},{data}")


# the players of Carpet do not close their screens when the server stops, as real ones do, so after the restart those items are gone
@machine("F15", "a numbered item in every screen and every pocket of a player", (33, 5, 7), copies=EVERYWHERE[::10], loses=True,
         works=lambda seen: seen["holders"] == {"screen": len(SCREENS), "cursor": 1, "player": 7}, **GROUP)
def screens(plot):
    plot.fill(0, 0, 0, 32, 0, 6, "stone")
    for number, (block, (thing, slot)) in enumerate(SCREENS.items()):
        x = 1 + 2 * number
        name = plot.player(x + 0.5, 1.0, 1.5)
        plot.run(f"item replace entity {name} hotbar.0 with {plot.stack(thing)}", 2)
        if block == TRADER:
            plot.summon(TRADER, x + 0.5, 1.0, 3.5, STILL)
        elif block:
            plot.block(x, 2, 3, block)  # at the height of the eyes
        if block == "stonecutter":  # it is lower than the eyes
            plot.run(f"player {name} look at {' '.join(map(str, plot.point(x + 0.5, 2.3, 3.5)))}", 5)
        if block:
            plot.run(f"player {name} use once", 10)
        plot.run(f"weft-testkit put {name} {slot}", 20)
    name = plot.player(29.5, 1.0, 1.5)
    plot.run(f"item replace entity {name} hotbar.0 with {plot.stack()}", 2)
    plot.run(f"weft-testkit put {name} cursor", 20)
    name = plot.player(31.5, 1.0, 1.5)
    for place in ("hotbar.3", "inventory.3", "weapon.offhand", "armor.head", "enderchest.3"):
        plot.run(f"item replace entity {name} {place} with {plot.stack()}", 2)
    inside = f'"travelersbackpack:backpack_container":[{{slot:0,item:{plot.item()}}}]'
    plot.summon("item", 31.5, 1.2, 1.5, f"Item:{plot.item('travelersbackpack:standard', components=',' + inside)}", tick=2)
    plot.run(f"weft-testkit wear-backpack {name}", 15)


@machine("F16", "numbered items that are thrown", (5, 4, 5), copies=EVERYWHERE[::5], loses=True, works=lambda seen: seen["holders"] == {"eye_of_ender": 1, "ender_pearl": 1}, **GROUP)
def thrown(plot):
    plot.fill(0, 0, 0, 4, 0, 4, "stone")
    name = plot.player(2.5, 1.0, 2.5)
    last = GROUP["ticks"]
    plot.run(f"item replace entity {name} hotbar.0 with {plot.stack('ender_pearl')}", 2)
    plot.run(f"player {name} look up", last - 12)
    plot.run(f"player {name} use once", last - 10)
    plot.summon("eye_of_ender", 1.5, 2.5, 1.5, f"Item:{plot.item('ender_eye')}", tick=last - 10)
