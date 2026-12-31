#!/usr/bin/env python3
"""Two repository rules that are easy to break by accident.

1. Upstream files change only if tools/upstream-touched.txt lists them, so merges from Fabric Loader stay cheap.
2. Code of ours never mentions names that only exist in Bukkit, Paper or Moonrise. A ported file that still contains one
   brings behaviour along that would change farms (see docs/parity.md).
"""
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
OURS = ["governance", "runtime", "testkit"]
PAPER_NAMES = re.compile(
    r"\b(spigotConfig|paperConfig|GlobalConfiguration|WorldConfiguration|CraftEventFactory|ActivationRange|inactiveTick|isTemporarilyActive"
    r"|captureDrops|captureBlockStates|captureTreeGeneration|ignoreBlockEntityUpdates|skipHopperEvents|PoiAccess|NearbyPlayers|CollisionUtil"
    r"|SimpleThreadUnsafeRandom|SHARED_RANDOM|moonrise\$\w+)\b|org\.bukkit|io\.papermc|ca\.spottedleaf")


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True, check=True).stdout.splitlines()


def upstream_problems():
    base = (ROOT / "tools/upstream-base.txt").read_text().strip()
    lines = (ROOT / "tools/upstream-touched.txt").read_text().splitlines()
    listed = {}
    for line in lines:
        if line.strip() and not line.startswith("#"):
            path, _, note = line.partition(" ")
            listed[path] = "D" if note.strip() == "removed" else "M"
    known = set(git("ls-tree", "-r", "--name-only", base))
    changed = {}
    for line in git("diff", "--cached", "--name-status", "--no-renames", base):
        status, path = line.split("\t", 1)
        if path in known:
            changed[path] = status
    for path, status in sorted(changed.items()):
        if listed.get(path) != status:
            yield f"{path}: upstream file changed ({status}) but not listed in tools/upstream-touched.txt"
    for path in sorted(set(listed) - set(changed)):
        yield f"{path}: listed in tools/upstream-touched.txt but identical to upstream"


def paper_problems():
    for path in git("ls-files", "--cached", "--", *OURS):
        if path.endswith((".java", ".json", ".toml", ".accesswidener", ".classtweaker")) and (ROOT / path).exists():
            for number, line in enumerate((ROOT / path).read_text(encoding="utf-8").splitlines(), 1):
                if match := PAPER_NAMES.search(line):
                    yield f"{path}:{number}: '{match.group()}' belongs to a Paper-based server"


def main():
    problems = [*upstream_problems(), *paper_problems()]
    if problems:
        print("Repository rules broken:", *("  " + p for p in problems), sep="\n", file=sys.stderr)
        sys.exit(1)
    print("repository rules: ok")


if __name__ == "__main__":
    main()
