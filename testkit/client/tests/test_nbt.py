import gzip
import struct
import unittest

from weftclient import nbt
from weftclient.wire import BadData

EVERYTHING = {
    "byte": nbt.Byte(-5), "short": nbt.Short(300), "int": nbt.Int(-70000), "long": nbt.Long(1 << 40), "float": nbt.Float(0.5), "double": nbt.Double(-1e300),
    "bytes": nbt.ByteArray([1, -2]), "ints": nbt.IntArray([1, -70000]), "longs": nbt.LongArray([1 << 60]),
    "text": "plain, \u00e8, \U0001f642 and \0", "empty list": nbt.List(), "empty strings": nbt.List([], nbt.STRING),
    "lists": nbt.List([nbt.List([nbt.Int(1)]), nbt.List()]), "compounds": nbt.List([{}, {"a": {"b": nbt.Byte(1)}}]),
}


def file(content):
    return b"\x0a\0\0" + content


class Nbt(unittest.TestCase):
    def test_round_trip(self):
        data = nbt.write(EVERYTHING)
        for form in (data, gzip.compress(data)):
            again = nbt.read(form)
            self.assertEqual(again, EVERYTHING)
            self.assertEqual({name: type(value) for name, value in again.items()}, {name: type(value) for name, value in EVERYTHING.items()})
            self.assertEqual(nbt.write(again), data)
        self.assertEqual(nbt.read(data)["empty strings"].kind, nbt.STRING)

    def test_known_bytes(self):
        self.assertEqual(nbt.write({"name": "Bananrama"}).hex(), "0a0000" "080004" "6e616d65" "0009" "42616e616e72616d61" "00")

    def test_text_as_java_writes_it(self):
        self.assertIn(bytes.fromhex("0006" "eda0bdedb982"), nbt.write({"": "\U0001f642"}))
        self.assertIn(bytes.fromhex("0002" "c080"), nbt.write({"": "\0"}))
        self.assertEqual(nbt.read(nbt.write({"": "\ud83d"})), {"": "\ud83d"})

    def test_hostile_input(self):
        cases = {
            "empty": b"", "no compound": b"\x01\0\0\x01", "cut off": nbt.write(EVERYTHING)[:-9], "data after the end": nbt.write({}) + b"\0", "unknown type": file(b"\x0d\0\0"),
            "huge list": file(b"\x09\0\0\x03" + struct.pack(">i", 2 ** 31 - 1)), "huge list of nothing": file(b"\x09\0\0\0" + struct.pack(">i", 2 ** 31 - 1)),
            "huge array": file(b"\x0b\0\0" + struct.pack(">i", 2 ** 31 - 1)), "negative array": file(b"\x07\0\0" + struct.pack(">i", -1)),
            "nested compounds": file(b"\x0a\0\0" * 5000), "nested lists": file(b"\x09\0\0" + b"\x09\0\0\0\x01" * 5000), "broken text": file(b"\x08\0\0\0\x01\xff"),
            "gzip bomb": gzip.compress(bytes(nbt.MAX_BYTES + 1)), "cut off gzip": gzip.compress(nbt.write(EVERYTHING))[:-12], "broken gzip": b"\x1f\x8b" + bytes(50),
        }
        for name, data in cases.items():
            with self.subTest(name), self.assertRaises(BadData):
                nbt.read(data)

    def test_deepest_allowed_nesting(self):
        value = nbt.List()
        for _ in range(nbt.MAX_DEPTH - 2):
            value = nbt.List([value])
        self.assertEqual(nbt.read(nbt.write({"": value})), {"": value})

    def test_unknown_python_types(self):
        for value in (1, None, [1], nbt.List([nbt.Int(1), nbt.Byte(1)])):
            with self.assertRaises(TypeError):
                nbt.write({"": value})

    def test_text_of_a_chat_component(self):
        component = {"translate": "disconnect.reason", "with": nbt.List([{"": "you"}, {"text": "fly"}]), "extra": nbt.List([{"text": "!"}])}
        self.assertEqual(nbt.read_text(b"\x0a" + nbt.write(component)[3:]), "disconnect.reason! (you, fly)")
        self.assertEqual(nbt.read_text(b"\x08\0\x02no"), "no")
