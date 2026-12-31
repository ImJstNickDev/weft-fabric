#!/usr/bin/env python3
"""Command line of the test kit. See docs/testing.md.

Every weftkit/cmd_*.py adds its own commands through register(). A command prints a short result and returns 0 only if
the test passed.
"""
import argparse
import importlib
import pathlib
import sys

import weftkit


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    for path in sorted(pathlib.Path(weftkit.__file__).parent.glob("cmd_*.py")):
        importlib.import_module(f"weftkit.{path.stem}").register(commands)
    args = parser.parse_args()
    sys.exit(args.run(args) or 0)


if __name__ == "__main__":
    main()
