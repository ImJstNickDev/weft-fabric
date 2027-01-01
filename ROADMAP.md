# Roadmap

Target: Minecraft 1.21.10, based on Fabric Loader 0.18.6. Versions are `0.18.6+weft.N`.

## Phase 0: test kit and baseline (in progress)

- [ ] Agent and probe: stock Fabric equal to itself for 12,000 ticks with 3 seeds, exclusions written down
- [x] Baseline with 6, 12, 18 and 25 synthetic players

## Phase 1: the loader, game unchanged → `weft.1`

- [x] Launch hooks behind one interface, everything off
- [x] Mixin inventory and conflict report
- [x] Final bytecode pass, checks before start, quarantine
- [x] Policy per foreign handler, rules file, list of handlers that must be present
- [x] Black box for stuck ticks, tick time per dimension, area and data pack
- [x] Web requests of Internet Redstone change blocks on the server thread
- [x] Opt-in file before an existing world is opened
- [ ] Every class of the game and of the mods identical to stock, apart from an explained list

## Phase 2: remove wasted work, one thread → `weft.2`

Identical results required for each item. The baseline decides the order.

- [x] Advancement criteria that are asked every tick
- [x] NBT checks that serialise a whole entity to read one tag
- [x] Event dispatch that rebuilds method handles on every call
- [x] Entity selectors that walk over every entity
- [x] Inventory and recipe criteria by item
- [x] Sorters that walk through all their pipes every few ticks
- [x] Blocks that every moving mob reads
- [x] Chunks that are loaded from the disk in the middle of a tick, again and again
- [x] Structure checks
- [x] Templates of structures that are read and converted on the server thread while chunks load
- [x] Players who move: every entity of the level is asked, and distances are worked out 32 chunks far
- [ ] Smaller items
- [ ] Same end state as stock on the test scenarios, one hour in verify mode

## Phase 3: threads → `weft.3`, off by default

Each step starts only if the previous one is clean and the numbers say it pays off.

- [ ] Ownership checks, still on one thread
- [ ] Helpers that only compute
- [ ] One thread per dimension
- [ ] Areas that do not touch, 2 to 4 threads

## Phase 4: hand-over

- [ ] 24 hours with 25 synthetic players
- [x] Installation guide

## Later

- [ ] Port to Minecraft 26.x (names are no longer obfuscated, Java 25), after 1.21.10 is finished
- [ ] Merge Fabric Loader 0.20.1 (newer Mixin and ASM)
