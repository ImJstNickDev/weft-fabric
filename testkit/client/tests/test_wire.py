import random
import unittest
import zlib

from weftclient.wire import BadData, Frames, Reader, block_position, frame, string, varint


class Numbers(unittest.TestCase):
    def test_varint_known_values(self):
        for value, data in [(0, "00"), (1, "01"), (127, "7f"), (128, "8001"), (255, "ff01"), (25565, "ddc701"), (2147483647, "ffffffff07"), (-1, "ffffffff0f"), (-2147483648, "8080808008")]:
            self.assertEqual(varint(value).hex(), data)
            self.assertEqual(Reader(bytes.fromhex(data)).varint(), value)

    def test_broken_varint(self):
        for data in (b"", b"\x80", b"\xff" * 6):
            with self.assertRaises(BadData):
                Reader(data).varint()

    def test_string(self):
        self.assertEqual(Reader(string("weft \u00e8 \U0001f642")).string(), "weft \u00e8 \U0001f642")
        for data in (b"\x05abc", varint(-1)):
            with self.assertRaises(BadData):
                Reader(data).string()

    def test_block_position(self):
        self.assertEqual(block_position(0, 0, 0), bytes(8))
        self.assertEqual(block_position(1, 2, 3).hex(), "0000004000003002")
        self.assertEqual(block_position(-1, -60, -1).hex(), "ffffffffffffffc4")

    def test_short_packet(self):
        with self.assertRaises(BadData):
            Reader(b"\0\0").take(">i")


class Stream(unittest.TestCase):
    PACKETS = [(0, b""), (5, b"small"), (200, bytes(range(256)) * 40), (1, random.Random(1).randbytes(70000)), (44, bytes(300000))]

    def test_any_cut(self):
        """The packets are the same however the network cuts the stream."""
        for threshold in (None, 256):
            data = b"".join(frame(identifier, content, threshold) for identifier, content in self.PACKETS)
            for size in (7, 1000, 65536, len(data)):
                frames = Frames()
                frames.compressed = threshold is not None
                found = [packet for at in range(0, len(data), size) for packet in frames.feed(data[at:at + size])]
                self.assertEqual([(packet.id, packet.content()) for packet in found], self.PACKETS)
                self.assertEqual([packet.length for packet in found], [len(content) for _, content in self.PACKETS])
                self.assertEqual(sum(packet.wire_size for packet in found), len(data))
                self.assertTrue(all(packet.content().startswith(packet.head) for packet in found))

    def test_compression_starts_in_the_middle(self):
        frames = Frames()
        found = []
        for packet in frames.feed(frame(3, varint(256), None) + frame(2, b"x" * 500, 256)):
            found.append(packet.content())
            frames.compressed = True
        self.assertEqual(found, [varint(256), b"x" * 500])

    def test_small_packets_are_not_compressed(self):
        self.assertEqual(frame(1, b"ab", 256), b"\x04\x00\x01ab")
        self.assertNotIn(b"a" * 300, frame(1, b"a" * 300, 256))

    def test_large_packet_is_only_opened_on_demand(self):
        good = zlib.compress(b"\x2c" + random.Random(2).randbytes(50000))
        broken = good[:3000] + bytes(len(good) - 3000)
        frames = Frames()
        frames.compressed = True
        body = varint(50001) + broken
        packet, = frames.feed(varint(len(body)) + body)
        self.assertEqual((packet.id, packet.length), (44, 50000))
        with self.assertRaises(zlib.error):
            packet.content()

    def test_broken_streams(self):
        for data in (b"\xff\xff\xff\xff", b"\x00"):
            with self.assertRaises(BadData):
                list(Frames().feed(data))

    def test_wrong_size_of_a_compressed_packet(self):
        frames = Frames()
        frames.compressed = True
        body = varint(400) + zlib.compress(bytes(500))
        packet, = frames.feed(varint(len(body)) + body)
        with self.assertRaises(BadData):
            packet.content()
