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

1. **Inventory.** Before any mixin config is registered, read every mixin of every mod: target class, kind, target
   method, priority, `require`, `cancellable`. Written to `weft-fabric/mixins.txt` in the server folder.
2. **Rules.** `config/weft-fabric/rules.toml` can leave out a config, a mixin or one handler, change its priority, and
   switch features. Every applied rule is logged, and so is every rule that matches nothing.
3. **Features.** Read the feature list of the runtime mod, combine it with switches, rules and quarantine, and check
   each feature as a whole (below).
4. **Final pass.** Bytecode changes that must hold whatever other mods do run after all mixins, in `applyMixins`.
5. **Gate.** After pre-launch and before the game starts: prepare the protected classes, check them, decide, start.

A problem in our own code never stops a server that would start without us, with one exception: if a class that we
changed does not verify, the server stops, writes the feature to `config/weft-fabric/quarantine.txt`, and starts without
it the next time.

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
      "needsMod": null
    }
  ]
}
```

- `mixins` are class names below `weftfabric.runtime.mixin`. They are also listed in `weft-fabric.mixins.json`.
- `skips` names a class with a static method `methods(...)` that is never executed. Its body calls every method that the
  shortcut bypasses. Because it is ordinary code, the compiler checks the names and the build remaps them. If another
  mod has a mixin in one of these methods, the feature is off, with one log line that says which mod and which method.
- Handlers of other mods in a bypassed method can be harmless for one feature. Those are listed, one per line, in
  `weft-fabric.reviewed.txt` of the runtime mod: feature, mod id, mixin class and handler, the first 16 hex digits of
  the SHA-256 of the handler's code, and the reason. A mod update that changes the code changes the hash, so the feature
  goes off until somebody looks at the handler again. The log line contains the exact line to add.
- `needsMod` (optional) is a mod id: without that mod the feature is not wanted and nothing is logged.
- `default` is `on` or `off`.

Order of decisions, the first that applies wins: quarantine, `-Dweftfabric.<name>=true|false|verify`,
`-Dweftfabric.all=true|false|verify`, `[features]` in `rules.toml`, `default`. After that a feature still goes off if a
bypassed method was changed by another mod in a way nobody reviewed, or if one of its own handlers is missing from the
final class.

Code asks `Features.isOn(name)` and keeps the answer in a `static final` field, so the JIT removes what is off.

### Verify mode

With `verify` the shortcut and the original code both run and are compared. The original result is used. The first
differences are logged with enough context to reproduce them, all are counted, and the count is printed when the server
stops. A test fails if the count is not zero.

## Rules for mixins of the runtime mod

- `require = 0` everywhere (the config sets it): a missing target must lead to "feature off", never to a crash.
- No `@Overwrite` and no `@Redirect`. Use `@Inject`, `@WrapOperation`, `@WrapMethod`, `@ModifyExpressionValue`.
- A handler is short: look at the `static final` switch, call a normal class. Logic lives outside `mixin` packages so
  it can be tested without Minecraft where possible.
- No new data formats in the world and no changed packets.
- Keep the original order of side effects. When in doubt, call the original.
- Shared state is per level or per player, never a plain static collection.
- Names are Mojang names. Code derived from Weft says so in the file header, with the original path.

## Files in the server folder

| Path | Content |
|---|---|
| `config/weft-fabric/rules.toml` | rules and switches, written once with comments and never changed by us |
| `config/weft-fabric/quarantine.txt` | features that produced invalid code |
| `config/weft-fabric/accepted-worlds.txt` | worlds the owner agreed to open with this fork |
| `weft-fabric/` | reports: mixin inventory, black box, tick census; safe to delete |
