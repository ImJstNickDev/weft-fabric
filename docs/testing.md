# How weft-fabric is tested

## Run modes

| Mode | Meaning |
|---|---|
| S | stock Fabric Loader |
| L | this fork with everything off |
| O | optimisations on, one thread, without `far-mobs`, which changes the game on purpose |
| F | the same with `far-mobs`, as on a real server; for measurements |
| D | one thread per dimension |
| R1, Rs, Rh, Rn | O with areas in the form `one`, `shuffled`, `hand` or `threads` ([threads](threads.md#forms)) |

The first three run the code for areas on one thread. A difference between R1 and Rs is a hidden dependency between areas; a
difference between Rh and Rn is a race.

## Tests

| # | Test | Modes | Passes if |
|---|---|---|---|
| 1 | Final bytes of every class with all mods | S, L | no unexplained difference |
| 2 | Repeatability with fixed seeds | S, S | 12,000 equal ticks with 3 seeds |
| 3 | State and packets on copied world areas | S, L, O | equal on every tick, plus 1 hour in verify mode |
| 4 | Redstone and farms ([checklist](parity.md#checklist)), 5 positions, 4 rotations | S, O, Rn | same list of events per tick, same yield |
| 5 | Threads against threads | O, R1, Rs, Rh, Rn | same hash per area and tick, 20 random orders, 2 and 4 threads |
| 6 | Duplication: numbered items, counts per type, borders, breaking during transfers, portals, death, saving during unload, forced stop, `kill -9` | S, O, Rn | 300,000 operations: no number twice, never more than expected, losses no higher than S |
| 7 | Statistics: spawning, growth, farm output | S, Rn | within 2% |
| 8 | A real client with all its mods for 30 minutes (`client`) | L, O, Rn | it stays connected, and neither log shows an error that S does not show |
| 9 | World opened by the fork, then by stock Fabric | L, O, Rn | same inventory |
| 10 | Load with 25 synthetic players that have a past (`load --history`, or `--recipes`) | S, O, Rn | mean at most 30 ms, p95 40, p99 50 |
| 11 | 24 hours with 25 synthetic players (`soak`) | O, Rn | 0 violations, 0 hidden errors, stable memory |
| 12 | Tests inside of a server, once alone and once with all mods (`ingame`) | O | every client has the same at the end of each tick |

What each release needs: `weft.1` tests 1, 2, 3 (S = L), 8 and 9. `weft.2` also 4, 6, 10 and 12 in mode O, `weft.3` the
same again. `weft.4` tests 4 to 12 in modes D and Rn. What a release really passed, and with which numbers, stands in its notes in
[releases](releases).

## One command for a new build

`testkit.py check` runs what a new build has to pass, side by side as far as the computer has room, and prints one line per
step: the machines (test 4, with the numbered items of test 6), verify mode on a test world and on land of a real world,
equal ticks on the test scenarios (3) and the tests inside of a server (12). On the real land it also fails if a feature has
switched itself off. With `--before OLD.zip` the old and the new build then run at the same time, each on half of the
processors, and the milliseconds per tick of both are printed.

`testkit.py check --areas` does the same for the engine for areas, with stock Fabric as the other server each time:

| Steps | What runs |
|---|---|
| `one`, `shuffled`, `hand` | the machines without a group, those with many items on their way, and those in two places at once (P) |
| `threads` | all machines, with the restart in the middle |
| `touches` | the same three groups as above in the form `one`, with the [search for races](#areas) |
| `stall`, `late calls` | the same three groups in the form `threads`, under pressure |
| `speed` | one thread and four area threads side by side on land of a real world, with 18 players far apart and with 25 in one base |

`--only` takes a regular expression for the names, for example `--only '^threads'` or `--only speed`.

## Areas

`machines` and `parity` take `--form one|shuffled|hand|threads`. Then the second server runs areas in this form. Every turn has
random numbers and entity numbers of its own, which go along when another thread makes a late call for it, and what happened is
written down for each machine or place on its own. So nothing in the comparison depends on which area was faster. In `shuffled`
every `--seed` is another order.

What belongs to no area, or to two of them, is free in its order. So a machine in several areas (group P) has to work, with
every numbered item there once and the same things counted in each of its places, but its hashes are not compared. `parity`
compares the places that the scenario keeps loaded. If monsters fill the limit for the whole server, an area hears one tick
later about those of other areas, so a place where they appear can then differ from stock Fabric. `--arms R1,S --form threads`
compares two forms with each other.

A run fails if no area ever ran beside another one, and if the engine gave up (`areas-stopped.txt`).

Mistakes between threads are rare, so there are two ways to provoke them:

- `machines --stall` (`hand`, `threads`): area threads now and then sleep for up to a millisecond, between two turns, before and
  after a late call, and before every lock of the game and of all mods.
- `machines --late-calls N`: one in N changes of a stack of items stops as at an exit, often between "take" and "put". Meanwhile the
  server thread takes the items of other areas away and brings them back. A turn that goes on when it should stand finds an
  empty chest and fills it, and then the numbered items are there twice. A turn that holds a lock is not stopped.

**The search for races**, `machines --touches` (`one`, `shuffled`, `hand`), needs no bad luck and only one thread. With `hand` that is an area
thread, so the code takes the same ways as with many of them. The agent gives every
field of the game and of all mods a mark with the round and the area that used it last. If two areas use the same field of the
same object between two rests, and one of them writes, several threads could do that at the same moment. The report shows the
field and the stacks of both areas, once per pair of places in the code. At the time of the second use the first area is long
gone, so if its stack is missing the run is repeated, and the field is followed from the start. It makes the turns about half
as fast.

- A collection of the JDK or of fastutil counts as one thing, and so does an array in a field.
- What happens at rest does not count: notes, late calls, alone turns. Two uses under the same lock do not count either.
- Thread locals are those of the area, as on a thread of its own.
- What was done to a collection before it came into a volatile field does not count: whoever finds it there sees all of it.
- It does not see volatile fields, atomic numbers and collections for several threads. These cannot break, but whoever reads, thinks
  and then writes can still be wrong. It does not see what only the code of a library below the game does, such as Netty or Gson.

What areas may share without an order stands with its reason in `testkit/sharedstate/fields.tsv`, in the rows with the treatment
`harmless`, `already safe`, `quiet` or `off`. A collection that no field holds needs such a row for each method that uses it. Everything else
that is found fails the run.

**The list of what is shared**, `shared-state`, asks what could happen, not what did. It starts one server with all mods, which writes
down the final code of every class. Then it goes from the turn of an entity, a spawn and a random tick through everything that they
can call, and lists each field that such code can change and that two areas could reach. Each needs a row in `fields.tsv` that says
why it is safe:

| Treatment | Why |
|---|---|
| own entity, own block entity, own chunk, own turn, own thread | it belongs to one of these, so to one area |
| per area, context | each area has one of its own ([threads](threads.md#what-each-area-has-for-itself)) |
| frozen, note, concurrent, lock | the four ways to share a table ([threads](threads.md#tables-of-a-level)) |
| access | the code asks for the thread, and an area thread gets the right answer |
| only at rest, alone turn, exit | whoever runs this code is alone |
| at start, constant after start | it is filled before the first fork |
| quiet, off | while somebody uses it the fork is undivided, or nobody uses it while areas are on |
| already safe | the game or the mod has made it for several threads |
| harmless | it may be shared, and the row says why |
| empty object, exception, never | nothing is ever in it, it only happens when the round ends anyway, or no server gets there |

The last column is a number for the code that somebody has read: the code that changes the field, for an "own" object also where it
comes from, and where the reason is about the callers also these. After an update of a mod or of the game some numbers are wrong.
Then the command prints the code and the row with the new number, and somebody has to read again. A `-` stands in rows that only the
search for races needs.

Two more tables belong to it. `stops.tsv` says where the walk through the code ends, for example at an exit, because from there on no
other area runs. `locks.tsv` is about the locks that the engine sets: `exit` names what must never be called inside of one, `lock` what
each one is for, `read` other code that is called inside and that somebody has read, and `without` code that needs no lock although it
touches the same things.

`--arm S` does the same with stock Fabric. Where both give the same number, nothing of ours has changed the code.

To measure: `measure --arms F --flag=-Dweftfabric.areas=true --flag=-Dweftfabric.areas.form=threads`. Every run folder is a copy, and
the test kit has accepted it for areas as well.

## Why stock Fabric needs help to be repeatable

Vanilla seeds every world and every entity from the clock, so two runs of the same save differ within a few ticks.
The test kit therefore runs the same Java agent and the same probe mod in both runs: they fix the seeds and the order
in which chunks finish loading, and write one hash per tick. The agent also records the SHA-256 of every class as it is
defined, which shows exactly which code differs between two loaders.

## Inside of a server

Unit tests run without mixins. What needs the real classes of the game with our mixins in them is in `testkit/ingame`, a
test mod. `testkit.py ingame` starts a server with Fabric API and this mod, or with the whole mod list (`--all-mods`). Only
LuckPerms is left out, because it throws out players who have not logged in over the network.

- **Who sees what** (`watched-entities`). Two copies of two empty levels get the same players and entities, with the same
  numbers, and then the same things happen in both at random: players walk, turn their heads, teleport, ride, die, leave,
  change the level or the view distance, look through the eyes of others; entities move, appear, disappear, ride each
  other or are hidden; chunks arrive late; a mod has an error when somebody begins to see something. In one copy the
  shortcuts run, in the other the game asks every entity, at each step and once more before the tick for those who have
  moved. Chunks have to come at once and in the same order. At the end of each tick every client must know the same about the
  same entities: place, rotation, passengers, data. The test also compares that with what the server believes, and now and
  then it looks whether the shortcut keeps something that is gone. The looks that `quiet-tracker` leaves out are in it as
  well.
- **The chunk of a holder** (`ticking-chunks`). Futures that are late, fail, come back or are replaced, and another thread
  that asks at the same time.

## Faults on purpose

`testkit.py faults --form threads` needs the mod of `testkit/faults`. In the middle of a turn it does everything that a turn must
never do: it changes a block of another area, runs a command, holds a lock while it waits, and so on. After each of these
[faults](threads.md#faults) the turn has to go on, everybody must have had exactly one turn, the rest of the loop must run in the
order of the level, and the next tick on one thread. The last one has to save the world and end the server with exit code 75. The
same server is then started again: with the file that the fault has left, without the consent of the owner, and with the command
that turns the areas off. Three more servers have an entity that cannot be saved, a tick that ends with an exception, and a turn
that never ends.

## A real client without a screen

`testkit.py client` takes an instance of PrismLauncher with the client of the pack, copies its mods and settings into the
run folder, and starts it on a display that exists only in memory. The processor draws the picture, so it needs neither a
graphics card nor a window. The console moves the player from place to place and gives him items, and keys and mouse
buttons are pressed at random: he walks, digs, builds, opens what stands in front of him and his own inventory. A client
with a few hundred mods always logs errors, above all without a network, so the test only counts kinds of errors that the
run with stock Fabric did not show. It keeps a picture of every place.

It needs `Xvfb`, and Mesa with its software renderer.

## Many hours

`testkit.py soak` fills a copy of a real world with fake players, who move on to the next place every five minutes, so that
chunks load, save and leave all the time. Stock Fabric runs first, for half an hour, to learn which errors this pack always
logs. The run with the fork fails if

- it shows a kind of error that stock Fabric did not show,
- it crashes, hangs for more than 5 seconds (`weft-fabric/stuck-*.txt`, except while it loads land that a player was just
  moved to), or does not stop cleanly at the end,
- what is left in memory after a full collection grows by more than 15% between the first look and the last one. The first
  look comes when every place has been visited.

Its result also lists every class of ours with the number of objects at each look, so a leak of our own is easy to find.

## Safety

Test servers run without network access and can only write to their own folder. Results from a real world, copied areas
and coordinates never enter this repository; `tools/privacy/privacy_check.py` stops commits that contain such data.
