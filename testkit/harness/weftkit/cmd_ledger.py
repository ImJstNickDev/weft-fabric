"""ledger: compares the final bytes of every class of the loader, the game and all mods on two arms."""
import hashlib
import re
import zipfile

from . import probe, report
from .compare import two_arms
from .settings import ROOT

MINUTES = 15
SHOWN = 40
VERSION = "FabricLoaderImpl.VERSION"  # a constant: javac copies it into every class that uses it


def register(commands):
    ledger = commands.add_parser("ledger", help="compare the final bytes of every class on two arms")
    ledger.add_argument("--arms", type=two_arms, default="S,L", help="for example S,L")
    ledger.set_defaults(run=run_ledger)


def read(folder):
    """Returns {class: hash or error}. The class loader belongs to the name."""
    lines = (folder / "weftkit/ledger.txt").read_text().splitlines()
    return dict(re.fullmatch(r"(\S+ \S+) (.*)", line).groups() for line in lines)


def loader_classes_we_change():
    """The classes from tools/upstream-touched.txt and those that contain our version number."""
    source = ROOT / "src/main/java"
    touched = [ROOT / line.split()[0] for line in (ROOT / "tools/upstream-touched.txt").read_text().splitlines() if line.startswith("src/main/java/")]
    versioned = [file for file in source.rglob("*.java") if VERSION in file.read_text()]
    return {".".join(file.relative_to(source).with_suffix("").parts) for file in [*touched, *versioned]}


def unchanged(folder, ledger, names):
    """Those of these classes that are in the jar of a library with the same bytes. The code of the fork uses some that nobody else loads."""
    files, found = {name.split()[0].replace(".", "/") + ".class": name for name in names}, []
    for jar in (folder / "libraries").rglob("*.jar") if files else ():
        with zipfile.ZipFile(jar) as content:
            found += [files[file] for file in files.keys() & set(content.namelist()) if hashlib.sha256(content.read(file)).hexdigest() == ledger[files[file]]]
    return found


@report.command("ledger")
def run_ledger(args):
    folders = [probe.create(f"ledger-{arm.name}", arm, {"audit": True}) for arm in args.arms]
    for servers in probe.rounds(folders, args.arms, ledger=True):
        for server in servers:
            probe.wait(server, MINUTES * 60, "ledger.txt")
    first, second = map(read, folders)
    ours = loader_classes_we_change() if len({arm.overlay for arm in args.arms}) == 2 else set()
    different = [name for name in sorted(first.keys() | second.keys()) if first.get(name) != second.get(name)]
    explained = [name for name in different if ours and (name.startswith("weftfabric.") or re.split(r"[$ ]", name)[0] in ours)]
    if ours:
        explained += unchanged(folders[1], second, [name for name in different if name not in first and name not in explained])
    unexplained = [name for name in different if name not in explained]

    names = ",".join(arm.name for arm in args.arms)
    failed = sum(name.endswith(" -") for name in first)
    print(f"arms {names}: {len(first)} and {len(second)} entries, {failed} of the first are classes that cannot be loaded")
    if explained:
        report.table(["explained difference", args.arms[0].name, args.arms[1].name],
                     [[name, *(ledger.get(name, "missing")[:12] for ledger in (first, second))] for name in explained])
    for name in unexplained[:SHOWN]:
        print(f"NOT EXPLAINED: {name}\n  {args.arms[0].name}: {first.get(name, 'missing')[:300]}\n  {args.arms[1].name}: {second.get(name, 'missing')[:300]}")
    if len(unexplained) > SHOWN:
        print(f"... and {len(unexplained) - SHOWN} more")
    return report.save(f"ledger-{names}", not unexplained, arms=names, classes=len(first), cannotLoad=failed, explained=explained, unexplained=unexplained,
                       folders=[str(folder) for folder in folders])
