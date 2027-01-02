"""gate: does the loader side do what docs/architecture.md says when mods and features behave badly?

The classes of testkit/badmods are packed into two mods here: one that takes the place of the runtime mod, because its
version is higher, and one that belongs to somebody else.
"""
import concurrent.futures
import json
import re
import struct
import time
import zipfile

from . import rundir
from .arms import ARMS
from .server import Server, ServerProblem
from .settings import ROOT

FEATURES = {
    "good": {"mixins": ["GoodMixin"]},
    "early": {"mixins": ["EarlyMixin"]},
    "incomplete": {"mixins": ["IncompleteMixin", "NoTargetMixin"]},
    "bypassing": {"mixins": ["BypassingMixin", "DifficultyInvoker"], "skips": "weftfabric.runtime.Skipped"},
    "cancelled": {"mixins": ["CancelledMixin"]},
    "changed-target": {"mixins": ["ChangedTargetMixin"]},
    "failing": {"mixins": ["FailingMixin"]},
    "invalid": {"mixins": ["InvalidMixin"]},
}
# These declare changes of the final code. Only the first one can work.
SHARED = {
    "shared": {"shared": ["ServerShared", "EventLoopShared", "LedgerShared", "TicketsShared"]},
    "miscounted": {"shared": ["BadShared$Miscounted"]},
    "foreign-read": {"shared": ["BadShared$ForeignRead"]},
    "no-member": {"shared": ["BadShared$NoMember"]},
    "no-class": {"shared": ["BadShared$NoClass"]},
    "class-too-early": {"shared": ["BadShared$Early"]},
}
# The mods of the pack that this command needs: two with handlers that must be present, and what they depend on.
SMALL_PACK = [r"^fabric-api-", r"^fabric-carpet-", r"^StringDupersReturn-"]
REFUSED_WORLD, REFUSED_CODE = 78, 70
RULES = """
[features]
good = "off"
unknown = "on"
[leave-out]
configs = ["badmods.second.mixins.json"]
mixins = ["weftfabric.badmods.mixin.LeftOutMixin", "no.such.Mixin", "com.novinitygames.stringdupersreturn.mixin.TripwireHookBlockMixin"]
handlers = ["weftfabric.badmods.mixin.TwoHandlersMixin#leftOut"]
[priority]
"weftfabric.badmods.mixin.PriorityMixin" = 500
"""


def register(commands):
    gate = commands.add_parser("gate", help="check rules, feature decisions, quarantine and accepted worlds with bad mods")
    gate.add_argument("--quick", action="store_true", help="leave out the two starts with all mods")
    gate.set_defaults(run=run_gate)


class Failed(Exception):
    pass


def expect(condition, message):
    if not condition:
        raise Failed(message)


def expect_line(text, pattern):
    match = re.search(pattern, text, re.MULTILINE)
    expect(match, f"the log has no line like {pattern}")
    return match


def write_mod(folder, mod_id, *, version, configs, other_packages, files=None, change=None, **manifest):
    """Makes a mod out of all fixture classes except for the mixins of the other one. `change` replaces bytes in them."""
    found = sorted((ROOT / "testkit/badmods/build/libs").glob("weft-testkit-badmods-*.jar"))
    if not found:
        raise SystemExit("the fixture mods are not built yet: run ./gradlew :testkit:badmods:assemble")
    refmap = "weft-testkit-badmods-refmap.json"
    with zipfile.ZipFile(found[-1]) as classes, zipfile.ZipFile(folder / f"{mod_id}.jar", "w") as mod:
        for name in classes.namelist():
            if name == refmap or name.endswith(".class") and not name.startswith(other_packages):
                data = classes.read(name)
                mod.writestr(name, data.replace(*change) if change else data)
        for name, config in configs.items():
            mod.writestr(name, json.dumps({"required": True, "compatibilityLevel": "JAVA_21", "refmap": refmap, **config}))
        for name, text in (files or {}).items():
            mod.writestr(name, text)
        mod.writestr("fabric.mod.json", json.dumps({"schemaVersion": 1, "id": mod_id, "version": version, "mixins": list(configs), **manifest}))


def write_runtime_mod(folder, features, reviewed):
    """Its mixin config has the settings of the real one."""
    config = json.loads((ROOT / "runtime/src/main/resources/weft-fabric.mixins.json").read_text())
    listed = [{"name": name, "default": "on", "summary": "test", **(FEATURES | SHARED)[name]} for name in features]
    mixins = [mixin for feature in listed for mixin in feature.get("mixins", [])]
    write_mod(
        folder, "weft-fabric", version="999", other_packages=("weftfabric/badmods/mixin/", "weftfabric/badmods/second/", "weftfabric/badmods/shared/"),
        configs={"weft-fabric.mixins.json": {**config, "plugin": "weftfabric.runtime.BreakingPlugin", "mixins": mixins}},
        files={"weft-fabric.features.json": json.dumps({"features": listed}), "weft-fabric.reviewed.txt": "\n".join(reviewed)})


def write_foreign_mod(folder, changed, uses_shared):
    """With `changed`, one handler does something else. Both texts have the same length, as class files need it."""
    configs = {
        "badmods.mixins.json": {
            "package": "weftfabric.badmods.mixin", "plugin": "weftfabric.badmods.CancellingPlugin",
            "mixins": ["MotdMixin", "DifficultyMixin", "TwoHandlersMixin", "LeftOutMixin", "PriorityMixin"]},
        "badmods.second.mixins.json": {"package": "weftfabric.badmods.second", "mixins": ["LeftOutConfigMixin"]}}
    if uses_shared:
        configs["badmods.shared.mixins.json"] = {"package": "weftfabric.badmods.shared", "plugin": "weftfabric.badmods.LoadingPlugin", "mixins": ["SharedUserMixin"]}
    write_mod(
        folder, "badmods", version="1", other_packages=("weftfabric/runtime/mixin/",),
        change=(b"first version", b"other version") if changed else None, configs=configs,
        entrypoints={"preLaunch": ["weftfabric.badmods.EarlyLoader"]})


class Run:
    """One server folder. It can be started more than once."""

    def __init__(self, label, arm, features, *, reviewed=(), changed=False, all_mods=False, world=None, record=False):
        self.arm = ARMS[arm]
        self.folder = rundir.create(f"gate-{label}", arm=self.arm, only_mods=None if all_mods else SMALL_PACK, world=world)
        write_runtime_mod(self.folder / "mods", features, reviewed)
        if not all_mods:
            write_foreign_mod(self.folder / "mods", changed, uses_shared=not SHARED.keys().isdisjoint(features))
        self.flags = ()
        if record:
            self.write_recorder()
            self.flags = ("-javaagent:recorder.jar=classes.bin",)

    def write_recorder(self):
        with zipfile.ZipFile(self.folder / "mods/weft-fabric.jar") as mod, zipfile.ZipFile(self.folder / "recorder.jar", "w") as agent:
            name = "weftfabric/badmods/Recorder.class"
            agent.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nPremain-Class: weftfabric.badmods.Recorder\n")
            agent.writestr(name, mod.read(name))

    def file(self, name):
        return self.folder / name

    def start(self):
        """Returns the console text after a normal start and stop."""
        with Server(self.folder, self.arm, flags=self.flags) as server:
            server.wait_ready()
            server.sprint(20, timeout=60)
            code = server.stop()
            text = server.text()
        expect(code == 0, f"exit code {code}")
        return text

    def start_refused(self, code):
        """Returns the console text of a start that has to end early with this exit code."""
        with Server(self.folder, self.arm, flags=self.flags) as server:
            try:
                server.wait_ready()
            except ServerProblem:
                pass
            result = server.process.poll()
            text = server.text()
        expect(result == code, f"the server ended with code {result} instead of {code}")
        return text

    def classes(self):
        """The final code of every class of the game. Classes that Mixin gives a random name share one entry."""
        data = self.file("classes.bin").read_bytes()
        session = re.search(rb"sessionId\x01\x00\x24([0-9a-f-]{36})", data).group(1)
        ret = {}
        position = 0
        while position < len(data):
            length, = struct.unpack_from(">H", data, position)
            name = data[position + 2:position + 2 + length]
            position += 2 + length
            length, = struct.unpack_from(">I", data, position)
            if name.startswith(b"net/minecraft/"):
                ret.setdefault(without_random_names(name, session).decode(), []).append(without_random_names(data[position + 4:position + 4 + length], session))
            position += 4 + length
        return {name: sorted(code) for name, code in ret.items()}


def without_random_names(data, session):
    """Mixin invents names in every start: from the id of the session, from a counter and at random."""
    data = data.replace(session, b"session").replace(session[-6:], b"unique")
    data = re.sub(rb"\$[a-z]{3}[0-9a-f]{3}\$", b"$handler$", data)
    return re.sub(rb"\$[0-9a-f]{32}", b"$inner", data)


def handlers_that_ran(text):
    return re.findall(r"badmods: (.+)$", text, re.MULTILINE)


def expect_same_classes(one, other):
    """Both runs load a few classes that the other one did not need."""
    common = one.keys() & other.keys()
    different = sorted(name for name in common if one[name] != other[name])
    expect(not different, f"{len(different)} classes differ, for example {', '.join(different[:5])}")
    expect(len(common) > 0.95 * max(len(one), len(other)), f"only {len(common)} of {len(one)} and {len(other)} classes are in both runs")
    return len(common)


def decisions(shared):
    """One feature works, one has a class that is loaded early, all others have a problem."""
    run = Run("decisions", "O", [name for name in FEATURES if name != "invalid"])
    text = run.start()
    expect_line(text, r"weft-fabric: 2 of 7 features are on, \d+ ms used$")
    expect_line(text, r"^\t- good: on \(default\)$")
    expect_line(text, r"^\t- early: on \(default\)$")
    expect_line(text, r"^\t- incomplete: off, weftfabric\.runtime\.mixin\.NoTargetMixin#noTarget was not injected into thisMethodDoesNotExist of net\.minecraft\.class_\d+$")
    expect_line(text, r"^\t- cancelled: off, weftfabric\.runtime\.mixin\.CancelledMixin was not applied to net\.minecraft\.server\.MinecraftServer$")
    expect_line(text, r"^\t- changed-target: off, weftfabric\.runtime\.mixin\.ChangedTargetMixin was not applied to net\.minecraft\.class_\d+$")
    expect_line(text, r"^\t- failing: off, weftfabric\.runtime\.mixin\.FailingMixin#failing was not injected into \S+ of net\.minecraft\.class_\d+$")
    expect_line(text, r"^\t- bypassing: off, other mods changed methods that it leaves out$")
    shared["lines"] = [expect_line(text, rf"^\t\t(bypassing badmods weftfabric\.badmods\.mixin\.{handler} [0-9a-f]{{16}}) <why it is harmless>$").group(1)
                       for handler in ("MotdMixin#readMotd", "DifficultyMixin#sendDifficulty")]
    ran = handlers_that_ran(text)
    expect(ran[:2] == ["early", "pre-launch"] and "good" in ran, f"these handlers ran: {ran}")
    expect(not {"incomplete", "bypassing", "cancelled", "changed target", "failing"} & set(ran), f"a feature that is off ran: {ran}")
    expect(ran.index("kept") < ran.index("priority"), f"without rules, 'kept' runs before 'priority': {ran}")
    expect("handler that this server needs is missing" not in text, "a needed handler is missing")
    expect("thisMethodDoesNotExist" in run.file("weft-fabric/features.txt").read_text(), "features.txt does not say why a feature is off")
    expect("MotdMixin" in run.file("weft-fabric/mixins.txt").read_text(), "mixins.txt has no MotdMixin")
    expect(run.file("config/weft-fabric/accepted-worlds.txt").read_text().endswith("\nworld\n"), "the new world was not accepted")
    shared["world"] = run.file("world")


def rules_and_review(shared):
    run = Run("rules", "O", ["good", "bypassing"], reviewed=[f"{line} only reads" for line in shared["lines"]])
    rules = run.file("config/weft-fabric/rules.toml")
    rules.parent.mkdir()
    rules.write_text(RULES)
    text = run.start()
    expect(rules.read_text() == RULES, "rules.toml was changed")
    expect_line(text, r"^\t- good: off \(rules\.toml\)$")
    expect_line(text, r"^\t- bypassing: on \(default\)$")
    for name in ["config badmods.second.mixins.json", "mixin weftfabric.badmods.mixin.LeftOutMixin", "handler weftfabric.badmods.mixin.TwoHandlersMixin#leftOut"]:
        expect_line(text, r"^\t- rule applied: leave out " + re.escape(name) + "$")
    expect_line(text, r"^\t- rule WITHOUT EFFECT.*: leave out mixin no\.such\.Mixin$")
    expect_line(text, r"^\t- rule WITHOUT EFFECT.*: feature unknown$")
    expect_line(text, r"handler that this server needs is missing.*TripwireHookBlockMixin#returnStringDuper was not applied to net\.minecraft\.class_2537$")
    ran = handlers_that_ran(text)
    expect(sorted(ran) == ["bypassing", "first version", "kept", "pre-launch", "priority"], f"these handlers ran: {ran}")
    expect(ran.index("priority") < ran.index("kept"), f"the rule did not change the order: {ran}")


def declared_changes(shared):
    """One feature changes the final code in every way, also what a mod adds with MixinExtras. All others declare something that is not so."""
    run = Run("declared", "O", list(SHARED))
    text = run.start()
    expect_line(text, r"weft-fabric: 1 of 6 features are on, \d+ ms used$")
    expect_line(text, r"^\t- shared: on \(default\)$")
    declared = r" in weftfabric\.runtime\.mixin\.BadShared\$"
    expect_line(text, r"^\t- miscounted: off, CHECK of net\.minecraft\.class_\d+\.field_\d+" + declared + r"Miscounted: writes: 1 instead of 2, in net\.minecraft\.class_\d+\.method_\d+$")
    expect_line(text, r"^\t- foreign-read: off, CONTEXT of net\.minecraft\.server\.MinecraftServer\.field_\d+" + declared + r"ForeignRead: reads: 4 instead of 3, in .*wrapMethod\$\S+\$readTicks of weftfabric\.badmods\.shared\.SharedUserMixin$")
    expect_line(text, r"^\t- no-member: off, LOCK of net\.minecraft\.server\.MinecraftServer\.thisMethodDoesNotExist\(\)V" + declared + r"NoMember: there is no such method$")
    expect_line(text, r"^\t- no-class: off, weftfabric\.runtime\.mixin\.BadShared\$NoClass: there is no class no\.such\.Ledger in the game or in a mod$")
    expect_line(text, r"^\t- class-too-early: off, a mixin plugin loaded net\.minecraft\.class_\d+ too early \(LOCK of net\.minecraft\.class_\d+\.method_\d+\(\)Ljava/lang/Object;" + declared + r"Early\)$")
    ran = {line for line in handlers_that_ran(text) if line.startswith("shared: ")}
    expect(ran == {
        "shared: asked before a write", "shared: asked by a hidden class", "shared: ticks of ours, lock true, autosave true",
        "shared: counted true, ConcurrentHashMap", "shared: visitor true"}, f"this is what the changed code did: {ran}")
    details = run.file("weft-fabric/features.txt").read_text()
    expect_line(details, r"^\tCONTEXT of net\.minecraft\.server\.MinecraftServer\.field_\d+ in weftfabric\.runtime\.mixin\.ServerShared$")
    expect_line(details, r"^\t\twrites: net\.minecraft\.server\.MinecraftServer\.mixinextras\$bridge\$")


def unknown_world_and_changed_handler(shared):
    """All features go off here, so every class must be the same as without us."""
    off = ["incomplete", "bypassing", "cancelled", "changed-target", "failing", *(name for name in SHARED if name != "shared")]

    def create(label, arm):
        return Run(label, arm, off, reviewed=[f"{line} only reads" for line in shared["lines"]], changed=True, world=shared["world"], record=True)

    run = create("changed", "O")
    accepted = run.file("config/weft-fabric/accepted-worlds.txt")
    accepted.unlink()

    def world_files():
        return {path: (path.stat().st_mtime_ns, path.stat().st_size) for path in run.file("world").rglob("*")}

    before = world_files()
    text = run.start_refused(REFUSED_WORLD)
    expect(world_files() == before, "something in the world changed although it was refused")
    accepted.write_text(expect_line(text, r"^world$").group() + "\n")

    text = run.start()
    expect_line(text, r"weft-fabric: 0 of 10 features are on, \d+ ms used$")
    expect("other version" in handlers_that_ran(text), "the changed handler did not run")
    key = shared["lines"][0].rsplit(" ", 1)[0]
    expect(expect_line(text, rf"^\t\t({re.escape(key)} [0-9a-f]{{16}}) <why").group(1) != shared["lines"][0], "the changed handler has the same hash")

    stock = create("off", "L")
    for file in stock.file("config/weft-fabric").iterdir():
        file.unlink()
    stock.file("config/weft-fabric").rmdir()
    text = stock.start()
    expect("weft-fabric: " not in text and not stock.file("config/weft-fabric").exists() and not stock.file("weft-fabric").exists(), "mode=off left traces")
    expect("kept" in handlers_that_ran(text), "mode=off changed the mixins of another mod")
    return f"{expect_same_classes(run.classes(), stock.classes())} classes are the same with all features off and with mode=off"


def invalid_code(shared):
    run = Run("invalid", "O", ["good", "invalid"])
    folder = run.file("config/weft-fabric")
    folder.mkdir()
    folder.chmod(0o555)
    text = run.start()
    folder.chmod(0o755)
    expect_line(text, r"weft-fabric could not write .*quarantine\.txt and goes on without invalid$")
    expect_line(text, r"^\t- invalid: off, the JVM refuses net\.minecraft\.class_\d+ with its changes$")
    expect_line(text, r"^\t- good: on \(default\)$")
    expect("invalid" not in handlers_that_ran(text), "invalid code ran")

    run = Run("quarantine", "O", ["good", "invalid"])
    text = run.start_refused(REFUSED_CODE)
    expect_line(text, r"the JVM refuses net\.minecraft\.class_\d+ with the changes of invalid$")
    expect("pre-launch" not in handlers_that_ran(text) and not run.file("world").exists(), "the invalid class was used")
    expect(run.file("config/weft-fabric/quarantine.txt").read_text().endswith("\ninvalid\n"), "quarantine.txt does not name the feature")
    text = run.start()
    expect_line(text, r"^\t- invalid: off, it is in quarantine\.txt$")
    expect_line(text, r"^\t- good: on \(default\)$")


def all_mods(shared):
    """Without any feature, nothing may differ from mode=off."""
    def start(arm):
        run = Run(f"all-{arm}", arm, [], all_mods=True, record=True)
        return run.start(), run.classes()

    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        (text, classes), (_, expected) = pool.map(start, ["O", "L"])
    used = expect_line(text, r"weft-fabric: 0 of 0 features are on, (\d+) ms used$").group(1)
    expect("handler that this server needs is missing" not in text, "a needed handler is missing")
    return f"{expect_same_classes(classes, expected)} classes of the game are the same as with mode=off, {used} ms used"


def run_gate(args):
    shared = {}
    failures = 0

    def attempt(test):
        start = time.monotonic()
        try:
            result = test(shared)
            return True, f"{result or 'ok'} ({time.monotonic() - start:.0f} s)"
        except (Failed, ServerProblem) as problem:
            return False, f"FAILED: {problem}"

    stages = [[decisions, invalid_code, declared_changes], [rules_and_review, unknown_world_and_changed_handler]]
    if not args.quick:
        stages.append([all_mods])
    for tests in stages:
        with concurrent.futures.ThreadPoolExecutor(2) as pool:
            for test, (passed, text) in zip(tests, pool.map(attempt, tests)):
                print(f"{test.__name__}: {text}", flush=True)
                failures += not passed
        if failures:
            break  # later tests need the results
    return failures
