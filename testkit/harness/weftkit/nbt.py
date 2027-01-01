"""Writes the few kinds of NBT that a prepared world needs."""
import struct


class Longs(tuple):
    """An array of 64-bit numbers. An ordinary tuple is one of 32-bit numbers."""


def compound(values):
    return b"".join(named(name, value) for name, value in values.items()) + b"\0"


def named(name, value):
    kind, data = _tag(value)
    return bytes([kind]) + _text(name) + data


def _tag(value):
    """The type of a value and its bytes."""
    if isinstance(value, bool):
        return 1, struct.pack(">b", value)
    if isinstance(value, int):
        return 3, struct.pack(">i", value)
    if isinstance(value, str):
        return 8, _text(value)
    if isinstance(value, Longs):
        return 12, struct.pack(f">i{len(value)}q", len(value), *value)
    if isinstance(value, tuple):
        return 11, struct.pack(f">i{len(value)}i", len(value), *value)
    if isinstance(value, list):  # of compounds
        return 9, struct.pack(">Bi", 10, len(value)) + b"".join(map(compound, value))
    return 10, compound(value)


def _text(text):
    data = text.encode()
    return struct.pack(">H", len(data)) + data
