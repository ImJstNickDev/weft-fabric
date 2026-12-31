"""Numbers, strings and frames of the Minecraft protocol."""
import struct
import zlib

HEAD = 16  # bytes of a skipped packet that are still looked at: enough for the id and a chunk position
FIRST_BYTES = 512  # compressed bytes that nearly always contain the first HEAD bytes of the content


class BadData(Exception):
    pass


def varint(value):
    value &= 0xFFFFFFFF
    out = bytearray()
    while value > 0x7F:
        out.append(value & 0x7F | 0x80)
        value >>= 7
    out.append(value)
    return bytes(out)


def string(text):
    data = text.encode()
    return varint(len(data)) + data


def block_position(x, y, z):
    return struct.pack(">Q", (x & 0x3FFFFFF) << 38 | (z & 0x3FFFFFF) << 12 | y & 0xFFF)


class Reader:
    """Reads one packet from front to back."""

    def __init__(self, data):
        self.data = data
        self.at = 0

    def varint(self):
        value = shift = 0
        while True:
            if self.at >= len(self.data) or shift > 28:
                raise BadData("broken VarInt")
            byte = self.data[self.at]
            self.at += 1
            value |= (byte & 0x7F) << shift
            if byte < 0x80:
                return value - (1 << 32) if value >= 1 << 31 else value
            shift += 7

    def take(self, layout):
        """Returns the values of a struct layout such as '>dd'."""
        try:
            values = struct.unpack_from(layout, self.data, self.at)
        except struct.error as problem:
            raise BadData(str(problem)) from None
        self.at += struct.calcsize(layout)
        return values

    def string(self):
        length = self.varint()
        end = self.at + length
        if length < 0 or end > len(self.data):
            raise BadData("string longer than the packet")
        text = bytes(self.data[self.at:end]).decode("utf-8", errors="replace")
        self.at = end
        return text

    def rest(self):
        return bytes(self.data[self.at:])


class Packet:
    """A received packet. `head` holds its first bytes; the content is only decompressed for those who ask."""

    __slots__ = ("id", "wire_size", "length", "head", "_raw", "_compressed", "_id_size")

    def __init__(self, identifier, id_size, wire_size, length, head, raw, compressed):
        self.id = identifier
        self.wire_size = wire_size
        self.length = length - id_size
        self.head = head
        self._id_size = id_size
        self._raw = raw
        self._compressed = compressed

    def content(self):
        """Everything after the id."""
        if not self._compressed:
            return self._raw[self._id_size:]
        data = zlib.decompress(self._raw)
        if len(data) != self.length + self._id_size:
            raise BadData("a compressed packet has another size than it says")
        return data[self._id_size:]


class Frames:
    """Cuts the byte stream into packets."""

    def __init__(self):
        self.compressed = False  # changes in the middle of the stream, after the packet that says so
        self._rest = b""

    def feed(self, data):
        if self._rest:
            data = self._rest + data
        at, end = 0, len(data)
        while True:
            start = at
            length = shift = 0
            byte = 0x80
            while byte >= 0x80 and at < end:
                if shift > 14:
                    raise BadData("frame length wider than 21 bits")
                byte = data[at]
                length |= (byte & 0x7F) << shift
                shift += 7
                at += 1
            if byte >= 0x80 or end - at < length:
                break
            if not length:
                raise BadData("empty frame")
            stop = at + length
            yield self._packet(data, start, at, stop)
            at = stop
        self._rest = data[start:]

    def _packet(self, data, start, at, stop):
        compressed = False
        length = stop - at
        if self.compressed:
            unpacked, size = _small_varint(data, at)
            at += size
            length -= size
            if unpacked:
                compressed, length = True, unpacked
        if compressed:
            head = zlib.decompressobj().decompress(data[at:min(stop, at + FIRST_BYTES)], HEAD)
            if len(head) < min(length, HEAD):
                head = zlib.decompressobj().decompress(data[at:stop], HEAD)
        else:
            head = data[at:min(stop, at + HEAD)]
        identifier, id_size = _small_varint(head, 0)
        return Packet(identifier, id_size, stop - start, length, head[id_size:], data[at:stop], compressed)


def _small_varint(data, at):
    """Returns value and size; for ids and lengths, which are never negative."""
    value = shift = size = 0
    while True:
        if at + size >= len(data) or shift > 28:
            raise BadData("broken VarInt")
        byte = data[at + size]
        value |= (byte & 0x7F) << shift
        size += 1
        if byte < 0x80:
            return value, size
        shift += 7


def frame(identifier, content, threshold):
    """One packet ready to send. `threshold` is None before compression is on."""
    body = varint(identifier) + content
    if threshold is not None:
        body = varint(0) + body if len(body) < threshold else varint(len(body)) + zlib.compress(body)
    return varint(len(body)) + body
