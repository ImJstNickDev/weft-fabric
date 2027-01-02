# Seeing what the server does

Three features only watch: the **black box** explains a tick that does not end, the **census** shows where the time of
normal ticks goes, and the **area count** finds out what the engine for [areas on several threads](threads.md) would meet.
A fourth one, **internet-redstone**, repairs another mod. None of them changes what the game does. Each has a switch, see
[architecture.md](architecture.md#features). The area count is off by default, the others are on.

## Black box

When the server thread is busy with one tick for more than 5 seconds, the file `weft-fabric/stuck-<date>_<time>.txt`
is written and the log names it. After two and four times that time the state is added again, and a last line says how
long it took in the end. The 20 latest files stay.

`-Dweftfabric.blackbox.seconds=5` sets the limit. It has to be longer than the time from one tick to the next.

Vanilla's own watchdog (`max-tick-time`) stops the server instead. Both can be on.

| Line | Meaning |
|---|---|
| Phase | the section of vanilla's profiler, for example `blockTicks`, `entities` or `connection` (players and console commands). Two are ours: `tick` for the start and the end of a tick or of a dimension's tick, where mods do their work, and `tasks` for work between two ticks |
| Dimension | the dimension that ticks |
| Entity, Block entity | what ticks, with its position |
| Scheduled | a scheduled tick or a block event: the block or fluid and its position |
| Functions | data pack functions, each one called by the one before |
| Command | the last command that was started here. It can be over already; the stack of the server thread shows that |
| Waits for chunk | the chunk that the server thread waits for, and how far it has to be generated |
| Heap, collectors | memory in use, and how often and how long the garbage collectors ran in this tick and since the start |
| Threads | the stack of every thread, the server thread first, with the locks it holds or waits for and who owns those |

The server thread notes what it starts in plain fields of one object per tick. A thread of its own looks at that object
ten times per second. It takes no locks and never touches the world: of an entity it reads the type, the number and the
position. Before the first tick and while the server stops, nothing is watched.

## Census

Once a minute a line is added to `weft-fabric/census.csv`; the first line names the columns. On a new day, or when the
columns change because there is a new dimension, the file is renamed to `census-<day>.csv` and a new one starts. Files
are deleted after 30 days. They contain no player names, no ids and no positions. `-Dweftfabric.census.seconds=60`
sets the time between two lines. There is no line while an empty server is paused, and none for the last, unfinished
minute before a stop.

Times are milliseconds of the server thread per tick, averaged over all ticks of the minute. At any moment exactly one
part is counted, so the parts inside the tick add up to `mean_ms`.

| Column | Meaning |
|---|---|
| `time`, `seconds`, `ticks` | end of the minute, its real length, ticks in it |
| `mean_ms`, `p95_ms`, `p99_ms`, `max_ms` | the whole tick: average, what 95% and 99% of the ticks do not exceed, the longest |
| `functions_ms` | data pack functions that the game starts inside a tick: on every tick, on a schedule, as a reward. A function that a command block starts counts where the command block ticks |
| `criteria_ms` | the advancement trigger that fires for every player on every tick |
| `network_ms` | connections, console commands, sending chunks and the player list |
| `player_ticks_ms` | the players themselves |
| `saving_ms` | saving the world |
| `rest_ms` | everything else inside the tick, mostly what mods do at its start and end |
| `packets_ms`, `tasks_ms` | between two ticks and not part of `mean_ms`: packets of players, and work that was handed to the server thread, for example by chunk loading. Functions and saving that start there count here |
| `players`, `monsters`, `animals`, `villagers`, `items`, `other_entities` | how many there are in all dimensions at the end of the minute |
| `area1_percent` to `area3_percent`, `all_areas_percent` | the share of the tick that is spent in the three largest areas and in all areas, see below |
| `top_functions` | the 20 slowest functions that the game starts, also between two ticks, each with its milliseconds per tick |

Each dimension has its own columns, for example `overworld.entities_ms`:

| Column | Meaning |
|---|---|
| `scheduled_ticks_ms` | scheduled ticks of blocks and fluids |
| `chunk_ticks_ms` | mob spawning, thunder, random ticks |
| `block_events_ms` | pistons, note blocks and other block events |
| `entities_ms`, `block_entities_ms` | entities without players, and block entities |
| `chunk_source_ms` | loading and unloading chunks, sending changed blocks and entities |
| `other_ms` | weather, sleep, time, raids, loading and saving entities |
| `areas` | the number of areas, averaged |
| `entities`, `block_entities`, `chunks` | how many there are; only block entities that tick, and all chunks in memory |

`mean_ms` is a little higher than the average that `tick query` shows, because vanilla stops its clock before the mods
that work at the end of a tick.

### Areas

Areas answer one question: would it help to tick places that are far apart on different threads? The rule comes from
[Weft](https://github.com/WeftMC/weft). The world is cut into cells of 4x4 chunks, and cells with loaded chunks that
touch, also at a corner, are one area. Between two areas at least 64 blocks are not loaded, so nothing that happens in
one of them reaches the other.

Scheduled ticks, block events, entities, block entities, players and most of the chunk ticks happen in an area. All
other work does not, and would stay on one thread. So this is about the share of today's time that a tick would still
take with enough threads: `100 - all_areas_percent + area1_percent`.

Areas are measured on every 19th tick, because it costs more than the rest. It is not every 20th tick: vanilla and
many mods do extra work every 20 ticks, and would be in all samples or in none. The loaded land is calculated from the
chunks in which blocks tick and the two distances in `server.properties`; around force-loaded chunks that is up to two
chunks too much.

## Area count

`-Dweftfabric.areas=true` turns it on. Every minute and when the server stops it writes `weft-fabric/areas.txt`: what
was counted since the start, the same for the last minute, and the stacks of the first calls of each kind that left an area.
`/weft areas` shows the first part. No names and no positions are in it, only distances.

| Part | Meaning |
|---|---|
| The tick | its length, and how much of it the two loops take that the engine would share. Every 37th tick is measured |
| Areas | how many there are in each level, with how many players and chunks, how often they had to be searched again because land came or went, and how often that happened in the middle of a loop |
| Shares | how much of the tick the dearest area takes, the second one, and so on. The count knows exactly which chunks are loaded and only looks at the two loops, so these figures are not those of the census |
| Turns that would be alone | how many there are in a tick, for each [reason](threads.md#questions-before-a-turn) and each kind of entity, and in how many of them something really left the area |
| With several threads | an estimate of the tick with 2, 3, 4 and 6 threads. It is calculated from the measured time of each turn: in each round the alone turns come first, one after another, then the areas up to their next alone turn, the dearest one first. Threads that run at the same time slow each other down, by 10 to 25% on most machines. That is not in it, so add it to the part "in several areas at once" |
| Who takes the time | the dearest kinds of entities and chunks |
| Left the area | what reached an exit or a net, how often, and how far away it was. The list of those that no question had announced has to be empty before the engine may run, or each entry needs an answer |

Exits and nets are watched in all levels except the End. Alone turns, rounds and the estimate only count where a level has
several areas, because nothing is shared in the others.

### When areas run side by side

With another [form](threads.md#forms) than `count` nothing of the above is known, because nobody watches the turns. The same file and
the same command then say what the areas did, for the loop over the entities and for the one over the chunks. `/weft areas places`
shows where the dearest areas are at the moment, how many ms they take in a tick, and which entities are there. That is not in the
file, because it names places.

| Part | Meaning |
|---|---|
| The first lines | who runs the areas, or why one thread does everything, and how many [faults](threads.md#faults) there were |
| In a tick | shared loops, rounds, stops in them, turns that were alone, late calls, changes for the tables of the level |
| ms | the turns that were alone, the rounds, the dearest area in them, and all areas added up |
| % of the rounds a thread only waited | at the end, because another area had more to do, or for a late call |
| Why turns were alone | for each [reason](threads.md#questions-before-a-turn) |
| Calls in the middle of a turn | how many of each kind |

That takes two looks at the clock for each area in a round and for each turn that is alone.

## What they cost

Measured with 18 fake players. On a shared machine the same run can take twice as long as the one before, so these
figures do not come from a clock on the wall:

- Eight runs with both features on and off in turn: the server thread executed 62.77 million instructions per tick
  with them and 62.79 million without. That is no difference; runs with equal settings differ by up to 1.6%, so the
  cost is at most about 1% of the tick.
- With 900 animals and 300 hoppers as well, the flight recorder of the JDK found 0.12% of the server thread's samples
  in this code. That is 0.06 ms of a tick of 51 ms.
- All calls of such a tick counted and multiplied by the time that one call takes: 0.05 ms. A quarter of that is the
  search for areas, 0.2 ms after every 19th tick.

## Command

`/weft census` prints the last minute in readable form, `/weft areas` what the area count found since the start, and
`/weft features` the state of every feature. All need permission level 2 and work in the server console.

## Internet Redstone

The mod [Internet Redstone](https://modrinth.com/project/internet-redstone) lets a web request change the power of a
block. Version 1.2.0 does that on the thread of its web server, while the server thread ticks the same world. Chunks
and redstone are not made for two threads, so this can damage the world.

With this feature the thread of the web server hands the request to the server thread, waits until the work is done,
and sends the answer. The server thread never waits for the network. Requests are carried out in the order in which
they arrive, and the answers are the same as before.

One answer is new. If the server thread does not get to the request within 10 seconds
(`-Dweftfabric.internet-redstone.seconds=10`), for example because a tick is stuck, the answer has the status 503 and
nothing is changed, not later either.

Only version 1.2.0 is repaired, because only its code was read. With another version the feature is off, the log says so
once, and the mod works as it does without us.

## Tests

`python3 testkit/harness/testkit.py observe` starts a server with all mods and 6 fake players. It gets ticks stuck in
a command block, an entity and a chunk load and reads the reports, compares the census with `tick query`, and sends
web requests from inside the sandbox. Then a second server without the repair answers the same requests, and the
answers must be equal. `-Dweftfabric.internet-redstone-trace=true` logs the thread that changes the block: the web
server's thread without the repair, the server thread with it.

The area count has to leave the game alone and has to be right about the land:

- `machines --arms S,O --flag=-Dweftfabric.areas=true` and `parity` with the same flag compare the game with and without
  it, item by item and tick by tick.
- `verify`, and `load` with `--flag=-Dweftfabric.areas=verify`, compare the land with a complete new search after every
  change, and report a question that draws a random number or asks the level for a chunk.

What can run without Minecraft has unit tests in `runtime/src/test`.
