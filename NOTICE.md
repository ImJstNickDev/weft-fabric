# Licences and credits

weft-fabric is made of parts with different licences. The jar we release contains all of them,
so **the jar as a whole is licensed under GPL-3.0-only**.

| Part | Licence | Origin |
|---|---|---|
| `src/`, `minecraft/`, `junit/`, Gradle files from upstream | [Apache-2.0](LICENSE) | [FabricMC/fabric-loader](https://github.com/FabricMC/fabric-loader), tag `0.18.6` |
| `governance/`, `runtime/`, `testkit/`, `tools/`, `docs/` | [GPL-3.0-only](LICENSE-GPL-3.0.txt) | this project |

## Changes to upstream files

The Apache-2.0 files that differ from upstream are listed in
[`tools/upstream-touched.txt`](tools/upstream-touched.txt). CI fails if any other upstream file changes.
See the exact difference with `git diff $(cat tools/upstream-base.txt) -- src minecraft junit`.

## Credits

- [Fabric Loader](https://github.com/FabricMC/fabric-loader) by FabricMC: the loader this project is a fork of.
- [Weft](https://github.com/WeftMC/weft) by WeftMC (GPL-3.0): ideas and code for skipping needless work and for
  ticking separate areas on separate threads. Files derived from Weft say so in their header.
- [Paper](https://github.com/PaperMC/Paper) and [Moonrise](https://github.com/Tuinity/Moonrise) (GPL-3.0):
  Weft builds on them.
- [Lithium](https://github.com/CaffeineMC/lithium) (LGPL-3.0): we work next to it, and its game tests are one of our references.
- [Automatic Sorter](https://modrinth.com/project/JpDckhUf) by Luke Smith (MIT): `SorterNetwork` finds the filters in the order of this mod.
- [WorldThreader](https://github.com/2No2Name/worldthreader) (MIT): checklist of what breaks when dimensions tick in parallel.

## Not affiliated

weft-fabric is not an official Minecraft product. It is not approved by or associated with Mojang, Microsoft,
FabricMC or WeftMC. Do not report problems found with weft-fabric to those projects: open an issue here.

No Minecraft code, no Mojang mappings and no third-party mods are stored in this repository.
