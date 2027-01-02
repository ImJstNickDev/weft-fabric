# Test kit

Runs the same game twice, once with stock Fabric Loader and once with this fork, and compares the two worlds after
every tick. If they differ, it names the first event that is different.

| Folder | What it is |
|---|---|
| `agent/` | Java agent, the same file on every arm: makes all randomness repeatable and records the final bytes of every class |
| `probe/` | mod that runs a scenario and writes hashes and traces; it does nothing without `weftkit/scenario.json` in the server folder |
| `harness/` | Python program that builds server folders, starts the servers without network access and compares them |

[EXCLUSIONS.md](EXCLUSIONS.md) lists what is not compared, and why.

## Commands

Build first: `./gradlew build`. Then `python3 testkit/harness/testkit.py COMMAND`:

| Command | What it does |
|---|---|
| `world` | makes the test world with stock Fabric: normal terrain in all three dimensions, a village, a yard with redstone and farms. Needed once |
| `parity --arms S,L --ticks 12000 --seeds 3` | runs the test world on two arms at the same time and compares every tick, about 10 minutes per seed. On a difference it repeats both runs with the trace on and prints the first different event |
| `ledger --arms S,L` | compares the SHA-256 of every class of the loader, the game and all mods, after all mixins. Only differences that `tools/upstream-touched.txt` or `weftfabric.*` explain are allowed |
| `machines --arms S,O` | builds redstone, item transport, farms and duplication tricks in many places and directions and compares every event inside each of them, see below. With `--form threads` the second server runs areas, see [docs/testing.md](../docs/testing.md#areas) |
| `mistakes` | gives one server a known mistake of other server software (a hopper that waits, a blocked duplicator, a mob that sleeps) and checks that the machines notice it |
| `faults --form threads` | lets turns do what they must never do while areas run side by side, and checks how the engine ends it. Needs `./gradlew :testkit:faults:assemble`, see [docs/testing.md](../docs/testing.md#faults-on-purpose) |
| `selftest` | proves that `parity` is not blind: 14 runs with one tiny change each (one random number, two swapped slots of a chest, 1/4096 of a block, the priority of one scheduled tick, one score, ...), and each must be found at the right tick in the right part of the hashes. The trace must name the swapped block events. A run with slow thread pools and other numbers for objects has to stay equal |

The arms are described in [docs/testing.md](../docs/testing.md): S is stock Fabric, L the fork with everything off, O the
fork as it is used. Every command prints a table, keeps the server folders in `runs/` and writes one line of JSON to
`results/`, both in the folder `WEFT_FABRIC_HOME`. The exit code is 0 only if the test passed.

## How a run stays repeatable

- **Random numbers.** Vanilla takes seeds from the clock. The agent patches the places in the JDK where unseeded
  generators get their seed, and the one class of Minecraft that mixes in the clock. Every thread has a stream of its
  own, so a worker thread cannot change what the server thread gets.
  A class that fills its static fields when somebody needs it for the first time has one as well, so it does not matter in
  whose turn that happens.
- **Orders by address.** The JVM invents a number for every object without a `hashCode`, and maps and sets that compare by
  identity are sorted by it, so their order is another one in every process. The agent gives enums a number from their
  name and lets those maps use the `hashCode()` of everything marked as `StableHash`. The probe marks registry keys,
  their holders and scoreboard objectives. The agent also sorts the methods that reflection returns: the JVM sorts them
  by address too, and mods find their event handlers that way.
- **Other threads.** Before each tick the probe waits until chunk, light and file threads are idle. The areas are loaded
  one chunk at a time before the first tick, and nothing else is loaded before. A run fails if a chunk has to be
  generated.
- **The clock.** All ticks run in sprint mode, where the game does not ask how much time is left. The autosave comes
  every 6000 ticks.
- **Questions about chunks.** Whoever asks for a loaded chunk keeps it for one more tick, and the fork asks less often. So
  the probe asks once per tick for every chunk in use, and a chunk leaves in the same tick on every server. `asked-chunks`
  lets some chunks stay longer, so `machines` switches it off, except with `--free`.

Runs with `boxes` go two steps further, because there many machines share a world, and none of them may notice the others:

- **Own luck.** Every turn of the game (an entity, a passenger, the random ticks or the mob spawning of a chunk, a scheduled
  tick, a block entity, a block event, a command) begins with generators that depend on the seed, the tick, the kind of
  turn and its place, and on nothing that happened before. New entities get their numbers in the same way. So a machine
  does the same with other machines around it or alone, and later on whatever thread its turn runs.
- **Workers take turns.** Chunks may come and go during such a run. Whatever Minecraft hands to its thread pools waits in
  one queue, and one task after the other runs while the server thread waits for something. So chunks always arrive in the
  same order. The light is calculated in these pools as well (`parallelism=1` for ScalableLux).
  Chisels & Bits has its own pool to read its blocks, and then the server thread asks for their chunk, so here it reads at once.

## Scenario

The harness writes `weftkit/scenario.json`. An unknown key is an error.

```json
{
  "seed": 1,
  "ticks": 200,
  "areas": [{"dimension": "minecraft:overworld", "from": [-8, -8], "to": [8, 8]}],
  "players": {"one": "player one spawn at 0 80 0 facing 0 0 in minecraft:overworld in survival"},
  "commands": {"1": ["give one minecraft:egg 16"], "40": ["player one use once"]},
  "fullEvery": 20,
  "trace": {"from": 101, "to": 120},
  "disturb": {"kind": "random", "tick": 60}
}
```

| Key | Meaning |
|---|---|
| `seed` | seed of all random generators from tick 1 on, not the seed of the world |
| `ticks` | number of ticks, then the server stops |
| `areas` | chunk coordinates, both corners included. These chunks tick for the whole run, with or without players. Chunks that the saved world kept loaded in another way (`/forceload`, portals) are not. `margin` is the number of complete chunks around them, by default what a player would load |
| `boxes` | block coordinates and a name, both corners included. Each box gets its own hashes in `boxes.txt` |
| `countAreas` | `true` writes down which boxes lie in one [area](../docs/threads.md#words), see `areas.txt` |
| `players` | name and the console command that brings this player into the game, for example a fake player of Carpet |
| `commands` | console commands per tick, run before the tick. Those that fail are listed in `result.json`. `weft-testkit keep-chunk DIMENSION PLAYER X Y Z` gives the chunk loader at this place to the player and keeps its chunk, like the map screen of that mod, `weft-testkit wear-backpack PLAYER` puts on the backpack in the hand of the player, `weft-testkit put PLAYER SLOT` moves what is in his hand to a slot of the open screen, or to the `cursor`, `weft-testkit trader-in N` and `weft-testkit patrol-in N` let the wandering trader or a patrol try to come N ticks later |
| `fullEvery` | ticks between two looks at the complete state, 20 if left out |
| `trace` | ticks for which `trace.txt` is written, both included; 0 is the state before the first tick |
| `disturb` | the change for `selftest`, made at the first possible tick from `tick` on. `kind` is one of the names in `CHANGES` in `cmd_parity.py` |
| `spareTime` | `true` tells the game that every tick has time left. Otherwise a sprint never unloads a chunk |
| `free` | `true` runs the game as on a real server: random seeds, nobody waits for other threads, no hashes. Only the commands and the numbered items are left. The jar of the agent is there for the classes that the probe uses, but it changes nothing |
| `die` | after this tick the process ends as if somebody had killed it |
| `saveFirst` | `true` saves everything just before that |
| `slowPools` | `true` lets every task in Minecraft's thread pools start up to half a millisecond late. The result has to be the same |
| `stall` | with areas: `true` lets area threads sleep now and then. The agent needs the option `stall` for the sleeps before locks |
| `lateCalls` | with areas: one in so many changes of a stack of items stops for a late call |
| `touches` | with areas, in the form `one` or `shuffled`: `true` looks for what two areas touch in the same round. The agent needs the option `touches` |
| `generate` | `true` allows new chunks, only for making a world |
| `audit` | `true` loads every class for the ledger and stops before the game starts |

A new test needs a world and a scenario: `probe.create(label, arm, scenario, world=folder)` makes the server folder,
`probe.server(folder, arm)` starts it, `probe.wait(server, seconds)` waits for the end, `compare.Comparison(a, b)`
compares two folders. `cmd_parity.py` shows all of it.

## Output

Everything is in the folder `weftkit` of the run.

**`ticks.txt`**: lines like `tick 57 minecraft:overworld blocks=1f3a... ticks=... entities=...`. Each value is the hash
of one part of the world after that tick:

| Line | Parts |
|---|---|
| `tick`, per dimension | `blocks`, `ticks`, `blockEvents`: what happened in this tick, in its order. `entities`, `entityOrder`, `items`, `time` (also the weather and the wandering trader), `random`: the state after it |
| `tick`, `server` | `players`, `awards`, `scoreboard`, `storage` (command storage), `random` (how often the server thread used a generator without a seed) |
| `full`, per dimension | `chunks`, `tickLists`, `entityData`, `blockEntityData`, `blockEntityOrder`, `poi`, `savedData`: everything that would be saved, plus orders that only exist in memory |
| `full`, `server` | `playerData`, `statistics`, `advancements` |

The complete data of a chunk is slow to build. So every full look takes one fiftieth of the chunks; tick 0 and the last
tick take all.

**`trace.txt`**: four columns with tabs: tick, dimension or `server`, text, and the lines of code that caused it. First
the events of the tick in their order (block changes, neighbour updates, scheduled ticks, block events, entities that
appear or leave, containers that change, random numbers of levels and entities), then the new state of everything that
changed. The harness compares the first three columns, because the fork may get to the same event through other methods.
Names are the intermediary names of production; the harness translates them if Mojang's names are in
`mappings/names.json`.

**`boxes.txt`** and **`boxes.json`** (only with `boxes`): for each box three lines with one hash per tick. `events` is what
happened in the box, in its order. `visible` is the state after the tick as a player could see it, and since when each entity
has had exactly one turn per tick (`since` in the trace; another number means a turn too many or too few); every 20 ticks it
also has everything that entities and block entities would save, such as the points of an experience orb. `exact` also has the
entity ids, the UUIDs, the random states and the order in which the entities of the box have their turns. The JSON file says how many events of each kind there were, which entities appeared, and which
blocks, entities and items are in the box at the end.

**`numbers.txt`** and **`numbers.json`** (only with `boxes`): where the numbered items are, see below. The first file has a line
`tick number total` for every change of a total, the second one says for each number at which places it was at the end.

**`areas.txt`** (only with `countAreas`): a line `tick area name` whenever a box comes into another area. The area is the number of
**`races.txt`** (only with `touches`): one line per pair of places in the code, with tabs: the field, how often it was touched like
this, the round, then for both areas who it was and its stack. The names of fields in `watch.txt` are followed from the start, so
the first stack is not empty.

**`result.json`**: what the engine for areas did (`areas`), status (`done`, or `died` with `die`), number of ticks, seconds, failed commands, the players that are
still there at the end, and the tick in which `disturb` took effect. `parity` also fails if a player got lost, a command
failed, a server ended with an error or no new tick came for 15 minutes.

**`ledger.txt`** (only with `audit`): class, class loader, SHA-256; or `-` and the error if the class cannot be loaded.

## Machines

`docs/parity.md` lists the contraptions that have to work as on a server of today. Their recipes are in
`harness/weftkit/machines/`, one short function each, with coordinates that begin at 0. `machines` builds every one of them
20 times in an empty world: in the middle of a chunk, across a border in both directions, on the corner of four chunks and
on the corner of four region files, each in four directions. All but the first also cross a border between two sections in
height. The copies are 256 blocks apart, so later every copy is an area of its own. Machines in which monsters appear are
further apart: every player makes them appear up to 128 blocks away, and they count for him and for the whole world.

A run has two halves. After the first one both servers stop, and each goes on with the world that the other one has saved.
So a clock has to continue in the middle of its beat, and the fork cannot write anything that stock Fabric reads differently.
The second half has a seed of its own: with the same one a new item could get the identity of an item from the first half, and
the game would refuse it. A recipe can use `plot.restart`, the last tick of the first half. `mistakes` leaves the second half
out, except for a mistake with `"restart": true` in its file.

A machine passes if each copy **worked** (the recipe says how to see that, for example "ten primed TNT and the block is still
there"), if every hash of every tick is **equal** on both arms, and if no numbered item is **wrong**. What belongs to no machine
has to be equal as well: time and weather, raids, the timer of the wandering trader, scoreboard, statistics and advancements. On a
difference the first machine that differs runs again, alone and with the trace on, and the first different event is printed.

A machine at half speed has not worked either. `arrived` in `machines/items.py` helps with that: if a container has a certain
stack at a certain tick, a block of gold appears in the box. And a machine should still have something to do after the
restart. That depends on the longest machine of the group, so a recipe writes `plot.restart + 100`. But numbered items all
have to be there in the first half.

`machines --list` shows them all, `machines --only 'A1$' --single --no-restart` tries out one recipe quickly, and
`machines --only 'A4$' --trace 18-60` only prints what happens in it. With `--alone` the second arm builds only every second
machine. These must still do the same, which shows that no machine depends on another one.

The world of a machine is empty and complete, so nothing is generated. `plot.village` puts more into it before the server
starts: a chunk far away in which a structure begins, with a bell that is only a saved point of interest.

Recipes break a container with `plot.smash`, which drops what is inside like a player would. `plot.block(..., "air")` deletes
the contents. A machine that breaks boxes stands on a tray of barriers: an item that gets stuck in a full block is pushed
up, through a roof if there is one, and could fall out of the empty world. `plot.expect` checks that a block is where it should
be in the middle of a run: a failed command fails the run.

| Group | What it is about |
|---|---|
| A | duplication tricks and other odd behaviour that has to stay |
| B | hoppers, comparators and other item transport |
| C | mobs, plants, explosions, minecarts, farms |
| D | chunks that come and go, portals, players who travel |
| E | blocks of the mods of the pack |
| F | many numbered items on their way while something breaks, always at another moment |
| P | machines that stand in two places at once, see below |

### Two places at once

Machines that each stand in one place cannot notice what goes wrong between two places. So the recipes of group P have two
parts or more, in different areas: something goes from one to the other, or both use the same thing. `plot.apart` gives a
recipe another place in the same dimension, 256 blocks or more away, `plot.beside` one in another dimension. The recipe says with
`areas` how many areas it needs, or which numbers one after the other if its places meet and part. The probe counts
them in every run, with code of its own so that it also works on stock Fabric, and the run fails if the number is wrong.

Two things are important when you write one:

- Within one tick it must not matter which of two places is first, because nobody decides that on a server with threads. So
  whatever arrives in a place meets nobody there in the same tick, except hoppers: block entities tick after all entities.
- The moment in which something goes wrong has to come often and always a bit different. Numbered items are on their way all
  the time, and the times have a random part, so that every beat of the hopper clock comes up.

### Numbered items

`plot.item(...)` makes an item with a number that nothing else in the world has. A shulker box loses its number when it is
placed, so `plot.shulker(...)` writes it into its name. `plot.named(...)` does the same for a container, so the container itself
counts when it breaks and falls out. Every 20 ticks the probe looks for all of them in everything that would be saved: blocks,
items on the ground, players, mobs, items in items, files of a level such as the linked chests, and the data that mods keep for
themselves. It also looks at what is never saved: the cursor of a player, and the items in an open crafting table. Some copies
are no real items and do not count: the sample in a filter, the memory of a backpack, the arrows of a mob.

There may never be more of a number than in the beginning, and none may be missing from the moment it is there until the end.
There are three exceptions: a machine that destroys items on purpose (`loses`), players who leave with them (`away`), and
chunks that come and go (`loaded=False`). The last two only have to have them back at the end. Each server is checked alone,
so a duplicate is found even if both make the same one.

F12 to F16 test the counting itself. They put one numbered item into every kind of block, entity, item, screen and pocket of
this modpack that can have one, and the count must find exactly one in each. The list came from a program that looked at the
fields of every class. When a mod is added that keeps items, it needs a line in `machines/holders.py`.

Two more ways to run the machines, both only about these items:

- `machines --crash` kills both servers and starts them again from what is on the disk, twice. The first time they save
  everything in the moment before, so each server must have every item exactly once. The second time they do not. Chunks and
  players are saved at different times, so some items are lost or doubled then on every server, and both arms have to save
  the same.
- `machines --free` runs without anything that makes a run repeatable, so threads meet as they do on a real server. Here the
  second arm may not destroy more items than the first one. With `--crash` it only asks that the second arm is not worse
  than the first one.

### Deliberate mistakes

A test that never fails proves nothing. `testkit/mistakes` is a mod with one package of mixins per mistake, and a small file
per mistake in `src/main/resources/mistakes`: the point of [docs/parity.md](../docs/parity.md) it stands for, or "threads" if
it is what goes wrong when two threads are not kept apart, one sentence about it, and the machines that have to notice it.
`mistakes` runs these machines on stock Fabric with and without the mistake, and fails if nobody sees a difference. Every one
of the 25 points of that list should have one. It only builds the first copy of each machine, the one in the middle of a chunk;
`--all-copies` takes all of them.

Some mistakes need bad luck: two threads have to be at the same slot in the same moment. Such a mistake has `every` in its
file: it happens once in so many chances. `--every N` takes another number. The table says how often it could have happened,
how often it did, and how many numbered items were wrong. Threads could make the same mistake on both servers of a test, and
then no comparison would help. So only the server with the mistakes runs, and only the numbered items can show them. All of
them share this server, and each has machines of its own. With `crash` it only shows after a crash, so the server saves
everything and is killed, as with `machines --crash`.

## The probe is a mod with mixins

It has handlers in a few basic methods (`setBlockState` of a chunk, scheduled ticks, block events, awards). Our own rule
says that a feature goes off when another mod has a mixin in a method that the feature leaves out. If that happens
because of the probe, the feature was not tested: `parity` fails and prints the log lines. It does the same if the fork
gave up at the start and ran as plain Fabric Loader. The handlers for the trace are only there in runs with a trace.
