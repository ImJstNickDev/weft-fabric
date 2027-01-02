# weft-fabric

A **server-side fork of [Fabric Loader](https://github.com/FabricMC/fabric-loader)** for Minecraft 1.21.10.
The goal is a Fabric server that loads the same mods as today, spends less time per tick, and can use more
than one CPU core, without changing how redstone and farms behave and without new duplication bugs.

> **[weft.4](docs/releases/weft.4.md) is the version to install.** It does much less work than stock Fabric, and mobs far away from
> every player sleep, as on Paper. Places that are far apart can run on [several threads](docs/install.md#several-threads), if you switch
> that on. Make a backup of your world first.

Players do not need anything: clients keep the normal Fabric Loader.

## Why a fork of the loader and not a mod

Mods change Minecraft through mixins, and any mod can undo or break the changes of another one.
A loader can see every mixin before it is applied and has the last word afterwards, so it can switch one of its
own features off cleanly instead of letting the server run half patched.

## Rules

1. The reference is a normal Fabric server with the same mods: same events, same order.
2. Remove wasted work first, on one thread, with identical results. Threads come after that, off by default.
3. Nothing in the same loaded area (redstone, pistons, scheduled ticks, entities, items, hoppers) ever runs at the same
   time. Only entities and random ticks of areas that do not touch may run side by side ([docs/threads.md](docs/threads.md)).
4. Never wait in the middle of an action. That is how threaded servers duplicate items.
5. Every optimisation has a switch, and a mode that also computes the vanilla result and compares.
6. No new data formats in the world, so you can go back to stock Fabric Loader.

What we deliberately do not take from Paper-based servers is written down in [docs/parity.md](docs/parity.md).

## Layout

| Folder | Content |
|---|---|
| `src/`, `minecraft/`, `junit/` | Fabric Loader 0.18.6, with changes in [very few files](tools/upstream-touched.txt) |
| `governance/` | mixin inventory, rules, final bytecode pass, checks before the game starts |
| `runtime/` | optimisations and tick threads (a mod nested in the loader jar) |
| `testkit/` | tools that compare this fork with stock Fabric Loader, tick by tick |
| `tools/` | repository checks |

How to install it: [docs/install.md](docs/install.md). Plan and progress: [ROADMAP.md](ROADMAP.md). How it is tested: [docs/testing.md](docs/testing.md). What it reports while
it runs: [docs/observability.md](docs/observability.md).

## Build

You need JDK 25 to run Gradle (stock Fabric Loader is built with it, so untouched classes come out byte for byte
identical) and a JDK 8 that Gradle can find.

```sh
./gradlew build
```

Contributors: run `git config core.hooksPath tools/hooks` once. The hooks stop commits that contain private data.

## Licence

GPL-3.0-only as a whole; the parts that come from Fabric Loader stay under Apache-2.0. See [NOTICE.md](NOTICE.md).

Not an official Minecraft product. Not approved by or associated with Mojang, Microsoft, FabricMC or WeftMC.
