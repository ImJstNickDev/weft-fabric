# weft-fabric 0.18.6+weft.4

Areas of the world that are far apart can run on several threads. **This is off until you switch it on.** Without the switch this
version does what `weft.3` does, and crowds of mobs cost a little less.

For Minecraft 1.21.10 servers with Fabric Loader 0.18.6. Players change nothing. To update from `weft.2` or `weft.3`, replace the
files as in [install.md](https://github.com/ImJstNickDev/weft-fabric/blob/weft.4/docs/install.md). **Make a backup first.**

## Who gains something

| Measured on one PC (8 cores), a modpack of about 270 mods | one thread | four threads |
|---|---|---|
| 18 players far apart | 26.5 ms | 15.4 ms |
| 6 players in six places | 9.4 ms | 7.1 ms |
| 25 players in one big base | 6.7 ms | the same |

What stands close together always runs on one thread, in the order of the game. So threads help when players are in different
places, and do nothing for a single base. More than four threads bring little.

## How to switch it on

1. Make a **new backup** of the world.
2. Add `-Dweftfabric.areas=true -Dweftfabric.areas.form=threads` to the Java options of the server, before `-jar`.
3. Start the server once. It still works with one thread, and the log prints a line with the name of your world. Put this line into
   `config/weft-fabric/accepted-worlds-areas.txt` and start again.
4. `/weft areas` shows what the threads do. `/weft areas off` ends it at once, until the next start.

To see the speed use F3+2, `/log tps` of Carpet, `/tick query` or spark. While somebody listens to another logger of Carpet, such as
`/log mobcaps`, everything runs on one thread.

To go back, take the two options away. The world stays a normal world.

## What runs on the threads, and what never does

- **On the threads:** mobs and other entities, natural spawning, random ticks such as growing plants. Each area on one thread at a
  time, and two areas are always at least 64 blocks without loaded land apart.
- **Never beside anything else:** redstone, pistons, hoppers and all other block entities, players, commands, functions of data
  packs, portals, saving.

Before each turn the engine asks whether it could reach anything outside of its area: a player, a portal, an owner far away. Then
everybody waits and the turn runs alone. If it changes somebody in another area, it comes after all turns there, however slow that
thread is. Nobody reads something, waits, and writes it back later. That is how other threaded servers duplicate items.

**If a turn does what nobody expected**, for example a skeleton looks for a player who was just teleported far away, all others
wait until this turn is over. The log says it once for each kind of mob. Only if something in the world may be wrong the server saves
everything and stops with exit code 75, so that whatever watches it starts it again. From then on it works with one thread. The
reason is in `config/weft-fabric/areas-stopped.txt`, and when you delete this file the threads come back.

**Mods:** the threads are made for one modpack. They only run if every mod on the server is one of those that were read for this,
in exactly that version. With another one everything stays on one thread, and the log names it. The same can happen if the server
has only a part of them; then `/weft areas` says that the feature is off, and `weft-fabric/features.txt` why. [threads.md](https://github.com/ImJstNickDev/weft-fabric/blob/weft.4/docs/threads.md)
explains how it all works.

## Also new

- While the threads run, `/weft areas places` shows which places of your world cost most, with the mobs that stand there. Often it is
  one farm.
- A mob in a crowd finds those whom it pushes without asking everybody around.
- A ticket that runs out while another one keeps the chunk loaded costs nothing.
- Chunks always get their turns for spawning and random ticks in the order of the game. In `weft.3` it could be another order for a
  while, after a chunk nearby had come or gone. That only changed which chunk got which random numbers.

## What was tested

Everything was compared with stock Fabric Loader 0.18.6 with the same mods, seed and commands. The tests with the threads ran with
this very file. Those with one thread ran with a build that only differs from it in one source file of the engine, which is
not used there.

**With the threads**

| Test | Result |
|---|---|
| 127 machines at the same time in different areas: one area after the other, in random order, handed from thread to thread, on four threads, with threads that are slowed down on purpose, and with stops in the middle of moving an item. 105 million turns of entities and chunks beside other areas | all 793 copies work as on stock Fabric, and what belongs to one area is equal at every tick |
| 1.9 million items with a number on them, moved by these machines while areas meet, part and are unloaded | none lost, none twice, none in another place |
| Copies of areas from a world that people have built in for years, with 12 players, 3,000 ticks, four threads | equal at every tick |
| A search for races in the same machines: every field and list of the game and the mods remembers which area used it last | no two areas use the same one without a rule |
| A program reads 34,000 classes of the game and the mods and lists what two areas could share | all 773 entries have a rule |
| A model of a few villages with mobs that walk, trade and travel, in 16,000 versions, on one, two and three processors | with any number of threads the same as with one |
| Mistakes made on purpose: errors in the middle of a turn, changes in a foreign area, turns without an end, entities that cannot be saved | the server notices each one. If the world could be wrong, it saves everything and starts again with one thread |
| 25 fake players who are carried to another place every minute, half an hour | no fault, the threads still run at the end, and no kind of error that stock Fabric does not show |
| A real client, 10 minutes in 23 places of a world | no kind of error that stock Fabric does not show |
| A copy of a server updated from `weft.2` as install.md says, threads on, threads off, and then back to stock Fabric | it starts and stops cleanly each time, with no new kind of error |

**As you get it, with one thread**

| Test | Result |
|---|---|
| A world with the whole mod list, 3,000 ticks | equal at every tick |
| Copies of areas from a world that people have built in for years, with 12 players, 3,000 ticks | equal at every tick |
| 131 machines in more than 1,500 copies: clocks, pistons, sorters, hoppers, villagers, iron, raid, mob and plant farms, portals, and every duplication trick that stock Fabric allows | the same events in the same ticks, and the same items at the end, also after a restart |
| 1.4 million items with a number on them, moved by these machines, also while chunks unload, chests break and players die | never more or fewer than on stock Fabric |
| 260 million answers of the shortcuts, each compared with the answer of the original code | 0 different |
| What players get to see while they and hundreds of mobs move, 125,000 packets | the same when the tick is over |
| 58,206 classes of Java, the game, the loader and the mods with everything switched off | the same bytes as with stock Fabric, only classes of this project differ |

**Not tested:** 24 hours without a break, and the threads with real people. So far real players have only used `weft.2`, since
2 January 2027. Leave the threads off if you cannot go back to a backup.

## What is known to be different from stock Fabric

With the threads on, in addition to what the notes of [weft.3](https://github.com/ImJstNickDev/weft-fabric/blob/weft.4/docs/releases/weft.3.md)
list:

- The order in time between two areas, and with it random numbers and the numbers of new entities. Inside an area the order is the
  one of the game.
- If chunks of two areas are close to the same player, a few more mobs than his limit can appear in one tick.
- While the threads run, loot takes its random numbers from the turn and not from the saved sequence of the world.
