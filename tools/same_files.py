#!/usr/bin/env python3
"""Compares two zips or jars entry by entry, also inside of the jars that they contain. Times and the order do not matter.

usage: same_files.py A B     exit code 0 if the contents are the same

Before a release is published, this shows that the files from GitHub are the ones that passed the tests.
"""
import io
import sys
import zipfile


def contents(data, where=""):
    """Every file with its bytes. A jar inside is opened too, because two builds may pack the same files differently."""
    with zipfile.ZipFile(data) as archive:
        for name in archive.namelist():
            content = archive.read(name)
            if name.endswith((".jar", ".zip")):
                yield from contents(io.BytesIO(content), f"{where}{name}!")
            else:
                yield where + name, content


def compare(first, second):
    """One line for each difference."""
    ours, theirs = dict(contents(first)), dict(contents(second))
    for name in sorted(ours.keys() | theirs.keys()):
        if name not in theirs:
            yield f"only in the first: {name}"
        elif name not in ours:
            yield f"only in the second: {name}"
        elif ours[name] != theirs[name]:
            yield f"different: {name}"


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    differences = list(compare(*sys.argv[1:]))
    print("\n".join(differences) or "the contents are the same")
    sys.exit(bool(differences))
