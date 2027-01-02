# How weft-fabric is tested

## Run modes

| Mode | Meaning |
|---|---|
| S | stock Fabric Loader |
| L | this fork with everything off |
| O | optimisations on, one thread, without `far-mobs`, which changes the game on purpose |
| F | the same with `far-mobs`, as on a real server; for measurements |
| D | one thread per dimension |
| R1, Rs, Rn | areas one after the other in a fixed order, in a random order, in parallel |

R1 and Rs run the threaded code on one thread. A difference between R1 and Rs is a hidden dependency between areas; a
difference between Rs and Rn is a race.

## Tests

| # | Test | Modes | Passes if |
|---|---|---|---|
| 1 | Final bytes of every class with all mods | S, L | no unexplained difference |
| 2 | Repeatability with fixed seeds | S, S | 12,000 equal ticks with 3 seeds |
| 3 | State and packets on copied world areas | S, L, O | equal on every tick, plus 1 hour in verify mode |
| 4 | Redstone and farms ([checklist](parity.md#checklist)), 5 positions, 4 rotations | S, O, D, Rn | same list of events per tick, same yield |
| 5 | Threads against threads | D, R1, Rs, Rn | same hash per area and tick, 20 random orders, 2 and 4 threads |
| 6 | Duplication: numbered items, counts per type, borders, breaking during transfers, portals, death, saving during unload, forced stop, `kill -9` | S, O, D, Rn | 300,000 operations: no number twice, never more than expected, losses no higher than S |
| 7 | Statistics: spawning, growth, farm output | S, D, Rn | within 2% |
| 8 | A real client with all its mods for 30 minutes (`client`) | L, O, D, Rn | it stays connected, and neither log shows an error that S does not show |
| 9 | World opened by the fork, then by stock Fabric | L, O, Rn | same inventory |
| 10 | Load with 25 synthetic players that have a past (`load --history`, or `--recipes`) | S, O, D, Rn | mean at most 30 ms, p95 40, p99 50 |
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
