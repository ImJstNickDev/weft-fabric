# Architecture

```
stock server.jar      server-weft.jar
       │                     │
       ▼                     ▼
 Fabric Loader  ──►  the same loader + LaunchHooks ──► governance (Java 21, inside the loader jar)
                                                            │  decides which features are on
                                                            ▼
                      Minecraft and mods  ◄── mixins ── runtime (mod nested in the loader jar)
```

## Loader side

`LaunchHooks` (in `governance/src/api`) lists every place where the upstream loader calls us. All of them are marked
`// weft-fabric` in the upstream files. With `-Dweftfabric.mode=off` the class does nothing and the runtime mod's mixins
are not registered.

`governance/` implements the hooks:

1. **Accepted worlds.** The first thing at every start. If the server would open an existing world (`level-name`,
   `--world`, `--universe`) that `config/weft-fabric/accepted-worlds.txt` does not name, it prints what to do and stops
   with exit code 78 before anything is opened. A world that the server creates itself is added as soon as it exists.
   Paths in the file start at the folder in which the game runs.
2. **Inventory.** Before any mixin config is registered, read every mixin of every mod from the mod's own files, without
   loading classes: targets, kind, priority, what is added, and for every handler its annotation with the names of the
   running game and the hash of its code. Mixins that a plugin adds later are taken in when Mixin reads them. Changes
   that a mod makes without Mixin are not in the list.
3. **Rules.** `config/weft-fabric/rules.toml` can leave out a config, a mixin or one handler, change its priority, and
   switch features. The file explains its own format. Every applied rule is logged, and so is every rule that matches
   nothing. With a mistake in the file no rule and no feature is used, and the log says in which line it is.
4. **Features.** Read the feature list of the runtime mod, combine it with switches, rules and quarantine, and check
   each feature as a whole (below).
5. **Final pass.** Bytecode changes that must hold whatever other mods do run after all mixins, in `applyMixins`. There
   is no such change yet: the gate does not need one.
6. **Gate.** Make the final classes, check them, decide, start (below).
7. **Handlers that must be present.** `required-handlers.txt` in the loader lists handlers of other mods that players
   rely on, for example the one behind string duping. If such a mod is installed and its handler is not called in the
   final class, the log has an error at every start.
8. **Reports.** One block in the log: features with state and reason, conflicts, rules, time used. Details are in
   `weft-fabric/features.txt` and `weft-fabric/mixins.txt`.

A problem in our own code never stops a server that would start without us, with one exception: if the JVM refuses
classes that we changed, the server writes all features behind them to `config/weft-fabric/quarantine.txt`, stops with
exit code 70, and starts without them the next time. If it cannot write that file, it goes on without them at once, so
that it does not stop at every start.

### The gate

It runs before the first class that an enabled feature changes is loaded, at the latest when the game starts. The start
of the game alone would be too late, because mods already use game classes in their pre-launch entrypoints: on one real
server with 348 mods, one of them loads `Level`, `ServerLevel` and `Entity` there. Only a class that a mixin plugin
loads while Mixin is still reading configs comes too early even for this. Its features go off.

1. Look for handlers of other mods in the methods that a feature bypasses.
2. Make the final bytes of every class that a feature changes, from the bytes before mixins.
3. Every handler of the feature must be in the final class, and every method it names must call it. If not, the feature
   goes off: Mixin forgets its mixins, and the classes are made a second time from the bytes before mixins. A guard
   field would be simpler, but this way a feature that is off leaves no trace in the code of the game.
4. Let the JVM check the code of each class in a class loader that is thrown away afterwards, so that nobody has used
   the class if the JVM refuses it. All features behind such a class go off, and the rest is made and checked again.
5. Tell `Features` the result. The class loader gets the prepared bytes when the game asks for the class.

All this happens under the lock of the mixin transformer, which Mixin also holds whenever it changes a class. Nothing in
there may load a class of the game: another thread can hold the lock of that class and wait for the transformer.

## Features

A feature is one optimisation that is on or off as a whole. The runtime mod declares them in `weft-fabric.features.json`:

```json
{
  "features": [
    {
      "name": "nbt-tags",
      "default": "on",
      "summary": "Reads scoreboard tags directly when a predicate asks for nothing else",
      "mixins": ["nbttags.NbtPredicateMixin"],
      "skips": "weftfabric.runtime.nbttags.Skipped",
      "needsMod": null,
      "needsVersion": null
    }
  ]
}
```

- `mixins` are class names below `weftfabric.runtime.mixin`. They are also listed in `weft-fabric.mixins.json`. A mixin
  that no feature names is not applied, and the log says so. A feature without mixins is possible.
- `skips` names a class that is never executed. Its code calls every method that the shortcut bypasses; lambdas and
  nested classes count too. For protected methods it extends the class of the game, and for methods that only the
  package of the game may call it uses an `@Invoker` of the feature, which counts as the method behind it. Because it is
  ordinary code, the compiler checks the names and the build remaps them. Methods that override the called ones, and
  private methods and lambdas that they use, are bypassed as well. So is every method that a handler of the feature can
  cancel, and for a feature with such a list every method that one of them wraps. These do not have to be named. If another
  mod has a mixin in one of these methods, the feature is off, and the log says which mod, handler and method. Handlers of
  our own other features are not looked at, so whoever writes a shortcut has to do that.
- Handlers of other mods in a bypassed method can be harmless for one feature. Those are listed, one per line, in
  `weft-fabric.reviewed.txt` of the runtime mod: feature, mod id, mixin class and handler, the first 16 hex digits of
  the SHA-256 of the handler, and the reason. The hash covers the code without debug information, the methods of the
  same mixin that it uses, all its annotations and the targets of the mixin. A mod update that changes any of this
  changes the hash, so the feature goes off until somebody looks at the handler again. Other classes of the mod that the
  handler calls are not part of the hash. The log contains the exact line to add.
- `needsMod` (optional) is a mod id: without that mod the feature is not wanted and nothing is logged.
- `needsVersion` (optional) is the exact version of that mod whose code somebody has read. With another version the
  feature is off, whatever the owner wants, and the log says so.
- `default` is `on` or `off`.

Order of decisions, the first that applies wins: quarantine, `needsVersion`, `-Dweftfabric.<name>=on|off|verify`,
`-Dweftfabric.all=on|off|verify`, `[features]` in `rules.toml`, `default`. `true` and `false` mean the same as `on` and
`off`. After that a feature still goes off if a bypassed method was changed by another mod in a way nobody reviewed, or
if one of its own handlers is missing from the final class.

Code asks `Features.isOn(name)` and keeps the answer in a `static final` field, so the JIT removes what is off.

### Verify mode

With `verify` the shortcut and the original code both run and are compared. The original result is used. The first
differences are logged with enough context to reproduce them, all are counted, and the count is printed when the server
stops. A test fails if the count is not zero.

`far-mobs` is the only feature that changes the game on purpose. There is nothing to compare, so with `verify` it is simply on. The
tests that compare with stock Fabric run without it.

## Rules for mixins of the runtime mod

- `required` is `false` and `require` is 0 everywhere, the config sets both: whatever is wrong with a mixin must lead to
  "feature off", never to a crash. The gate finds out what is missing.
- No `@Overwrite` and no `@Redirect`. Use `@Inject`, `@WrapOperation`, `@WrapMethod`, `@ModifyExpressionValue`.
- To change a handler that another mod put into a class of the game, name it with `@weft:handler(kind mod name)`, for
  example `@weft:handler(handler carpet getModifiedCapacity)`, and give the mixin a higher priority than that of the mod.
  Mixin renames handlers at every start, and its own patterns do not find them. The gate understands this selector.
- A handler is short: look at the `static final` switch, call a normal class. Logic lives outside `mixin` packages so
  it can be tested without Minecraft where possible.
- No new data formats in the world and no changed packets.
- Keep the original order of side effects. When in doubt, call the original.
- A shortcut also owes the side effects of what it leaves out. Verify mode cannot notice a missing one, because it runs
  the original as well; the machines can (`testkit.py machines --arms S,O`). These are known:
  - Saving an entity draws the offers of a villager who has just taken a job (C8), and it writes down the backpack that a
    player wears in a second place (E9). In both cases `nbt-tags` lets vanilla save.
  - The walk of a sorter loads chunks and looks into chests that nobody has opened yet, and how far it gets depends on the
    items (E10, E11). `sorter-network` only takes over while there is nothing like that in the whole network.
  - Whoever loads the chunk in which a structure begins also loads its points of interest, and they stay until the server
    stops (D13). `structure-starts` leaves out the chunk, but not the points.
- Shared state is per level or per player, never a plain static collection.
- Names are Mojang names. Code derived from Weft says so in the file header, with the original path.

## Files in the server folder

| Path | Content |
|---|---|
| `config/weft-fabric/rules.toml` | rules and switches, written once with comments and never changed by us |
| `config/weft-fabric/quarantine.txt` | features that produced invalid code; delete a line to try one again |
| `config/weft-fabric/accepted-worlds.txt` | worlds the owner agreed to open with this fork |
| `weft-fabric/mixins.txt` | every mixin of every mod |
| `weft-fabric/features.txt` | every feature with its state, reason, classes and bypassed methods |
| `weft-fabric/` | all reports, also black box and tick census; safe to delete |
