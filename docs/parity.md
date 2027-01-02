# Parity with vanilla

The reference is **a normal Fabric server with the same mods and the same settings**, not "Minecraft without mods":
Lithium and Carpet are part of today's behaviour. The fork must produce the same events in the same order.
Anything random is compared exactly as well: the test gives every turn of the game its own random numbers, which depend on nothing
that happened before. With threads this still works, as long as the probe also seeds the generators that an area uses instead of the one
of the level. There is no test that compares random things by their distribution.

"Reference A" below is vanilla with Fabric API only, "reference B" is the full mod list on stock Fabric Loader.
Where A and B differ, B counts.

## What stays as it is on purpose

TNT, carpet and rail duplication, sand through the End portal, and string with StringDupersReturn are part of how
people play. They must keep working exactly as today. Only new ways to duplicate things are bugs.

## What we do not take from Paper, Moonrise or Weft

Weft is a fork of Paper, and most of these are on by default there. Each would change farms or contraptions.

1. Entity Activation Range: mobs further than 32 blocks away barely tick. One part of it we do take, because the owner decided it: `far-mobs`
   lets wild mobs of the Overworld sleep. It never touches villagers, golems, raiders, slimes, guardians or bees, and it can be switched off.
2. The limit of 100 TNT per tick.
3. The 8 tick hopper cooldown after a failed transfer, the single `setChanged`, muted comparator updates.
4. Piston fixes: placing air at once in `moveBlocks`, facing checks for queued events, protection of permanent blocks.
5. The placement check for tripwire hooks, early breaking of dust on trapdoors, the rail validity check.
6. The guard against falling blocks in the End portal.
7. Mob caps per player, spawner, portal and raid mobs that do not count, changed chunk shuffling, a spawn range limited by view distance.
8. At most 8 collisions per entity, no cramming damage for players.
9. Swallowing `StackOverflowError` during block updates.
10. Removing entities or block entities that throw an error.
11. Captured drops, block placements and tree growth.
12. Different sizes for XP orbs, a moved XP drop, arrows that age in flight.
13. The Eigencraft and Alternate Current redstone engines.
14. The goal flag for unknown behaviour.
15. Moonrise's ticket system: one level for loading and simulation, a 10 second delay, chunk work in the middle of a tick, empty worlds that never stop.
16. Random ticks of Moonrise and Weft (lava gets half its ticks).
17. Moonrise's order of entity searches and of saved entities.
18. The shrunk box for hard collisions.
19. A changed order of blocks in an explosion.
20. The release delay for bees, the 200 tick delay for stuck villagers, "closest" point of interest searches.
21. CraftBukkit's raid omen rule and the banner check.
22. Changed timers for patrols and wandering traders, a percentage roll for zombies, checks that only look at loaded chunks.
23. Protection of portal blocks, portal frames built as one batch, teleporting at the end of the tick.
24. One random generator shared by all entities.
25. Any fix with a Mojang bug number, unless it was asked for by name.

`tools/guards.py` fails the build if our code mentions names that only exist in those projects. `testkit.py mistakes`
makes these changes on purpose, one at a time, and checks that the machines below notice them.

Point 15 has two small exceptions. Whoever asks for a loaded chunk keeps it for one more tick. The fork does not have to ask
that often, so a chunk that nobody needs any more can leave one tick earlier. Nothing in it moves by then.

The other one: when something asks for a chunk that is not loaded, the server waits for the disk, and
vanilla lets go of the chunk one tick later if the tick has time left. A busy server therefore keeps it for minutes, and an
idle one loads it again for every question: a sorter whose pipes reached into such a chunk stopped stock Fabric for 200 ms
every few ticks. `asked-chunks` keeps a chunk that had to be loaded twice within 10 seconds until nobody has asked for 10
seconds. It is loaded no further than the question needs, so nothing in it ticks, and chunks that players, portals or
pearls load are let go as always.

## Checklist

Each line is an automatic test. They are recorded on stock Fabric and on the fork in the same job, so there are no
stored results that can go stale. `testkit.py machines` builds them, with the same numbers; `testkit/README.md` explains how.
A few lines have no machine of their own:

- A14: every run has two halves, and the second one goes on with the saved world of the first one. Its own machine has pistons
  on their way at that moment, the torch of A12 is burnt out and waits for its next try, and every other clock of the
  list is saved in the middle of its beat.
- D2 is seen by D8: its portals keep the chunks on the other side loaded.
- D7: cannot be seen, and cannot matter here. Everything that lets a chunk tick (players, `/forceload`, portals, pearls, the
  loader blocks of the mod) also keeps the dimension awake. Only the ticket of the dragon does not, and it is there only while
  players are near her.
- D9: the same machines, with a fork that uses threads as the second arm.

The groups E and F of the machines are not in this list. E are blocks of mods of the pack. F are streams of numbered items
in which something breaks at another moment every time; they look for new ways to double or lose an item. F12 to F16 are for
the counting itself: one item in every kind of place that can have one. F17 is for the one inventory that two areas could reach
at the same time: linked chests far apart share their items, and hopper minecarts tick with the entities. So do items that fall
into a hopper or a chute beside such a chest. They have no machine of their own, only a unit test of the question before their turn.

### Redstone, pistons, dupers

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| A1 | TNT duper | one primed TNT per cycle, block stays | count PrimedTnt and the TNT block after 10 cycles |
| A2 | Carpet duper, rail duper | one item per cycle, block stays | count the items that appear |
| A3 | End-portal sand or gravel duper | a block arrives in the End and the original continues | count blocks on both sides |
| A4 | String duper with StringDupersReturn | same string per break as today | item count |
| A5 | Tripwire-hook duper, dust on an opening trapdoor, a rail that falls while it is laid | same blocks and items as reference A | block states and item count |
| A6 | Headless piston on bedrock, also one that lost its head in an explosion; piston event with changed facing | block breaks as in A | block at the target after the event |
| A7 | Sticky piston with 1 to 2 tick pulse, and 0-tick pulse, at every moment of a tick | block is left behind as in A, or taken back if the power ends because a block lands | block position per tick |
| A8 | Quasi-connectivity and block-update detector | fires only after an update | piston state per tick |
| A9 | Location-dependent dust, 4 rotations at 5 positions each | same result per position as A | order of the neighbour updates |
| A10 | Repeater, comparator, observer and torch due in one tick | order: time, priority, sub-tick order | scheduled-tick log |
| A11 | Two pistons powered in one tick | block events first in, first out | block-event log |
| A12 | Torch burn-out | off after 8 changes in 60 ticks, retry after 160 | torch state per tick |
| A13 | Update suppressor, and a chain above the limit (2,000 here, 1,000,000 on a real server) | the updates end at the same block as today, and nothing catches the error earlier | order of the neighbour updates and final states |
| A14 | Repeater clock, burnt-out torch and moving pistons saved and reloaded in mid-cycle | resumes in the same order as B | scheduled-tick log after reload |
| A15 | Note block, sculk sensor and copper bulb, with a chunk border in between | the sensor answers after one tick per block of distance | scheduled-tick log |

### Item transport

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| B1 | Item sorter with 41+1+1+1+1 filter and a blocked output | retry every tick, transfer in the first tick with space | tick number of the transfer |
| B2 | Hopper clock and hopper chain, built in both orders | 8 ticks per item, 7 or 8 at the hand-over depending on tick order | period and cooldown per tick |
| B3 | Comparator on a chest above a hopper that has no space for its items | in every tick an update with the item removed, then with it restored | comparator output and setChanged log |
| B4 | Same on a furnace, a brewing stand and a double chest | A and B differ today | record both; the fork must equal B |
| B5 | Hopper minecart loading and unloading | same items per tick as A | item count per tick |
| B6 | Items on hoppers across x, z and y section borders, also at z = 0 and y = 0 | x, then z, then y, non-negative first (B differs at 0) | order of items in the barrels below |
| B7 | Two container minecarts under one hopper | equal chance | items in each cart, 7,680 in all copies |
| B8 | Double chest across a chunk border, with a hopper at each half | both halves used, the same one first | item count of each half |
| B9 | Dropper, dispenser and crafter lines | fire 4 ticks after power | scheduled-tick log |
| B10 | Items on the ground and in water | merge within 0.5 blocks at the same height if they fit into one stack, and get the time of the younger one; gone at age 6000 | entity count, age and position |
| B11 | Many XP orbs, and a furnace that gives 14,000 points when it breaks | merge by id % 40; same orb sizes for large drops | orb count and values |
| B12 | Items on locked hoppers whose chunk is saved and loaded again | the hopper picks them up in the same order | order of items in the barrel below |
| B13 | Hopper and double chest beside a chunk that is not loaded yet when theirs begins to tick | the chunk is loaded at once, both halves used | tick of the first item |
| B14 | Chest that is broken above a hopper, with a carpet on it | what was in it falls out before the carpet does | order of items in the barrel below |
| B15 | Copper golem that sorts a copper chest into three chests | the nearest chest first, and of two equally near ones the one that its chunk names first | its way, and the items in each chest |
| B16 | Hoppers above and below a furnace, a composter, a decorated pot, a bookshelf and a jukebox | 8 ticks per item, and a jukebox that plays locks its hoppers | comparator output and items below |

### Entities and farms

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| C1 | 150 TNT primed in one tick | all explode in the same tick | explosion tick list |
| C2 | TNT cannon with summoned, motionless TNT | every shot flies the same way and hits the wall at the same point | exact position in every tick |
| C3 | 30 cows in one block | all push each other; above 24, 6 damage with chance 1/4 | velocities and damage count |
| C4 | Boat and shulker stacks, a painting beside a shulker | same resting height as A; the painting falls down, because hard boxes that touch each other count | y after 100 ticks, number of paintings |
| C5 | Zombies 9, 37 and 55 blocks from the player that see a turtle egg in a hole | same time to fall in, however far away | position in every tick, tick in which the egg breaks |
| C6 | Iron farm | same golems per hour | count over many hours |
| C7 | Villager who gets stuck in his box again and again | finds work that appears beside him after 20 to 39 ticks, no extra 200 | has the job after 45 ticks |
| C8 | Raid: omen during and after the victory, a banner that changes hands, raiders beside a dark room | a raid that is over still takes omen; the banner is taken also without `mobGriefing`; raiders count for the cap only once they have left the raid | waves, effects, blocks that show whether the dark room is empty |
| C9 | Portal gold farm beside a dark room | same piglin rate, piglins fill the cap | piglins, and whether the dark room is empty |
| C10 | Spawner farm beside a dark hall | spawner mobs fill the cap; the last free places go to chunks in random order | whether the hall is empty, and where monsters appear |
| C11 | A capped player, a player alone, and two who share land of which one is capped | no spawns near the first; spawns near the second and on the shared land | dark rooms |
| C12 | Rooms without light 1, 3, 5, 6 and 7 chunks east of a player, the last one beside a chunk that is kept loaded, and two kept loaded 7 and 9 chunks west | spawns in the 2nd, 3rd, 4th and 6th: not within 24 blocks, not beyond the view distance unless kept loaded, not where only blocks tick, not beyond 128 blocks; where mobs stand still they appear all the same | dark rooms |
| C13 | Despawning | at once beyond 128, chance 1/800 beyond 32 after 600 ticks, never nearer | survival curve |
| C14 | Crops, cane, bamboo, kelp, saplings | with the same random numbers every plant grows at the same tick | block changes per tick |
| C15 | Lava beside flammable blocks, with a player near it | two fluid rolls per picked lava block | fires |
| C16 | Bee nest with a blocked front | bees leave in the first tick in which the front is free | release tick |
| C17 | Wandering trader, and a patrol while another player only watches | the trader's timer and chance are saved; the patrol timer never stops | visitors, and the saved level data |
| C18 | Arrow kept in the air for 1,500 ticks | still there | entity exists |
| C19 | Player in a hole with 24 cows | pushed like a mob, 6 damage with chance 1/4, and dies | health and tick of death |
| C20 | Two bees with pollen above wheat | goals without a control flag run side by side; each makes five plants grow | tick of each growth |
| C21 | Zombies that kill villagers, in normal difficulty | every second one comes back as a zombie, decided by one random bit | zombie villagers |
| C22 | 75 shulkers far away from every player | they fill the cap of the whole world | dark room near a player in the same dimension |
| C23 | Monster farm 60 blocks below its player, with `far-mobs` on | the same in every tick: height does not count | position in every tick |
| C24 | Mobs 40 blocks beside their player, with `far-mobs` on | a zombie falls when its trapdoor opens, water carries a husk away, a cow that is hurt wakes at once, a calf grows up in the same tick | blocks that show it |

### Chunks and threads

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| D1 | Player walks away from a clock | clock stops when the player's ticket goes, no 10 s tail | last tick of the clock |
| D2 | Portal chunk loader | about 300 ticks of ticking per passing entity | counter inside the chunk |
| D3 | Ender-pearl loader | as in B | counter inside the chunk |
| D4 | Border chunk that only ticks blocks | redstone and hoppers run, entities and random ticks do not | hopper count and minecart position |
| D5 | A clock, a hopper and a minecart 4, 5 and 6 chunks from a player | all move, only the clock and the hopper, nothing | counters in the chunks |
| D6 | Loader block of the chunkloaders mod | same ticking area and duration as B | counters in and around the area |
| D7 | Dimension without players or active tickets | entities and block entities stop after 300 ticks | counter |
| D8 | Item and falling block through a Nether portal | same exit tick and position as A | entity log on both sides |
| D9 | Every contraption above on 1, 2 and 8 threads, also on the border between two parallel areas | identical log inside the contraption | compare logs |
| D12 | Entity through a Nether portal that has no other side yet, bedrock in the way | the new portal replaces the bedrock | blocks on the other side |
| D13 | Villager who lives five chunks from a village, and somebody asks whether he stands in its structure | the question makes the village known to him, like in the game | his position and the answer |

### Two places at once

Every contraption above stands in one place, and all of them are compared one by one. What goes wrong *between* two places
that run at the same time stays hidden that way. So each of these machines stands in two places or more that are different
[areas](threads.md#words). Numbered items are on their way in nearly all of them, and none may be there twice or be missing at
the end.

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| P1 | Ender pearl brings a player with a full inventory who dies on arrival, or who has a chest open | everything he had lies there once; the chest closes in his next turn, and what he held with the mouse falls down | numbered items, number of deaths, chests that open |
| P2 | Hopper carts, chest carts and boats change the place while hoppers fill and empty them; pets, leashed animals and donkeys with chests | everybody arrives with all items and has one turn per tick; a leash breaks and leaves one lead; the pet follows | numbered items, leads, events per tick |
| P3 | Items, chest carts and donkeys through Nether portals in two places and back in the same tick; sand and items through two End portals | same exit tick and place as today, each block of sand is there twice | numbered items, sand on both sides |
| P4 | Linked chest under a hopper cart in one place, with hoppers and an open pouch of a player in the other one | all of them see the same items at any time | numbered items |
| P5 | Sorter that puts into a linked chest, and in another place a sorter and a hopper that empty it | same way for every item as today | numbered items, items per barrel |
| P6 | TNT, pistons and hands break full shulker boxes and chests in 16 places in the same tick while hoppers fill them | the contents come out once | numbered items |
| P7 | Arrows, tridents, fire, TNT and a wolf of a player who is far away kill mobs in two other places, also in the same tick | he gets the credit before the loot is decided, and each reward once | loot that depends on his score, score and items from two reward functions |
| P8 | Spikes that switch `doMobLoot` off for a moment, and mobs that die in another place | every mob there drops what it has; the rule is on at the end | item count |
| P9 | Players who wear a backpack die in two places in the same tick | the backpack stands where he died, the rest lies there once | numbered items |
| P10 | Two places meet, part, get unloaded and saved while carts and items move between them | nothing gets lost; `machines --crash` finds the same on the disk | numbered items |
| P11 | The turn of a player breaks off with an error while carts and hoppers go on in another place | only this turn ends, nobody else notices | numbered items, events per tick |
| P12 | Lightning in two places in the same tick; villagers who die far from their bed and their job; fox, allay and copper golem who carry something away | each rod gives its signal; bed and job are free for the next villager; the items stay with their carrier | signals, villagers with a job, numbered items |
