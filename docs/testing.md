# How weft-fabric is tested

## Run modes

| Mode | Meaning |
|---|---|
| S | stock Fabric Loader |
| L | this fork with everything off |
| O | optimisations on, one thread |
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
| 8 | A real client for 30 minutes | L, O, D, Rn | no error |
| 9 | World opened by the fork, then by stock Fabric | L, O, Rn | same inventory |
| 10 | Load with 25 synthetic players that have a past (`load --history`, or `--recipes`) | S, O, D, Rn | mean at most 30 ms, p95 40, p99 50 |
| 11 | 24 hours with 25 synthetic players | O, Rn | 0 violations, 0 hidden errors, stable memory |

What each release needs: `weft.1` tests 1, 2, 3 (S = L), 8 and 9. `weft.2` also 4, 6, 10 and 11 in mode O.
`weft.3` tests 4 to 11 in modes D and Rn.

## Why stock Fabric needs help to be repeatable

Vanilla seeds every world and every entity from the clock, so two runs of the same save differ within a few ticks.
The test kit therefore runs the same Java agent and the same probe mod in both runs: they fix the seeds and the order
in which chunks finish loading, and write one hash per tick. The agent also records the SHA-256 of every class as it is
defined, which shows exactly which code differs between two loaders.

## Safety

Test servers run without network access and can only write to their own folder. Results from a real world, copied areas
and coordinates never enter this repository; `tools/privacy/privacy_check.py` stops commits that contain such data.
