# Parity with vanilla

The reference is **a normal Fabric server with the same mods and the same settings**, not "Minecraft without mods":
Lithium and Carpet are part of today's behaviour. The fork must produce the same events in the same order.
Anything random is compared by distribution over many runs once threads are on; before that it is compared exactly.

"Reference A" below is vanilla with Fabric API only, "reference B" is the full mod list on stock Fabric Loader.
Where A and B differ, B counts.

## What stays as it is on purpose

TNT, carpet and rail duplication, sand through the End portal, and string with StringDupersReturn are part of how
people play. They must keep working exactly as today. Only new ways to duplicate things are bugs.

## What we do not take from Paper, Moonrise or Weft

Weft is a fork of Paper, and most of these are on by default there. Each would change farms or contraptions.

1. Entity Activation Range: mobs further than 32 blocks away barely tick.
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

`tools/guards.py` fails the build if our code mentions names that only exist in those projects.

Point 15 has one small exception. When something asks for a chunk that is not loaded, the server waits for the disk, and
vanilla lets go of the chunk one tick later if the tick has time left. A busy server therefore keeps it for minutes, and an
idle one loads it again for every question: a sorter whose pipes reached into such a chunk stopped stock Fabric for 200 ms
every few ticks. `asked-chunks` keeps a chunk that had to be loaded twice within 10 seconds until nobody has asked for 10
seconds. It is loaded no further than the question needs, so nothing in it ticks, and chunks that players, portals or
pearls load are let go as always.

## Checklist

Each line becomes an automatic test. They are recorded on stock Fabric and on the fork in the same job, so there are no
stored results that can go stale.

### Redstone, pistons, dupers

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| A1 | TNT duper | one primed TNT per cycle, block stays | count PrimedTnt and the TNT block after 100 cycles |
| A2 | Carpet duper, rail duper | one item per cycle, block stays | item count in the collecting chest |
| A3 | End-portal sand or gravel duper | a block arrives in the End and the original continues | count blocks on both sides |
| A4 | String duper with StringDupersReturn | same string per minute as today | item count, and mixin applied in the log |
| A5 | Tripwire-hook duper, dust on an opening trapdoor | same blocks and items as reference A | block states and item count |
| A6 | Headless piston on bedrock; piston event with changed facing | block breaks as in A | block at the target after the event |
| A7 | Sticky piston with 1 to 2 tick pulse, and 0-tick pulse | block is left behind as in A | block position per tick |
| A8 | Quasi-connectivity and block-update detector | fires only after an update | piston state per tick |
| A9 | Location-dependent dust, 4 rotations and 10 positions | same result per position as A | neighborChanged order in the log |
| A10 | Repeater, comparator, observer and torch due in one tick | order: time, priority, sub-tick order | scheduled-tick log |
| A11 | Two pistons powered in one tick | block events first in, first out | block-event log |
| A12 | Torch burn-out | off after 8 changes in 60 ticks, retry after 160 | torch state per tick |
| A13 | Update suppressor, and a chain above 1,000,000 | same error path as today; log line 'Too many chained neighbor updates' | server log and final states |
| A14 | Repeater clock saved and reloaded in mid-cycle | resumes in the same order as B | scheduled-tick log after reload |

### Item transport

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| B1 | Item sorter with 41+1+1+1+1 filter and a blocked output | retry every tick, transfer in the first tick with space | tick number of the transfer |
| B2 | Hopper clock and hopper chain, built in both orders | 8 ticks per item, 7 or 8 at the hand-over depending on tick order | period and cooldown per tick |
| B3 | Comparator on a chest above a full hopper | update with the item removed, then with it restored | comparator output and setChanged log |
| B4 | Same on a furnace, a brewing stand and a double chest | A and B differ today | record both; the fork must equal B |
| B5 | Hopper minecart loading and unloading | same items per tick as A | item count per tick |
| B6 | Items on hoppers across x, z and y section borders, also at z = 0 and y = 0 | x, then z, then y, non-negative first (B differs at 0) | order of items in the hopper |
| B7 | Two container minecarts on one hopper | equal chance | count over 10,000 pulls |
| B8 | Hopper facing an unloaded chunk; double chest across a chunk border | chunk is loaded, both halves used | chunk status and item count |
| B9 | Dropper, dispenser and crafter lines | fire 4 ticks after power | scheduled-tick log |
| B10 | Items on the ground and in water | merge within 0.5 blocks at the same height, gone at age 6000 | entity count, age and position |
| B11 | Many XP orbs | merge by id % 40; same orb sizes for large drops | orb count and values |

### Entities and farms

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| C1 | 150 TNT primed in one tick | all explode in the same tick | explosion tick list |
| C2 | TNT cannon with summoned, motionless TNT | same landing point every shot | projectile position to 1e-9 |
| C3 | 30 cows in one block | all push each other; above 24, 6 damage with chance 1/4 | velocities and damage count |
| C4 | Boat and shulker stacks | same resting height as A | y after 100 ticks |
| C5 | Mobs 10, 40 and 60 blocks from the player walking to a hole | same time to fall in | ticks until the fall |
| C6 | Iron farm | same golems per hour | count over many hours |
| C7 | Boxed villager without a reachable bed or job | searches again after 20 to 39 ticks, no extra 200 | AcquirePoi log |
| C8 | Raid farm, omen taken during and after a victory | as in A | omen level and wave count |
| C9 | Portal gold farm | same piglin rate, piglins count for the cap | spawn count and cap numbers |
| C10 | Spawner farm beside a dark-room farm | spawner mobs fill the cap | cap numbers |
| C11 | Two players, one of them capped | spawning goes on near the other | spawn count per player |
| C12 | Spawn circle, tested with simulation distance 10 | up to 128 blocks, none in chunks that only tick blocks | log of spawn positions |
| C13 | Despawning | at once beyond 128, chance 1/800 beyond 32 after 600 ticks | survival curve |
| C14 | Crops, cane, bamboo, kelp, saplings | same distribution of growth times | 10,000 plants, distribution test |
| C15 | Lava beside flammable blocks | two fluid rolls per picked lava block | fires per 100,000 ticks |
| C16 | Bee farm at night and with a blocked front | bees leave in the first possible tick | release tick |
| C17 | Wandering-trader timer over a restart | value is kept | saved level data |
| C18 | Arrow kept in the air for 1,500 ticks | still there | entity exists |

### Chunks and threads

| # | Contraption | Vanilla result | How to observe |
|---|---|---|---|
| D1 | Player walks away from a clock | clock stops when the player's ticket goes, no 10 s tail | last tick of the clock |
| D2 | Portal chunk loader | about 300 ticks of ticking per passing entity | counter inside the chunk |
| D3 | Ender-pearl loader | as in B | counter inside the chunk |
| D4 | Border chunk that only ticks blocks | redstone and hoppers run, entities and random ticks do not | hopper count and minecart position |
| D5 | Loading-only ticket | chunk is loaded, nothing ticks | counter inside the chunk |
| D6 | Loader block of the chunkloaders mod | same ticking area and duration as B | counters in and around the area |
| D7 | Dimension without players or active tickets | entities and block entities stop after 300 ticks | counter |
| D8 | Item and falling block through a Nether portal | same exit tick and position as A | entity log on both sides |
| D9 | Every contraption above on 1, 2 and 8 threads, also on the border between two parallel areas | identical log inside the contraption | compare logs |
