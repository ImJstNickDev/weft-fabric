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
5. **Final pass.** Some changes must also reach what other mods put into a class. A feature declares them, and they are
   made after all mixins ([below](#changes-of-the-final-code)).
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
server with 348 mods, one of them loads `Level`, `ServerLevel` and `Entity` there. Two kinds of classes come too early even
for this: what a language adapter loads before there are any mixins, and what a mixin plugin loads while Mixin is still
reading configs. Features that change such a class go off.

1. Look for handlers of other mods in the methods that a feature bypasses.
2. Make the final bytes of every class that a feature changes, from the bytes before mixins: first all mixins, then the
   final pass for the features that are on.
3. Every handler of the feature must be in the final class, and every method it names must call it. When all classes are
   made, every number that the feature declares for the final code must be right. If not, the feature goes off: Mixin
   forgets its mixins, and the classes are made a second time from the bytes before mixins, without its final changes. A
   guard field would be simpler, but this way a feature that is off leaves no trace in the code of the game.
4. Let the JVM check the code of each class in a class loader that is thrown away afterwards, so that nobody has used
   the class if the JVM refuses it. All features behind such a class go off, and the rest is made and checked again.
5. Tell `Features` the result. The class loader gets the prepared bytes whenever the game asks for the class, also a
   second time: loading a class can fail, for example with a full stack, and then it is tried again.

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
      "shared": [],
      "skips": "weftfabric.runtime.nbttags.Skipped",
      "needsMod": null,
      "needsVersion": null
    }
  ]
}
```

- `mixins` are class names below `weftfabric.runtime.mixin`. They are also listed in `weft-fabric.mixins.json`. A mixin
  that no feature names is not applied, and the log says so. A feature without mixins is possible.
- `shared` (optional) are classes in the same package that declare [changes of the final code](#changes-of-the-final-code).
  They look like mixins, but `weft-fabric.mixins.json` does not name them.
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
- `mods` (optional) is what the feature has for single mods: a list of objects with `mod`, `version`, `code`, and lists
  `mixins` and `shared` of its own, which may be empty. Without the mod they do not exist. `code` is the first 16 hex digits
  of a SHA-256 over the names and bytes of all classes of the mod, without the jars inside of its jar. If the mod has other
  code, the whole feature is off, and the log says which code it has.
- `default` is `on` or `off`.

Order of decisions, the first that applies wins: quarantine, `needsVersion`, `-Dweftfabric.<name>=on|off|verify`,
`-Dweftfabric.all=on|off|verify`, `[features]` in `rules.toml`, `default`. `true` and `false` mean the same as `on` and
`off`. After that a feature still goes off if a bypassed method was changed by another mod in a way nobody reviewed, if
one of its own handlers is missing from the final class, or if the final code is not as the feature declares it.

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

## Changes of the final code

A mixin changes what the game does in one method. That is not enough for a field that two threads would share: handlers
that other mods put into the class use it too, and if it is not private, so do other classes. For [threads](threads.md)
there are five changes that are made after all mixins. An annotation of `SharedState` above a `@Shadow` member asks for one.
The examples are short, but the numbers are those of the real server.

**CONTEXT**: every read and every write of the field becomes a call of a static method of ours, in all classes of the game
and of all mods.

```java
@Mixin(Level.class)
abstract class LevelShared {
	@Shadow
	@SharedState.Context(by = Luck.class, read = "value", reads = 6, write = "value", writes = 4)
	protected int randValue;
}

public final class Luck {
	public static int value(Level level) {
		Here here = Here.get();
		return here == null ? ((LevelAccess) level).weft$randValue() : here.randValue;
	}

	public static void value(Level level, int value) { … }
}
```

A constructor writes too, and then our method gets an object that is not complete yet. If the field is `final`, what its
constructor puts into it stays and does not count. Without `write` there must be no write.

**THREAD**: `Thread.currentThread()` in this method, and in lambdas and handlers that belong to it, becomes a question to
`static Thread asking(Level level)`.

```java
@Shadow
@SharedState.Thread(by = Access.class, method = "asking", count = 1)
public abstract BlockEntity getBlockEntity(BlockPos pos);
```

**LOCK**: the method becomes `synchronized`, so it locks its object, or its class if it is static. Handlers of mods run
inside. `handlers` is the number of methods that mods put into this method, so that somebody has read them: foreign code must
not take another lock in there. Other methods that it calls are not looked into, and a method of a subclass that overrides it
needs a declaration of its own.

```java
@Shadow
@SharedState.Lock(handlers = 0)
private static BlockState getNewStateWithProperties(Map<BlockState, BlockState> map, BlockState state, Supplier<BlockState> supplier) {
	throw new AssertionError();
}
```

**REPLACE**: whatever is put into the field goes through `static T safe(T original)` first, which can return another
object. `T` is exactly the type of the field: for a field that is declared as `HashMap`, the other object has to be one too.
Usually the constructor or the static initialiser does this once, but some mods do it again later. Look at every place: only
the field gets the other object, so code that also keeps the original in a local variable goes on with the wrong one.

```java
@Shadow
@SharedState.Replace(by = Tables.class, method = "safe", count = 1)
final Set<UUID> knownUuids;
```

**CHECK**: `static void beforeWrite(Entity entity)` is called before every write. It is for test builds.

```java
@Shadow
@SharedState.Check(by = Guard.class, method = "beforeWrite", count = 2)
private Vec3 position;
```

How to write a declaration:

- One class for each class of the game or of a mod, called `…Shared`, in the package of the mixins of its feature. The
  feature names it under `shared`, a nested class as `areas.TablesShared$OfScoreboard`. It may still be empty. Nobody ever
  loads it: the loader reads it from the jar. It looks like a mixin because the build then gives every name the form that
  it has in the running game, also for private members.
- Our methods are `public static`, in a public class outside of the mixin packages. The first parameter is the object,
  with the type of its class or `Object` if that class is hidden. For static members it is left out.
- For a class of a mod write `@Mixin(targets = "some.mod.Ledger", remap = false)` and `@Shadow(remap = false)`, and
  `@Pseudo` if the compiler does not know the class. A field that a mod adds to a class of the game gets
  `@Shadow(remap = false)` too. The compiler warns that it cannot find it, which is right.
- To get a number, write 0 and start a server with all mods: the log and `features.txt` name every place that was found.
  Look at each of them before you write the number down. Mods count, our own mods and the tools of the test servers do
  not: their code is changed like all other code, but a test must not need other numbers than the real server.
- Two places keep the real field: the class named with `by`, and the mixins of the same feature. So `LevelAccess` above is
  an `@Accessor` of the feature, or an interface that a mixin of the feature adds. Give such a method a name with `weft$`:
  if another mod brings the same accessor, Mixin keeps only one, and that one may be changed. An interface that is no mixin
  itself lies outside of the mixin packages. Otherwise Mixin refuses to load it, and the server does not start.

If a number is wrong, a class or a member is missing, a class was loaded too early or the JVM refuses the code, the whole
feature stays off, nothing of it is in the game, and the log says which declaration it was and what was found where. Two
declarations cannot replace the same place, but one CHECK or REPLACE can come before a CONTEXT.

If a feature that is on declares a field, the loader looks into every class file of the game and of all mods for users of
it, because a field can be public, or a mod can make it accessible. So nobody has to keep a list of them. It only reads the
list of names at the start of each file, which takes one to two seconds for 77,000 classes on 8 cores. The classes that it
finds are made before the game starts, like the targets of mixins: for CONTEXT all that use the field, for REPLACE and CHECK
only those that write it. A field like `Level.random`, which 190 classes read, is therefore better replaced.

Out of reach stay reflection, handles that a mod makes while the game runs, classes made while the game runs, and code that
a mod loads from an archive of its own. Four things switch the feature off: a class inside of a mixin that uses the field,
a handle in a class file, like the fields in `toString` of a record or `Thread::currentThread`, a CONTEXT or CHECK for a
field that is set before the constructor calls `super()`, as in many nested classes, and a lock for a method of an interface.

## Helper threads

`weftfabric.runtime.crew.Crew` cuts work into parts and lets a few threads of its own do them. The server thread hands the
work out, does parts itself and goes on when the last one is done, so for the rest of the game nothing has happened at the
same time. `-Dweftfabric.threads=N` is the number of threads that work together, the server thread included. Without it
the server thread does all parts, with the same result. More than four bring little here, and the game, the network and
the garbage collector need processors too.

A part

- only reads what belongs to the game, and only writes to objects that nobody else sees yet,
- never asks for a chunk with `Level.getChunk`: that waits for the server thread, which waits for the part,
- never draws random numbers and never calls code of a mod that nobody has read. So the `skips` class of the feature also
  names the methods of the game that the parts call, although they are not left out. The gate only sees mixins: if a mod
  has a mob of its own that overrides one of these methods, somebody has to look at it.

The server thread puts the results together in the order in which the original would have found them. If a part fails or
has not ended after ten seconds, the original does the work from then on, and the log says so and where the helpers were.
In verify mode that counts as a difference.

To wake the helpers costs about as much time as 20 sections or 60 chunks take, so a part should have more than that. In
verify mode the parts are much smaller, because the test worlds are small and one part alone would not test any threads.

## Files in the server folder

| Path | Content |
|---|---|
| `config/weft-fabric/rules.toml` | rules and switches, written once with comments and never changed by us |
| `config/weft-fabric/quarantine.txt` | features that produced invalid code; delete a line to try one again |
| `config/weft-fabric/accepted-worlds.txt` | worlds the owner agreed to open with this fork |
| `config/weft-fabric/areas-mods.txt` | mods that nobody has read and that the owner accepts for [areas on several threads](threads.md#unknown-mods) |
| `config/weft-fabric/accepted-worlds-areas.txt` | worlds in which [areas](threads.md#forms) may run side by side |
| `config/weft-fabric/areas-stopped.txt` | why areas do not run side by side any more; delete it to let them run again |
| `weft-fabric/mixins.txt` | every mixin of every mod |
| `weft-fabric/features.txt` | every feature with its state, reason, classes, changes of the final code and bypassed methods |
| `weft-fabric/` | all reports, also black box, tick census and area count; safe to delete |
