# weft-fabric 0.18.6+weft.3

Less work for one thread. `weft.2` removed work whose result nobody needed. This version stops doing again in every tick what has
not changed since the last one. The whole tick still runs on one thread: threads come with `weft.4`.

For Minecraft 1.21.10 servers with Fabric Loader 0.18.6. Players change nothing. To update from `weft.2`, replace the files as in
[install.md](https://github.com/ImJstNickDev/weft-fabric/blob/weft.3/docs/install.md). **Make a backup first.**

## One thing changes in the game

**Mobs of the Overworld that are more than 32 blocks from every player sleep**, as on Paper servers. They only get older, and take a
full turn once per second. Only the distance sideways counts: mobs above and below a player stay awake, so a farm works as long as
somebody stands within 32 blocks of it, at any height.

- Always awake: villagers, golems, raiders, slimes, bees, bosses, everything in the Nether and in the End, and every mob of a mod
  that nobody has read.
- Awake as long as it lasts: mobs that fall, move, burn, were hurt, have a target, ride, hang on a leash, swim in a current, have a name or
  belong to somebody.
- `-Dweftfabric.far-mobs.range=64` makes the circle larger, `-Dweftfabric.far-mobs=false` switches it off.
- `/weft` shows how many are asleep.

Everything else gives the same results as stock Fabric, tick by tick.

## What is faster

- **Mobs near players.** A mob that stands still remembers what is around it until a block changes. "Is there a player, a villager, a
  wolf near me?" is answered without a search when there is none.
- **Spawning.** An attempt that cannot end with a mob is over before any block is read, with the same random numbers. The mob cap is
  kept up to date instead of counted.
- **Chunks.** The list of chunks near players, and the time that players have spent in them, are kept instead of made new.
- **Who sees whom.** Once per tick for each player, however often he moves, and only for what has moved. `/gamerule locatorBar false`
  now really costs nothing.
- **Block entities** that sleep are not visited.
- **Data packs.** Simple lines of functions run as Java.
- **Mods of the pack**: Puzzles Lib, Chisels & Bits, Carpet, Carpet TIS Addition, Better Archeology and Chunk Loaders do their checks for
  every mob or chunk in a shorter way.

Each has a switch, and a mode that compares wherever a second result is possible, as before.

## How much

Measured on one PC with a modpack of about 270 mods and 94 data packs, on copies of places from a world that people have built in for
years, with synthetic players. Both versions ran at the same moment, side by side:

| | weft.2 | weft.3 |
|---|---|---|
| 18 players far apart | 40 ms | 31 ms |
| 25 players in one big base | 10.3 ms | 7.4 ms |

Stock Fabric needs more than twice as long as `weft.2` for both, see the notes of that version.

## What was tested

Everything below ran with this very file, next to stock Fabric Loader 0.18.6 with the same mods, seed and commands. "Equal" means: after
every tick both servers have the same blocks, block entities, entities, scheduled ticks, random numbers, scores and statistics. The sleep
of far mobs changes the game on purpose, so it was off in these comparisons. It has two machines of its own, and it was on for a part of
the 256 million answers and for the speed. For the machines and the copied areas `asked-chunks` was off as well, because it keeps some
chunks in memory for longer on purpose.

| Test | Result |
|---|---|
| A world with the whole mod list, 3,000 ticks | equal at every tick |
| Copies of areas from a world that people have built in for years, with 12 players, 3,000 ticks | equal at every tick |
| 112 machines in about 1,300 copies: clocks, pistons, sorters, hoppers, villagers, iron, raid, mob and plant farms, portals, and every duplication trick that stock Fabric allows. Inside of a chunk and across its borders, in all four directions, and each of them also with a restart in which the two servers swap their worlds | the same events in the same order |
| 1.1 million items with a number on them, moved by these machines, also while chunks unload, chests break and players die | never more or fewer than on stock Fabric |
| 256 million answers of the shortcuts, each compared with the answer of the original code | 0 different |
| What players get to see while they and hundreds of mobs move, 125,000 packets | the same when the tick is over |
| 58,191 classes of Java, the game, the loader and the mods with everything switched off | the same bytes as with stock Fabric, only classes of this project differ |
| A real client, 10 minutes in 23 places of a world | no kind of error that stock Fabric does not show |
| A copy of a server updated from `weft.2` as install.md says, and then back to stock Fabric | it starts and stops cleanly each time, with no new kind of error |

**Not tested:** 24 hours without a break, a server that is killed between two saves (`weft.2` was), and real people.

## What is known to be different from stock Fabric

- Mobs of the Overworld far from every player sleep, see above. With `-Dweftfabric.far-mobs=false` they do not.
- Who sees whom is worked out once at the end of a tick. Who moves several times within one tick sees what is new there at its end
  instead of after each step. What a client knows when the tick is over is the same.
- As in `weft.2`: a chunk that had to be loaded for a question twice within 10 seconds stays until nobody has asked for 10 seconds, a
  chunk that nobody needs can leave one tick earlier, and chunks at the same distance from a player may load in another order.

[parity.md](https://github.com/ImJstNickDev/weft-fabric/blob/weft.3/docs/parity.md) says what is left alone on purpose, such as TNT and
carpet duplication.
