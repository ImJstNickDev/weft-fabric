# Synthetic players

Players for load tests that speak the real protocol of Minecraft 1.21.10 (773). They log in, take part in Fabric's
registry sync, load chunks, confirm teleports, walk, fly, hit things and use their inventory, so the server does the
same work as for real players. One Python process runs all of them; it only needs the standard library.

## Measure a server

```sh
python3 testkit/harness/testkit.py load --arm S --players 25 --spread near --minutes 2
python3 testkit/harness/testkit.py load --arms S,O --rounds 5 --spread far
python3 testkit/harness/testkit.py load --arms S,O --world /path/to/world --places places.json --travellers 8
```

| Option | Meaning |
|---|---|
| `--arm`, `--arms` | run mode of [docs/testing.md](../../docs/testing.md), or several to compare |
| `--rounds` | how often each mode runs; the order alternates |
| `--spread` | `near`: one group; `far`: groups of 5, 1,000 blocks apart; `dimensions`: three groups in three dimensions |
| `--minutes` | measured time. Start, arrival and warm-up take about two more minutes |
| `--world` | `flat`, `generated` or a world folder, which is copied |
| `--places` | a list like `[{"dimension": "overworld", "x": 0, "y": 70, "z": 0}]` in JSON: real places on the land of `--world`, one for each player. Then everybody stays there as if at home, and `--spread` means nothing |
| `--travellers` | how many of them travel instead, see below. They take the last places that have enough land around them |
| `--recipes` | the players know all recipes, see [Players with a past](#players-with-a-past) |
| `--history` | player data from `anonymise.py`, see the same place |
| `--fakes` | Carpet fake players in addition: they cost criteria and mob AI but have no connection. Land that is not flat has room for 26 |
| `--flag`, `--jfr` | an extra JVM flag such as `--flag=-XX:+UseZGC`; a Java Flight Recorder file of the measured time |

What happens: the server starts, the players join one after the other, go to their places and wait until all chunks have
arrived. They play for a minute, and until the server runs at 20 ticks per second or does not become faster any more.
Then the measurement starts. The command fails (exit code 1) if a player cannot join, is lost, moved back, dies or
misses a chunk, if the console shows a movement warning or a packet error, if the server does not stop with exit code 0,
or if ticks are longer than test 10 allows. A server that stands still for a second also moves flying players back, real
ones too.

Everything is written to `results/` in the private folder: the length of every tick, and for every player how many
packets of which kind it got and sent, with their size. Where the content does not depend on players and mobs, there is
also a digest of it; lists that the server sends in random order are sorted first. With two rounds or more, the
comparison names the kinds of packets whose content depends on the mode. Chunks have no digest, because an anti-xray mod
puts other random ores into them each time.

### How to read the numbers

- `tick` is what `/tick query` calls the time per tick. `all of the thread` also contains packets and chunk tasks that
  the server thread handles between two ticks. Work that only moves from one to the other is not saved.
- The length of every single tick comes from the server itself, through the debug subscription that vanilla has for its
  F3 charts. No mod and no agent is needed. The first player is operator for that reason.
- One run says little. Other programs, the JIT compiler and random mob spawning change the result more than most
  optimisations do. Compare modes with `--rounds 5` or more and believe a difference only if it has the same direction
  in every round. By chance alone that happens in one of 4 lines after three rounds, and in one of 16 after five.
  `--arms S,S` shows how large the differences are when there is nothing to compare.

## What the players do

Each group consists of two who stand, two who walk and one who flies.

| Behaviour | |
|---|---|
| stand | looks around; swings, attacks a mob that stands there for this purpose, uses a spyglass, changes the slot, closes the inventory, drops and picks up an item, places and breaks a block |
| walk | up and down a lane of 48 blocks, looks around, a few of these actions |
| fly | in creative mode on a circle of 128 blocks, so chunks are loaded and sent all the time |
| stay | at a real place (`--places`): looks around, swings, uses a spyglass, changes the slot, closes the inventory |
| travel | flies high above everything on a circle of up to 800 blocks, 32 blocks per second as with an elytra and rockets. The circle is chosen so that all land in view is already saved, so nothing is generated. This is what loading, sending and saving chunks costs |

What a player does depends only on a fixed seed, its number and its tick. Only the id of the mob it hits and the answers
to what the server asks differ between two runs. It is always night, so monsters fill the mob cap. Players cannot be
hurt, and mobs cannot destroy the ground.

## What they are not

- They do not check what the server sends. A wrong block or a broken item stack goes unnoticed; that needs a real
  client.
- They say that they understand the data of every mod on the server (see below) and get it, but send nothing to mods.
  Two parts of Fabric API that need an answer with the content of a mod list, attachment sync and custom ingredients,
  are not announced.
- They ignore knockback, do not fall, swim, ride, trade or open chests.
- The server runs in offline mode, so its network threads have nothing to encrypt.
- Without a past they are cheaper than real players, see below.

## Players with a past

New players have every advancement still open. The server checks some of them in every tick, which took 41 to 53 % of
its main thread in our recordings. But the data of new players is small, and that hides a larger cost: data packs in the
current mod list make the server write out whole players in every tick to look for a tag, for advancements and for
selectors in functions. That is 6 kB for a new player and 314 kB for one who knows all recipes. With `--recipes` ticks
are several times as long as without. Measure both, or use the files of a real world:

```sh
python3 testkit/client/anonymise.py /path/to/world /path/to/history
python3 testkit/harness/testkit.py load --history /path/to/history
```

This takes `playerdata`, `advancements` and `stats` of a real world and writes them for the synthetic players: progress
of advancements, statistics (two digits), recipes, scoreboard tags, and the inventory with enchantments and full boxes.
Nothing else is copied, so positions, ids, custom names, books, maps, player heads and the data of mods are left out.
Names of advancements, tags and items are kept only if at least three players have them and no known player name is part
of them (one of up to four letters only counts as a word of its own). The known names come from `usercache.json` and
`whitelist.json` next to the world folder, so copy these too. A nickname that is in no such file is not noticed. The
result still belongs to real people: keep it outside of the repository, as the script demands.

## How it works

- **Network.** A test server has a network of its own with nothing but loopback. The players join that network
  (`network.py`) instead of opening a way into it, so neither side can reach anything else.
- **Mods.** Some mods refuse a client that does not announce their channels, and most send data only to clients that do.
  The harness starts a server once for each set of mods, reads the registered channels from its memory (`channels.py`)
  and keeps the list in the private folder. Channels that are also used before play are left out, because the server
  then expects a handshake that these players do not take part in.
- **Packets.** Unknown packets are skipped by their length. Compressed ones are opened only as far as the id, unless the
  content is needed.

For another version of Minecraft: replace the lists in `packets.py` with those the server prints (the file says how),
compare the layouts used in `connection.py`, `player.py` and `contents.py`, and run the tests and one load test.

```sh
cd testkit/client && python3 -m unittest
```
