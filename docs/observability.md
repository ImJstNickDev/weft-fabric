# Seeing what the server does

Two features only watch: the **black box** explains a tick that does not end, and the **census** shows where the time
of normal ticks goes. A third one, **internet-redstone**, repairs another mod. None of them changes what the game
does. All are on by default, and each has a switch, see [architecture.md](architecture.md#features).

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

## What black box and census cost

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

`/weft census` prints the last minute in readable form, `/weft features` the state of every feature. Both need
permission level 2 and work in the server console.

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

What can run without Minecraft has unit tests in `runtime/src/test`.
