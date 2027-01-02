# Install weft-fabric on a server

For servers that run Minecraft 1.21.10 with Fabric Loader 0.18.6. Players change nothing.

## Before you start

- **Make a backup of the world, with the server stopped.** weft-fabric does not write new data formats, so you can go back
  to the normal loader at any time. But going back changes the program, it does not repair a world. Only a backup does.
- Java 21 or newer. Java 25 is a good choice, because it gets updates for years.

## Install

1. Stop the server.
2. Unpack `weft-fabric-<version>.zip` into the server folder, next to `server.properties`. It adds two files and
   replaces none:
   - `server-weft.jar`
   - `libraries/net/fabricmc/fabric-loader/<version>/fabric-loader-<version>.jar`
3. Start `server-weft.jar` instead of the jar that you start today. In a hosting panel that is the setting for the
   server jar file. Memory and other Java options stay as they are.
4. The first start stops at once, with exit code 78, and names the line that has to go into
   `config/weft-fabric/accepted-worlds.txt`. This is the reminder of the backup. Add the line and start again.

## Update from an older version

Stop the server, make a backup, and unpack the new zip in the same place. It replaces `server-weft.jar`. The folder of the
old version in `libraries/net/fabricmc/fabric-loader` can be deleted. Settings and accepted worlds stay as they are.

## Is it running?

The log has a line like `weft-fabric: 45 of 47 features are on`. Two are always off at first: `areas`, see the next part, and
`internet-redstone-trace`, which only writes a log. If another one is off, the lines below say which one and why, and
`weft-fabric/features.txt` has the details. `/weft features` shows the list in the game or in the console. After you add,
remove or update mods, look at that line once: a feature that does not fit a new version of a mod switches itself off.

## Several threads

Places of the world that are far apart can run on several threads. That helps when players are in different places, and does
nothing when all are in one base. It is off at first.

1. Stop the server and make a **new backup** of the world.
2. Add `-Dweftfabric.areas=true -Dweftfabric.areas.form=threads` to the Java options, before `-jar`.
3. Start the server. It still uses one thread, and the log prints a line with the name of the world. Put this line into
   `config/weft-fabric/accepted-worlds-areas.txt`, stop and start again.
4. `/weft areas` then says `Areas run side by side`. If it names a reason why not, for example a mod that nobody has read, one
   thread does everything, as before.

`-Dweftfabric.areas.threads=6` takes six threads instead of four. `/weft areas off` goes back to one thread at once, until the next
start; without the two options it stays that way. While the threads run, `/weft areas places` shows which places of the world cost most.
How it works, and what it means for each mod: [threads.md](threads.md).

## Go back

Stop the server, start the old jar again. The two files and the folders `config/weft-fabric` and `weft-fabric` can stay
or be deleted.

## If something goes wrong

| What you see | What it means |
|---|---|
| Exit code 78 | a world that nobody has accepted yet, see step 4 |
| Exit code 70 | Java refused code that weft-fabric had changed. The features behind it are written to `config/weft-fabric/quarantine.txt`, and the next start goes without them |
| Exit code 75 | only with [areas on several threads](threads.md#faults): something may be damaged, so the world was saved and the server stopped. Start it again, it then works with one thread. `config/weft-fabric/areas-stopped.txt` says what happened |
| A feature that you suspect | `-Dweftfabric.<name>=false` among the Java options switches it off; `config/weft-fabric/rules.toml` can do the same. `-Dweftfabric.all=false` switches off all of them, `-Dweftfabric.mode=off` everything that weft-fabric does |
| The server hangs for more than 5 seconds | `weft-fabric/stuck-<time>.txt` says what it was doing |

If you report a problem, please add the block from the log, `weft-fabric/features.txt` and, if there is one, the crash
report. Look through them first: a crash report can contain names of players and places in your world.
