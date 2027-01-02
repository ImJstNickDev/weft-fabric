"""shared-state: has somebody read the code of every field that several areas can change?

The program in testkit/sharedstate reads the final code of the game and of all mods and compares what it finds with the
tables next to it. docs/testing.md explains the tables.
"""
import pathlib
import re
import subprocess
import tempfile
import zipfile

from . import probe, report
from .arms import ARMS
from .server import Server
from .settings import HOME, ROOT, setting_path

MODULE = ROOT / "testkit/sharedstate"
PROGRAM = MODULE / "build/libs/weft-testkit-sharedstate.jar"
HEAP = "6G"
MINUTES = 15
MOJANG, INTERMEDIARY = HOME / "mappings/server-mojang.txt", HOME / "mappings/mappings/mappings.tiny"
PRIMITIVE = {"void": "V", "boolean": "Z", "byte": "B", "char": "C", "short": "S", "int": "I", "long": "J", "float": "F", "double": "D"}


def register(commands):
    parser = commands.add_parser("shared-state", help="check that somebody has read the code of every field that several areas can change")
    parser.add_argument("--classes", type=pathlib.Path, metavar="FILE", help="the classes.bin of an earlier run, instead of starting a server with all mods")
    parser.add_argument("--arm", choices=ARMS, default="Rn", help="whose code to record. Rn has everything that the threads change, S nothing of ours: what is the same in both has not changed because of us")
    parser.set_defaults(run=run)


def record(arm):
    """Starts a server with all mods that loads every class, and returns the file with their final code."""
    fixtures = sorted((ROOT / "testkit/badmods/build/libs").glob("weft-testkit-badmods-*.jar"))
    if not fixtures:
        raise SystemExit("the class recorder is missing: run ./gradlew :testkit:badmods:assemble")
    folder = probe.create("shared-state", arm, {"audit": True})
    with zipfile.ZipFile(fixtures[-1]) as classes, zipfile.ZipFile(folder / "recorder.jar", "w") as agent:
        name = "weftfabric/badmods/Recorder.class"
        agent.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nPremain-Class: weftfabric.badmods.Recorder\n")
        agent.writestr(name, classes.read(name))
    with Server(folder, arm, flags=["-javaagent:recorder.jar=classes.bin", f"-javaagent:weftkit/{probe.AGENT.name}=ledger"]) as server:
        probe.wait(server, MINUTES * 60, "ledger.txt")
    return folder / "classes.bin"


def names():
    """Returns lines with the kind (c, m or f), the name in the running game and the name that Mojang gave it."""
    short, members, owner = {}, [], None
    for line in MOJANG.read_text().splitlines():
        if line.startswith("#") or line.lstrip().startswith("#"):
            continue
        if not line.startswith(" "):
            owner, _, name = line.rstrip(":").partition(" -> ")
            short[owner] = name
        else:
            kind, name, arguments, new = re.fullmatch(r"\s+(?:\d+:\d+:)?(\S+) ([^\s(]+)(\(.*\))? -> (\S+)", line).groups()
            members.append((owner, kind, name, arguments, new))

    def descriptor(kind):
        plain = kind.rstrip("[]")
        return "[" * kind.count("[]") + (PRIMITIVE.get(plain) or "L" + short.get(plain, plain).replace(".", "/") + ";")

    mojang = {("CLASS", new.replace(".", "/")): name for name, new in short.items()}
    for owner, kind, name, arguments, new in members:
        described = descriptor(kind) if arguments is None else "(" + "".join(map(descriptor, filter(None, arguments[1:-1].split(",")))) + ")" + descriptor(kind)
        mojang["FIELD" if arguments is None else "METHOD", short[owner].replace(".", "/"), described, new] = name
    for line in INTERMEDIARY.read_text().splitlines()[1:]:
        kind, *key, name = line.split("\t")
        if (kind, *key) in mojang:
            yield f"{kind[0].lower()}\t{name}\t{mojang[kind, *key]}"


@report.command("shared-state")
def run(args):
    for file, command in ((PROGRAM, "run ./gradlew :testkit:sharedstate:assemble"), (MOJANG, "see docs/testing.md"), (INTERMEDIARY, "see docs/testing.md")):
        if not file.exists():
            raise SystemExit(f"{file} is missing: {command}")
    classes = args.classes or record(ARMS[args.arm])
    with tempfile.NamedTemporaryFile("w", suffix=".tsv") as file:
        file.write("\n".join(names()))
        file.flush()
        done = subprocess.run([setting_path("jdk") / "bin/java", f"-Xmx{HEAP}", "-jar", PROGRAM, classes, file.name, MODULE], stdout=subprocess.PIPE, text=True)
    print(done.stdout, end="")
    counted = re.search(r"^(\d+) classes, (\d+) methods .*, (\d+) findings, (\d+) rows, (\d+) problems$", done.stdout, re.M)
    print(f"the code of this run: {classes}")
    return report.save("shared-state", done.returncode == 0, classes=str(classes),
                       **dict(zip(("loaded", "methods", "findings", "rows", "problems"), map(int, counted.groups()) if counted else ())))
