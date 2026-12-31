"""NBT, the format of Minecraft's data files and of texts in packets.

Values are read as subclasses of Python's own types, so they can be used like normal numbers, dicts and lists and are written
back with the type they had. Compounds are dicts and strings are str.
"""
import struct
import zlib

from .wire import BadData, Reader

MAX_DEPTH = 256  # Minecraft allows 512; real files stay below 50
MAX_BYTES = 16 << 20  # after decompression; real player files are smaller than 1 MB


class Byte(int):
    __slots__ = ()


class Short(int):
    __slots__ = ()


class Int(int):
    __slots__ = ()


class Long(int):
    __slots__ = ()


class Float(float):
    __slots__ = ()


class Double(float):
    __slots__ = ()


class ByteArray(tuple):
    __slots__ = ()


class IntArray(tuple):
    __slots__ = ()


class LongArray(tuple):
    __slots__ = ()


class List(list):
    """A list knows the type of its elements, even when it is empty."""

    __slots__ = ("kind",)

    def __init__(self, values=(), kind=None):
        super().__init__(values)
        self.kind = kind if kind is not None else _kind_of(self[0]) if self else END


END, STRING, LIST, COMPOUND = 0, 8, 9, 10
NUMBERS = {1: (Byte, ">b"), 2: (Short, ">h"), 3: (Int, ">i"), 4: (Long, ">q"), 5: (Float, ">f"), 6: (Double, ">d")}
ARRAYS = {7: (ByteArray, "b"), 11: (IntArray, "i"), 12: (LongArray, "q")}
KINDS = {str: STRING, List: LIST, dict: COMPOUND, **{kind: number for number, (kind, _) in (NUMBERS | ARRAYS).items()}}


def _kind_of(value):
    try:
        return KINDS[type(value)]
    except KeyError:
        raise TypeError(f"{type(value).__name__} is not an NBT type") from None


def read(data):
    """Reads a whole file, compressed or not, and returns its root compound."""
    reader = Reader(_unpacked(data))
    if reader.take(">B")[0] != COMPOUND:
        raise BadData("the root is not a compound")
    _string(reader)
    root = _value(reader, COMPOUND, 0)
    if reader.at != len(reader.data):
        raise BadData("data after the end")
    return root


def read_text(data):
    """Reads a value without a name, as packets contain them, and returns the text of a chat component."""
    reader = Reader(data)
    return _plain(_value(reader, reader.take(">B")[0], 0))


def write(root):
    """The bytes of an uncompressed file."""
    out = bytearray(b"\x0a\0\0")
    _write(out, root)
    return bytes(out)


def _unpacked(data):
    if data[:2] != b"\x1f\x8b":
        return data
    try:
        unpacker = zlib.decompressobj(wbits=31)
        plain = unpacker.decompress(data, MAX_BYTES)
    except zlib.error as problem:
        raise BadData(str(problem)) from None
    if not unpacker.eof:
        raise BadData("cut off or too large")
    return plain


def _string(reader):
    length, = reader.take(">H")
    data, = reader.take(f"{length}s")
    try:
        text = data.replace(b"\xc0\x80", b"\0").decode("utf-8", "surrogatepass")
        # Java writes characters outside the basic plane as two surrogates
        return text if text.isascii() else text.encode("utf-16", "surrogatepass").decode("utf-16", "surrogatepass")
    except UnicodeError:
        raise BadData("broken text") from None


def _write_string(out, text):
    units = text.encode("utf-16-be", "surrogatepass")
    data = "".join(map(chr, struct.unpack(f">{len(units) // 2}H", units))).encode("utf-8", "surrogatepass").replace(b"\0", b"\xc0\x80")
    out += struct.pack(">H", len(data)) + data


def _value(reader, kind, depth):
    if kind in NUMBERS:
        make, layout = NUMBERS[kind]
        return make(reader.take(layout)[0])
    if kind == STRING:
        return _string(reader)
    if depth >= MAX_DEPTH:
        raise BadData("nested too deeply")
    if kind == COMPOUND:
        values = {}
        while inner := reader.take(">B")[0]:
            name = _string(reader)
            values[name] = _value(reader, inner, depth + 1)
        return values
    if kind == LIST:
        inner, length = reader.take(">Bi")
        if length > len(reader.data) - reader.at or inner == END and length > 0:
            raise BadData("impossible list")
        return List((_value(reader, inner, depth + 1) for _ in range(length)), inner)
    if kind in ARRAYS:
        make, letter = ARRAYS[kind]
        length, = reader.take(">i")
        if length < 0:
            raise BadData("impossible array")
        return make(reader.take(f">{length}{letter}"))
    raise BadData(f"unknown type {kind}")


def _write(out, value):
    kind = _kind_of(value)
    if kind in NUMBERS:
        out += struct.pack(NUMBERS[kind][1], value)
    elif kind == STRING:
        _write_string(out, value)
    elif kind == COMPOUND:
        for name, inner in value.items():
            out.append(_kind_of(inner))
            _write_string(out, name)
            _write(out, inner)
        out.append(END)
    elif kind == LIST:
        out += struct.pack(">Bi", value.kind, len(value))
        for inner in value:
            if _kind_of(inner) != value.kind:
                raise TypeError("a list holds one type only")
            _write(out, inner)
    else:
        out += struct.pack(f">i{len(value)}{ARRAYS[kind][1]}", len(value), *value)


def _plain(value):
    if isinstance(value, str):
        return value
    if isinstance(value, list):
        return "".join(map(_plain, value))
    if not isinstance(value, dict):
        return str(value)
    parts = [value.get(key, "") for key in ("", "text", "translate", "extra")]  # "" wraps an element of a list with several types
    if "with" in value:
        parts.append(f" ({', '.join(map(_plain, value['with']))})")
    return "".join(map(_plain, parts))
