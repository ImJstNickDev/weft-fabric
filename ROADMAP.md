# Roadmap

Target: Minecraft 1.21.10, based on Fabric Loader 0.18.6. Versions are `0.18.6+weft.N`.

## Phase 0: test kit and baseline

- [x] Agent and probe: stock Fabric equal to itself for 12,000 ticks with 3 seeds, exclusions written down
- [x] Baseline with 6, 12, 18 and 25 synthetic players

## Phase 1: the loader, game unchanged → `weft.1`

- [x] Launch hooks behind one interface, everything off
- [x] Mixin inventory and conflict report
- [x] Final bytecode pass, checks before start, quarantine
- [x] Policy per foreign handler, rules file, list of handlers that must be present
- [x] Black box for stuck ticks, tick time per dimension, area and data pack
- [x] Web requests of Internet Redstone change blocks on the server thread
- [x] Opt-in file before an existing world is opened
- [x] Every class of the game and of the mods identical to stock, apart from an explained list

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
- [x] Same end state as stock on the test scenarios, and 751 million answers compared in verify mode

## Phase 3: less work, one thread → `weft.3`

The server does only what has changed since the last tick. All of it gives identical results, except for the first line.

- [x] Mobs far away from every player sleep, as on Paper. Farms with a player above or next to them work as before
- [x] "Who is near me" is answered without a search when the answer is nobody
- [x] Spawn attempts that cannot succeed end before any block is read, with the same random numbers
- [x] Mob counts and the list of chunks near players are kept instead of built in every tick
- [x] Who sees whom is worked out once per tick, and only for what has moved
- [x] Block entities that sleep are not visited
- [x] Hooks of other mods that run for every mob ask the shortest question first
- [x] Functions of data packs run as Java
- [x] One command that tests a build: `testkit.py check`

## Phase 4: threads → `weft.4`, off by default

Each step started only after the previous one was clean.

- [x] Areas of loaded chunks that do not touch, one after the other on one thread
- [x] The same in a random order
- [x] The same on 4 to 6 threads: mobs and chunks only, everything else stays on the server thread
- [x] Every shared field of the game and of the mods found by a program, and each one given a rule
- [x] Faults on purpose: the server notices each one, and goes back to one thread if it has to

## Phase 5: hand-over

- [ ] 24 hours with 25 synthetic players
- [x] Installation guide

## Later

- [ ] Port to Minecraft 26.x (names are no longer obfuscated, Java 25), after 1.21.10 is finished
- [ ] Merge Fabric Loader 0.20.1 (newer Mixin and ASM)
