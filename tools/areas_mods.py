#!/usr/bin/env python3
"""Writes the list of the mods that somebody has read for the area engine. It holds only hashes, no names.

usage: areas_mods.py MODS_FOLDER

Run it after the mods of the folder were read for docs/threads.md. With a jar that is not in the list, the areas of a server
stay on one thread.
"""
import hashlib
import pathlib
import sys

LIST = pathlib.Path(__file__).parent.parent / "runtime/src/main/resources/weft-fabric.areas-mods.txt"
HASH_LENGTH = 16  # as in KnownMods.java


def hashes(folder):
    return sorted({hashlib.sha256(jar.read_bytes()).hexdigest()[:HASH_LENGTH] for jar in folder.glob("*.jar")})


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    found = hashes(pathlib.Path(sys.argv[1]))
    if not found:
        sys.exit("there is no jar in this folder")
    LIST.write_text("\n".join(found) + "\n")
    print(f"{len(found)} mods")
