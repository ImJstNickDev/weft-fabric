#!/usr/bin/env python3
"""Command line of the test kit. See docs/testing.md."""
import argparse
import sys

from weftkit import commands


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands.register(parser.add_subparsers(dest="command", required=True))
    args = parser.parse_args()
    sys.exit(args.run(args) or 0)


if __name__ == "__main__":
    main()
