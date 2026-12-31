"""Digests of packet contents that are the same whenever the server says the same thing.

Hash maps of objects without a hash code of their own have another order in every run of a JVM, and the server writes them
in that order. Such parts are sorted first.
"""
import functools
import hashlib

from .wire import Reader


@functools.lru_cache(maxsize=1000)  # all players get mostly the same
def digest(name, content):
    if name in SORTED:
        content = SORTED[name](Reader(content))
    return hashlib.blake2b(content, digest_size=8).digest()


def _numbers(reader):
    return sorted(reader.varint() for _ in range(reader.varint()))


def _tags(reader):
    """Registries, their tags, and the numbers of the entries in each tag."""
    return repr(sorted((reader.string(), sorted((reader.string(), _numbers(reader)) for _ in range(reader.varint()))) for _ in range(reader.varint()))).encode()


def _recipes(reader):
    """Groups of items for the slots of furnaces and the like, then the recipes of the stonecutter."""
    return repr(sorted((reader.string(), _numbers(reader)) for _ in range(reader.varint()))).encode() + reader.rest()


def _registries(reader):
    """The names in every registry. Not their numbers: some mods register in random order."""
    result = []
    for _ in range(reader.varint()):
        space = reader.string()
        for _ in range(reader.varint()):
            registry, names = (space, reader.string(), reader.take(">B")), []
            for _ in range(reader.varint()):
                space_of_entries = reader.string()
                for _ in range(reader.varint()):  # rows of names with consecutive numbers
                    reader.varint()
                    names += [(space_of_entries, reader.string()) for _ in range(reader.varint())]
            result.append((registry, sorted(names)))
    return repr(sorted(result)).encode()


SORTED = {"update_tags": _tags, "update_recipes": _recipes, "registries of fabric": _registries}
