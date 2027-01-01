# What the comparison leaves out

Everything else that the probe looks at has to be equal. A new entry needs the cause and the evidence, and it has to be
as small as possible. Making a cause repeatable in the agent or the probe is always better than an entry here.

## Light at the edge of the loaded region

*Left out:* the complete saved data of chunks that are loaded but do not tick. Their block changes, block entities,
entities, scheduled ticks and points of interest are compared like everywhere else.

*Cause:* ScalableLux 0.1.6 saves a section without light data as a section of zeros and reads it back as real darkness.
At the edge of the loaded region light then flows in from the next chunk, and how far depends on which neighbour was
finished first.

*Evidence:* two loads of the same world with stock Fabric: 12 of 1369 overworld chunks differed, all of them in the
outermost ring, and only in `SkyLight`. None of these chunks ticks.

## Order of awards within one tick

*Left out:* the order in which one tick grants several criteria to a player. The set per player and tick is compared,
and so is the progress of all advancements. The dates of the criteria are not compared.

*Cause:* the listeners of a criterion are in a `HashSet`, and their hash code contains addresses. Vanilla never promised
an order. The dates come from the clock.

*Evidence:* with stock Fabric, one player got the same recipes in the same tick in two runs, but in another order. The
probe now gives the listeners a hash code from their names, so the order is repeatable as well. A feature of the fork
may still change it.

## Content of complex item components, except every 20 ticks

*Left out:* in the quick look after every tick, an item counts with its type, its number, its slot and its simple
components. Of a complex component (enchantments, a container in a shulker box) only the presence counts.

*Cause:* speed. The full state every 20 ticks and at the end has the complete content of every container, entity and
player.

## Complete data of a chunk, except every 1000 ticks

*Left out:* each look at the full state takes the complete saved data of only one fiftieth of the chunks (blocks, light,
height maps, structures). All chunks are complete at tick 0 and after the last tick.

*Cause:* speed. Every block change that goes through `LevelChunk.setBlockState` is compared in its own tick. Code that
writes into a chunk section directly is found up to 1000 ticks later.

## Not looked at

- What is only in `level.dat`: game rules, boss bars, functions from `/schedule`, the timers of the dragon fight and the
  wandering trader. What they cause in the world is compared.
- Open menus and the item on the cursor of a player.
- Packets that go to players.
- Files and databases that mods write for themselves.
- The bytes of the saved region files.
- Numbered items in chunks that are not loaded and in the files of players who are away. They only count when they are back.
- Things without a number, for example a cart or a pipe that drops twice itself, in a run that is not repeatable.
- The log.
