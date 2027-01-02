# weft-fabric 0.18.6+weft.2

The first version to install. It holds everything that was planned for `weft.1` (the loader itself) and `weft.2` (less
wasted work). The whole tick still runs on one thread, as in stock Fabric: threads come with `weft.4`.

For Minecraft 1.21.10 servers with Fabric Loader 0.18.6. Players change nothing. How to install it, and how to go back:
[install.md](https://github.com/ImJstNickDev/weft-fabric/blob/weft.2/docs/install.md). **Make a backup first.**

## What it does

With the same mods, the same farms and the same world, a tick takes less time. Nothing is calculated in a simpler way or
less often. What goes away is work whose result was known already or that nobody used:

- **Data packs and advancements.** Checks that saved a whole player or mob to read one tag, thousands of criteria asked
  again on every tick, selectors that walked over every entity of the world.
- **Mods of the pack.** Event listeners of Puzzles Lib, markers of Axiom, pipes of Automatic Sorter, Vehicle Upgrade.
- **Mobs.** Blocks around an entity that were looked up again and again, biome and structure questions while mobs spawn.
- **Chunks.** Chunks that were loaded from the disk in the middle of a tick again and again, templates of structures that
  were read and converted on the server thread while a player flew towards them, entities that were all asked at every step
  of every player.

Each of them has a switch, and a mode that also works out the vanilla result and compares. A mod update that no longer
fits switches off only what depends on it, with a line in the log.

It also repairs one thing: web requests of Internet Redstone now change blocks on the server thread. Before, they did so
from the thread of its web server, which can damage a world.

## How much

Measured with one modpack of about 270 mods and 94 data packs, on the same virtual machine, with synthetic players:

| | Stock Fabric | weft.2 |
|---|---|---|
| 25 players in one big base | 62 ms | 15 ms |
| 18 players far apart | 106 ms | 47 ms |
| 25 players far apart | 140 ms | 64 ms |
| 25 players with a network connection, 8 of them flying through the world | 168 ms | 49 ms |

Other packs will see other numbers. Most of what it removes comes from mods and data packs.

The goal of this project is less than 30 ms on average with 25 players who are far apart. That is not reached yet: it is what the
next versions are for.

## What was tested

Everything below ran with this very file, and nearly all of it next to stock Fabric Loader 0.18.6 with the same mods, seed
and commands. "Equal" means: after every tick both servers have the same blocks, block entities, entities, scheduled ticks,
random numbers, scores and statistics.

| Test | Result |
|---|---|
| A world with the whole mod list, 12,000 ticks | equal at every tick |
| Copies of areas from a world that people have built in for years, with 12 players, 6,000 ticks | equal at every tick |
| 110 machines in about 1,300 copies: clocks, pistons, sorters, hoppers, villagers, iron, raid, mob and plant farms, portals, and every duplication trick that stock Fabric allows. Inside of a chunk and across its borders, in all four directions, and 102 of them also with a restart in which the two servers swap their worlds | the same events in the same order |
| 1.1 million items with a number on them, moved by these machines, also while chunks unload, chests break and servers are killed | never more or fewer than on stock Fabric. None is doubled, except when a server is killed between two saves, and then the same ones on both |
| 751 million answers of the shortcuts, each compared with the answer of the original code | 0 different |
| What players get to see while they and hundreds of mobs move, 113,000 packets | the same packets in the same order |
| 58,190 classes of Java, the game, the loader and the mods with everything switched off | the same bytes as with stock Fabric, only classes of this project differ |
| A real client, 10 minutes in 23 places of a world | no kind of error that stock Fabric does not show |
| Installed on a copy of a server as install.md says, and back to stock Fabric | works both ways |

For the machines and the copied areas `asked-chunks` was off, because it keeps some chunks in memory for longer on purpose, see
below. The first line ran with one seed; builds of the days before ran with three.

**Not tested:** 24 hours without a break, and real people. So look at the log on the first evening.

## What is known to be different from stock Fabric

- A chunk that had to be loaded for a question twice within 10 seconds stays until nobody has asked for 10 seconds. Nothing
  in it ticks. Stock Fabric loads it again for every question.
- A chunk that nobody needs any more can leave one tick earlier, because our shortcuts ask for it less often. Nothing in it
  moves by then.
- Chunks at the same distance from a player may load in another order.

See [parity.md](https://github.com/ImJstNickDev/weft-fabric/blob/weft.2/docs/parity.md) for what is left alone on purpose, such as TNT and carpet duplication.
