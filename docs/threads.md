# Areas on several threads

How the area engine works, and the rules that its code has to keep. It is off by default. `-Dweftfabric.areas=true` alone only
finds out what the engine would meet on a server ([watch mode](#watch-mode)), and a [form](#forms) lets areas run side by side.
Helper threads that only read are something else, see [architecture](architecture.md#helper-threads).

## Words

| Word | Meaning |
|---|---|
| turn | what one entity with its passengers, or one chunk, does in one go |
| cell | 4x4 chunks |
| land | the cells with at least one chunk that is completely loaded, also if nothing ticks in it: a turn can write into every such chunk |
| area | cells of land that touch each other, corners included |
| place | the smallest cell of an area; whatever needs an order of areas uses it |
| fork | the server thread hands one loop of a level to the area threads and waits until they are done |
| at rest | no area runs |
| alone turn | a turn that the server thread runs while the areas are at rest |
| round | areas run side by side until each one is done |
| stop | in the middle of a round all stand, each before his next turn, for alone turns or for a late call |
| note | a change to a table of the whole level; the area keeps it, the server thread applies it at rest |
| late call | a call in the middle of a turn that turns out to need the server thread |
| exit | a place in the game where such a call is made |
| net | a place where a turn could change something on foreign land. Nothing should ever get there |

## What runs on several threads

Vanilla's tick stays as it is, in its order and on the server thread. Two loops of a level are forked:

1. natural spawning and random ticks (`ServerChunkCache.tickChunks`),
2. entities with their passengers (`EntityTickList.forEach` in `ServerLevel.tick`).

A few more loops only read, so they are cut into pieces for the area threads while everything is at rest (`Slices`): in whose
area each entity and each chunk is before a fork, which entities have news for those who see them, and which mobs count for the
charges of the Nether. A piece changes nothing but what belongs to its own entities, and the results are put together in the
order of the game.

Everything else runs at rest: functions of data packs, scheduled block and fluid ticks, block events (pistons), block
entities (hoppers), the tracker, connections and players, loading and saving. So redstone and item transport between
blocks never run beside anything else, and nobody has to make them safe.

Between two areas lie at least 64 blocks without land. If everybody is in one base there is one area, and the tick is
the one of today.

### Spawning and random ticks

The game goes through two lists of chunks, first to let mobs spawn and then for random ticks, and does nothing between them. So
both are one fork: an area lets mobs spawn in all its chunks and then ticks its blocks, both in the order of the game.

- **Numbers of mobs.** An area sees those of the start of the tick and its own new mobs: in the whole level, around each player
  and the charges that keep some mobs of the Nether apart. At the end the level gets the additions in the order of the areas. If
  chunks of two areas are within 128 blocks of the same player, which takes a chunk that something else keeps loaded, a few mobs
  more than his cap may come in one tick. A charge works at any distance, so an area sees a new one of another area only in the
  next tick.
- **Random numbers.** Each chunk gets a seed for each of its two turns, so they do not depend on who was faster. `spawn-attempts`
  looks ahead in the same numbers.
- **Lightning** searches far around for a target. In a thunderstorm the first number of the seed tells whether it will come, and
  then the turn runs alone.
- **A structure block** of an operator can change everything up to 48 blocks around it. If it gets power in a turn, it works in
  a late call.

## Rules

1. **Vanilla order inside an area.** Its entities run in the order of the level's list, its chunks in the order of the
   shuffled list. Between areas the order in time may differ, and with it random numbers and entity numbers.
2. **A question before the turn, not a wait in the middle of it.** What may reach the rest of the server is asked before
   the first instruction: a player takes part, a portal, a teleport, a player's kill, an owner far away. Such a turn is an
   alone turn. A thread that reads, waits and then writes an old value back is how other servers doubled items.
3. **A late call is the exception**, for a short written list. The turn stands, all others stand before their next turn,
   the server thread makes exactly this call in the name of the turn, the turn goes on. Whoever stands holds no lock and
   no open item transaction, and nobody may touch his land meanwhile.
   **What no question knows**, and what is not on that list, happens in the same way, but then the others stand until this turn
   is over, and a new round starts. So from there on it is an alone turn. A skeleton whose target was just teleported looks for a
   way to him and asks for a chunk of another area; a mod may run a command or teleport somebody. The log names each kind of
   entity once, and `/weft areas` counts these calls.
4. **The tables of the level are frozen while areas run.** Adding and removing entities, block events, scheduled ticks,
   tickets and the like are notes. What its turns can ask for again, the area sees at once. The server thread applies the
   notes in the order of the places, so the result does not depend on who was faster. See [tables](#tables-of-a-level).
5. **Who owns a place is decided in one spot**, and only at rest. New land that comes while a turn waits for a chunk belongs to
   the area of that turn. If it touches another area, which also happens when a player there needs the chunk, it belongs to nobody
   and the round is over: the turns that wait come to their ends one after the other, and then the areas are cut again.
6. **No foreign code under a lock**, and no lock inside another one.
7. **The guard records, raises the stop flag, and never throws.** An exception between "take" and "put" is how a
   dispenser leaves a shulker box in the world and in its slot.
8. **Unknown means alone.** A hook of a mod that nobody has read on a common method: the whole server runs on one thread.
   An entity of an unknown class: its whole area runs as alone turns. After an update of a mod its hooks are unknown again.
9. **Inside an area nothing depends on time.** Who runs a part may, and how far the other areas are at a stop. What reaches from
   one area into another waits for a moment that does not depend on time either, see below. So with the same seeds a loop ends in
   the same world with one thread and with four, unless land comes or goes in the middle of it, or a turn asks for
   a chunk or an entity of another area that changes or goes in this very tick.

### Who runs what, and when

A round should take as long as its dearest area or, if that is more, as the turns of all areas divided by the number of threads.

- An area that begins with alone turns has them before the round. Players are often the first in the list.
- The area that took longest in the last ticks starts first, so that nobody waits for it at the end. After a change of the land
  the new areas begin with the times of the old ones.
- An area that comes to an alone turn makes room for another one. A thread that finds no other area asks for a stop, and there the
  server thread does the alone turns of all areas that wait for one, in the order of their places. If a turn stands in the middle
  because of a late call, they come with the next stop.
- An alone turn that changes somebody in another area, or a chest that areas share, does not come with a stop. It waits until no
  other area can go on: they are done, or wait for the same. A pearl brings its thrower, and it must not depend on the speed of the
  threads whether he has had his turn by then. These turns are marked in the table below. Most of them belong to entities that are
  new in the world, so in the game they come late in the loop too.
- If the land has changed, the round ends with the next such stop, and the areas are cut again.

## Tables of a level

Many tables belong to the whole level or to the whole game, and several areas want to change them at the same moment. What
keeps each of them whole depends on who reads it while areas run:

| How | What | Why |
|---|---|---|
| **Frozen**: an area looks into its own changes first and then into the table, which nobody changes | who has turns (`TickingEntities`), all entities (`AllEntities`), the sections that they are in (`SectionTable`, `SectionIds`), who sees whom (`TrackerTable`) | Turns ask for them all the time, and farms depend on the order in which a search finds something. So it is the order of the game, with the changes of the area in it. Who comes or goes in another area is seen when all stand |
| **Only a note** | block events, new block entities, chunks with scheduled ticks, chunks to send and to save (`WorkLists`); tickets, tasks for the server, light, waypoints | They are work for later in the tick. No turn looks at them, and a late call finds them all done |
| **For several threads** | UUIDs, mobs that walk, players who wait for an advancement, scores, teams, statistics, infested blocks, the shapes of fluids, sculk sensors (`SharedTables`, `NavigatingMobs`, `ListenerTable`) | One access is one step, and either the entry belongs to one entity or everybody would write the same |
| **A lock** around one operation | points of interest, saved data, numbers of maps, numbers of entity data, boxes of hopper carts, the parts of a translated text, and one table each of Puzzles Lib, Permanent Sponges and Chisels & Bits | Several steps belong together, and nothing inside calls out |
| **Filled before the first fork** | slots of containers, usual attributes, names and data of items and blocks (`FirstQuestions`) | The game works them out at the first question, and a second thread could find them half done |

- Most tables are another object in the same field, put there in the [final code](architecture.md#changes-of-the-final-code). So
  a hook of a mod on `EntityTickList.add` and the like runs when the change is made, when all stand.
- A mob looks for beds and workplaces 48 blocks around, so also where nothing is loaded. A search is collected inside the lock,
  in its order, and what the caller asks about each place, for example whether a path leads there, is asked outside. If somebody
  else was faster, the next place is tried.
- The border of the world is among the saved data, and every step of a mob asks for it. Areas look it up once.

If a mod that touches one of these tables comes, goes or is updated, the numbers in the classes `Tables…Shared` have to be counted
again, or the feature stays off. They are right for all mods of the real server, and they need Lithium.

## Questions before a turn

`Questions` asks before the first instruction of a turn, for the vehicle and everybody who rides on it. "Outside" means on
the land of another area, on no land, or in another level. A turn is alone if one of these is true. Those with "last" in the
second column wait until no other area can go on.

| Reason | | When |
|---|---|---|
| `PLAYER` |  | a player takes part in it |
| `PORTAL` |  | it stands in a portal |
| `PORTAL_AHEAD` |  | a falling block, a projectile or a crystal has a portal on its way: these move first and ask the portal afterwards |
| `FAST` | last | it moves more than 30 blocks |
| `PEARL` | last | an ender pearl that will hit something. Its first turn counts as well |
| `PEARL_LIST` |  | an ender pearl that has to be written down with its thrower while he is outside |
| `PARTNER_OUTSIDE` | last | somebody that it writes to or comes to is outside: the owner of a projectile, a cloud, TNT or a pet, whoever holds its leash, the centre of its raid |
| `DYING` |  | something can hurt it now, and a player would get the kill |
| `KILLING` |  | it can kill somebody for a player |
| `CLASS` | last | a cart with a command block, lightning, the dragon, or a class that nobody has read |
| `FUNCTION_ITEM` | last | an item that it wears, or that it was shot with, calls a function of a data pack |
| `TELEPORTED` |  | somebody else has brought it here from far away, and the block that it stood on there is outside. A mob also remembers its way and where it wanted to go, so its turns are alone for three minutes |
| `FAR_SEARCH` |  | it searches or reads a block far away: a cartographer about to get new offers, a dolphin with a fish, an allay whose note block is outside, a villager at night whose bed is outside, a bee whose flower is on the land of another area, a vex that was called there |
| `LINKED_CHEST` | last | a cart with a hopper at a chest of the mod Linked Chests, or an item that may touch a hopper or a chute that leads into one: it sets the hopper to work in its own turn |
| `NO_LAND` |  | nothing is loaded where it is. It is last if another one with "last" came before it, because that one may have carried it away |

The constants of `Reason` name the code of the game that makes each one necessary. A question must not change the game: it
loads no chunk and does not keep one loaded, draws no random number, and fills no cache whose content depends on the moment.

## What each area has for itself

These things exist once in a level or once in the game, and a turn finds them as the one before has left them. `Here` has them
for each area. Code of the game and of mods uses them as always: it gets those of the area for which its thread works, in a
late call too, and without an area those of the game.

| What | How |
|---|---|
| `Level.random` | The field holds a `LevelRandom`, which asks on each call who wants a number. No code of the game or of a mod casts the field, keeps its value or saves it. Whoever needs its state asks `LevelRandom.current`. Each turn starts with a seed of its own, and after a fork the level goes on where the last turn has stopped |
| `Level.randValue` | part of the random numbers of the turn |
| `Level.neighborUpdater` | a queue for each area, with the limit of the level. A late call in the middle of a chain adds to this chain |
| `Level.subTickCount` | Each area counts on from the number of the level, and whenever all stand the level takes the highest. Two ticks of different areas can have the same number. It only decides between ticks of one chunk, and there it always rises |
| numbers of entities | 1,024 at a time for each area, and the next block is taken at rest. No number is given away twice |
| `ServerLevel.getRandomSequence` | In a round loot takes its numbers from those of the turn. The saved sequences stand still meanwhile, and alone turns and everything at rest go on with them. So nobody has to write to them at the same time, and a world can always go back to one thread |
| `ServerLevel.isUpdatingNavigations`, `RedStoneWireBlock.shouldSignal` | switches that are on for a moment |
| the six conditions in `Sensor` | each area has copies. In vanilla too a mob uses the range that the last one has left there |
| `PathTypeCache` | one table for the level, but place and kind are one object that never changes |
| one part each of the behaviour of armadillos and wardens | The game has one object for all of them, and it remembers whether it runs. Each mob gets its own (`OwnBehavior`) |

If a mod that touches one of these fields comes, goes or is updated, the numbers in the classes `Context…Shared` have to be
counted again, or the feature stays off. They are right for all mods of the real server.
## Who asks for the thread

A lot of code answers only the server thread, or leaves work for it in a queue. While areas run, the server thread only waits
for them. So an area thread would get null, or the two would wait for each other for ever. These are all places that a turn, a
spawn or a random tick can reach, in the final code of the game and of the mods:

| Place | What other threads get | What an area thread gets |
|---|---|---|
| `ServerChunkCache.getChunk` | they wait for the server thread | a chunk that is there, at once; the ticket that the question leaves behind is a note. A missing chunk is a late call, and for one of another area all others stand until the turn is over (rule 3), except for who only wants to know its structures or its biomes: no turn changes them |
| `ServerChunkCache.getChunkNow` | null | the chunk if it is complete, otherwise null like the server thread. For a chunk of another area all others stand here too |
| `ServerChunkCache.getChunkFuture` | a promise that the server thread has to keep | a late call. No turn is known to use it |
| `Level.getBlockEntity`, Lithium's `lithium$getLoadedExistingBlockEntity` | null, and a broken chest would lose what is in it | the answer of the server thread |
| `execute`, `executeIfPossible`, `submit`, `executeBlocking`, `managedBlock` of the server | the task stays in the queue | a late call that does it at once. Nobody has read the task, so all others stand until the turn is over (rule 3). The two tasks for points of interest in `ServerLevel` were read: the turn does them itself |
| `ServerCommonPacketListenerImpl.send` | each packet goes out alone | the packets go out together at the end of the tick |

`isSameThread()` itself keeps telling the truth, because mods rely on it. `getBlockEntity` is changed in the
[final code](architecture.md#changes-of-the-final-code) (THREAD), the others are mixins. They use what Lithium adds to the game: without
Lithium, or without its parts `world.chunk_access` and `util.block_entity_retrieval`, the feature stays off.

The other places are right as they are:

| Place | Why |
|---|---|
| `schedule` of the server, used by Chisels & Bits, Chunk Loaders, Fast Item Frames, Permanent Sponges, Puzzles Lib and Vehicle Upgrade | the task always goes into the queue, also on the server thread, and it is a note, so the order does not depend on who was faster |
| ScalableLux, `queueTaskForSection` | a note as well. Light is made later in any case |
| `Connection.send`, with what AntiXray, Carpet and Fabric do in it | the queues are made for several threads, and AntiXray fills its two under one lock, so the packets of one area stay in order. Only two counters that are there to be looked at can miss a packet |
| item transactions of Fabric | every thread has its own manager, and a transaction ends in the turn in which it began |
| `Profiler.get` | area threads get an empty profiler, so a profile does not show their turns |
| `ThreadingDetector` in `PalettedContainer`, `LegacyRandomSource` | they only complain when two threads are in there at the same moment |
| Carpet TIS Addition: the rule `tntRandomRange`, the logger `entityIdCounter` | on an area thread the rule does nothing, and the logger names the thread. Both are off by default. While a rule or a logger of this mod is on, there has to be one thread |
| CraterLib in `PlayerList` | it looks at the stack of its own call |
| our `entity-index`, `structure-starts` and `near-mobs` | whoever may not use the shortcut gets the code of the game |
| every other `ThreadLocal`: AntiXray, Architectury, biolith, Cardinal Components, Carpet, Carpet TIS Addition, Chisels & Bits, Collective, owo, Saecularia Caudices, the item API of Fabric, pistons, our `part-save` | it is filled and read in the same call. Or only a command, a player or a block entity fills it, and then a turn finds it empty on every thread |

Two areas can send to the same player only what carries far: loud sounds, particles that are always shown, events for
everybody, scores. Each of these stands for itself, so the order between two areas does not matter.

## Mods

The feature changes what the turns of two areas could do to each other through a mod. Each change is made for exactly the code
that somebody has read: `mods` of the feature names the version and the hash of all classes, and with other code the whole
feature stays off ([architecture](architecture.md#features)).

| Mod | What is shared | Change |
|---|---|---|
| Architectury | the level that an entity is being added to, in a field | one for each area |
| Axiom | who may do what, for each player | a concurrent table |
| Cardinal Components | tables that a new class of entity or block entity fills | a concurrent table |
| Cardinal Components | the list of blocks whose data have turns, and the warnings about data that it does not know | a concurrent set, and a lock |
| Chisels and Bits | the shapes that it keeps | whoever adds one holds a lock; a shape that was just thrown out is made again |
| Chunk Loaders | tickets and tables, when an explosion breaks one | a note |
| Custom Paintings | the paintings of a level, when one falls off | tables with a lock |
| Fabric API, lookup | what is kept for the block entity of a place | a lock. New entries are only made at rest |
| Followers Teleport Too | which pet was teleported and when | a table with a lock |
| Fzzy Config | a setting that is read at the first question | a lock |
| Integrated Circuit | "wires give no power" while a wire is worked out | one for each area |
| Ledger | the chest of each copper golem | a table with a lock |
| Linked Chests | the table of the channels, which a comparator reads | a table with a lock. Hopper carts and items that could change what is in such a chest are alone, see `LINKED_CHEST` |
| Lithium | one object for the place of every random tick | one for each area |
| Permanent Sponges | the radius of each kind of sponge, and the fluid ticks that a random tick of a sponge takes away | a lock, and a note |
| Puzzles Lib | a block or item that is looked up at the first question | a lock |
| Server Messages | whose death is being described, and the texts | one for each area, and a table with a lock |
| Spiky Spikes | the game rule `doMobLoot` is off for a moment | only this turn has no loot, the rule stays |
| AudioPlayer | its player manager, made when it is first asked for | made before the first fork |

These need nothing:

- AntiXray: its work space belongs to the thread.
- Arcane Lanterns: the brilliant lantern switches `doMobLoot` off as a block entity, so at rest.
- Carpet and Carpet TIS Addition: see below. Their fake players are players, so they are alone.
- Crops Love Rain: a counter on the block. At worst an extra growth goes to a stem in another area; there are as many as before.
- Saecularia Caudices: fields for the sound of a placed block. Only players and dispensers place blocks with an item.
- Simple Radio: only players, dispensers and the loading of chunks reach it.
- Leaves Be Gone: scheduled ticks, so at rest.

### Quiet

Before each fork `QuietCheck` asks for what writes into one place for the whole server while it is switched on. Then this fork
is not divided, and the log says once why:

- somebody listens to a logger of Carpet or Carpet TIS Addition, or one of their trackers or reports runs. `/log tps` is not among
  them, because no turn asks for it,
- a script of Carpet is loaded or waits for an event,
- a rule of Carpet has another value than the usual one. `stackableShulkerBoxes` and the rules for commands were read and may,
- an operator has a debug screen open that the server feeds. The chart of the tick times (F3+2) may stay open: its numbers come from
  the server and not from the levels, so we let the levels sleep behind it,
- somebody peeks into the inventory of another player,
- another feature of ours runs with `verify`.

If Carpet or one of the others is not as it was when somebody read it, there is one thread until the next start.

### Unknown mods

The jar contains the hashes of all mod files that were read. If a server has another one, the areas stay on one thread, and the
log prints a line for `config/weft-fabric/areas-mods.txt` with which the owner accepts the file. A new version of a mod is
another file. The tools of the test bench do not count.

After the mods of a pack were read, `tools/areas_mods.py MODS_FOLDER` writes the list anew.

With only a part of these mods the areas stay off as well, as soon as one that is missing would change a method with a shared field
in it. Then a field is read fewer times than when somebody counted, and `weft-fabric/features.txt` says which one.

## Faults

| Fault | Example | What happens |
|---|---|---|
| A, unexpected but harmless | a turn has to wait for the server thread and holds a lock, so others could wait for it for ever | the others stand, the turn is completed, the rest of the loop runs on the server thread, and from then on there is one thread |
| B, damage is possible | a block of another area was written, one entity was in two areas, a table lost an entry | the same, then everything is saved, and the server stops and starts again with one thread |

The reason is written to `config/weft-fabric/areas-stopped.txt`, with the stack of the place. The areas stay off, also after a
restart, until the owner deletes the file.

The turn in which it happens always goes on to its end. Nothing throws in the middle of it, and what the areas have written
down for the tables of the level is done, even if one of these changes fails. The rest follows after the tick, when no turn is
in the middle of anything:

- Operators get a message in the game.
- After a fault B the server saves players, chunks, entities, points of interest and everything else at one moment, so an item
  that went from one to the other is there exactly once. Something that cannot be saved does not keep the rest from it, and the
  file says what is missing. Then the server stops with exit code 75, and whatever watches the program has to start it again.
- If the tick with the fault has not ended after 5 minutes, or the stop after 15, the program ends with the same exit code and
  without saving. The file then has the stacks of all threads. A round that goes on for 5 minutes is a fault B as well, because
  then its threads wait for each other.

A late call stops a turn between two instructions. That is only safe under three conditions, so each call is checked:

| Condition | Otherwise |
|---|---|
| The turn holds no lock (`synchronized`). Whoever waits for it never comes to the end of his turn, and then all wait for ever | A, or the program ends after 5 minutes |
| No item transaction of Fabric API is open on its thread, unless it waits for a chunk. The server thread knows nothing of the transaction, so what the call moves would stay moved when the turn takes everything back | B |
| The call changes nothing on the land of another turn that stands in the middle too. Only if both wait for a chunk it may: in vanilla, too, the tasks of the chunk queue run while a turn waits for a chunk | B |

## Forms

The feature `areas` is off by default. `-Dweftfabric.areas=true` turns it on, and `-Dweftfabric.areas.form=…` says who runs the
parts:

| Form | Who |
|---|---|
| `count` | nobody: the loops run as in vanilla and are only watched. This is the default, see below |
| `one` | the server thread, areas in the order of their places |
| `shuffled` | the server thread, areas in a random order |
| `hand` | one area thread, so no race is possible, but every wrong "am I the server thread?" shows |
| `threads` | `-Dweftfabric.areas.threads=N`, 4 by default |

In all forms but `count` the world needs a line in `config/weft-fabric/accepted-worlds-areas.txt`, because the owner should make
a new backup before. A world that the server creates itself gets it at once. Without the line one thread does everything, and the
log says what to do. `/weft areas off` ends the running side by side before the next loop. Only a restart brings it back.

Only `threads` makes a server faster; the others are for tests. How an owner switches it on is in [install](install.md#several-threads).

The test bench gives every turn its own random numbers, on every server. So stock Fabric and the last four forms have to be
equal, machine by machine and tick by tick. A difference between stock and `one` is a mistake in the cut, between `one`
and `shuffled` a hidden dependency between areas, between `hand` and `threads` a race.

## Our own features in a round

Every feature of weft-fabric stays on. What a turn or a chunk does with it:

| What happens | Features |
|---|---|
| The change is a note, made when all stand | `kept-counts` (who has to be counted again), `watched-entities` (chunk of an entity, how many each player sees), `entity-index` (tags), `axiom-markers` |
| Areas count side by side and see their own numbers at once | `near-mobs`. Its cells are those of the land. A class that nobody has looked for before is counted when all stand, and until then the original search runs |
| The area does not ask the table | `entity-index`: in the middle of a round every search goes through the original, because the answers may be behind |
| A late call | `structure-starts`, when a start from the disk is made for the first time: that waits for the disk and changes points of interest far away. What is known already is read under a short lock |
| Only written when all stand, areas read | `near-players`, `far-mobs` (places of the players), `scena-loading`, `ticking-chunks`, `puzzleslib-quiet`, `puzzleslib-events` |
| Only touched when all stand | `quiet-tracker`, `locator-bar`, `player-distance`, `asked-chunks`, `sorter-network` (apart from a number in each section), `internet-redstone`, and everything for commands and functions: `compiled-functions`, `early-filter`, `nbt-tags`, `part-save` |
| Belongs to one entity, block entity, section or player, so to one area | `far-mobs` (sleep), `idle-entities`, `rest`, `crowds`, `block-entity-marks` (one note per block entity, the list stands still), `advancement-done`, `player-criteria`, `item-criteria` |
| Keeps nothing, or is made for any thread | `biome-lookup`, `carpet-mob-caps`, `flee-block`, `vehicle-upgrade`, `tis-tick-phases`, `structure-templates`, `missing-classes` |
| One for each area thread | `census` (the clock). The `blackbox` asks each area thread for its turn |
| Left out while the loop is shared | `read-ahead`. It brings little, and each area would need a reader of its own |

### Who is around whom

Several features wrap the same call. The one whose mixin has the higher priority is outside, and with the same priority the
one that comes later in `weft-fabric.mixins.json`. From the outside to the inside:

- `EntityTickList.forEach` in `ServerLevel.tick`: `census` and `blackbox` (they only see where the section "entities" begins and
  ends), `areas` (priority 2000), `read-ahead`, `far-mobs`, the loop of the game. To share the loop `areas` runs it once with
  `CollectedEntities` instead of the turn. So `far-mobs` writes down where the players are once and before the first turn, and
  `read-ahead` sees that nobody has his turn there.
- The turn itself, a lambda of `ServerLevel.tick`: `areas` (the questions, the area), the lambda of the game with the question
  whether the entity disappears, `idle-entities`, `far-mobs`, `guardEntityTick`, and in `tickNonPassenger` the notes of `census` and
  `blackbox`. All of them only touch the entity, so they run on the thread of its area. The questions come before anybody knows
  whether a mob sleeps, because it can wake up in this turn.
- `ServerFunctionManager.execute`: `areas` (priority 2000), `census`. So the time of a function is measured on the server thread,
  inside of the late call.

A mixin of `areas` that wraps what another feature wraps as well needs a priority of 2000.

## Watch mode

The form `count` changes nothing. The level keeps its land, and each turn of the two loops gets its area and its questions, as
in the other forms. Then the turn runs as always. Exits and nets only count what gets there. The result is in
`weft-fabric/areas.txt`, see [observability](observability.md#area-count).

What no question had announced is the most important part of it. An exit there makes the others stand, and
a net is a fault B, so each net needs an answer before the engine may run: another question, a note, or a lock. Exits need one
if there are many of them.

Three things are different from the engine:

- Lightning is counted as an exit. The engine gives each chunk its own random numbers and sees it coming.
- A chunk of another area is noticed when the game looks it up in the table of all chunks. If it is among the last four that
  anybody asked for, vanilla answers from a small cache, and nobody notices.
- An exit in a turn that is not alone is made at once. What happens inside of it is not counted, because the engine would make
  the call at rest.

With `-Dweftfabric.areas=verify` the land is compared with a complete new search each time that a chunk comes or goes,
and every question is watched: if it draws a random number or asks the level for a chunk, that is a difference.

## Code

| Package | Content |
|---|---|
| `weftfabric.runtime.crew` | helper threads that only compute. The engine has threads of its own |
| `weftfabric.runtime.areas` | land, fork, notes, late calls, guard, questions, `/weft areas` |
| `weftfabric.governance` | the pass that changes shared fields and methods in the final code, the list of reviewed hooks |
