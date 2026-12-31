import unittest

from weftclient.contents import digest
from weftclient.wire import string, varint


def listed(items):
    return varint(len(items)) + b"".join(items)


def numbered(numbers):
    return listed([varint(number) for number in numbers])


def tags(order, numbers):
    return listed([string(name) + listed([string("b") + numbered(numbers), string("a") + listed([])][::order]) for name in ("block", "item")][::order])


def registries(order, second="b"):
    rows = [varint(5) + listed([string("a")]), varint(1) + listed([string(second), string("c")])]
    return listed([string("") + listed([string("block") + b"\1" + listed([string("mod") + listed(rows[::order])])])]) + bytes(100)


def recipes(order, numbers, end):
    return listed([string("a") + numbered(numbers), string("b") + listed([])][::order]) + end


class Contents(unittest.TestCase):
    def test_order_does_not_matter_but_content_does(self):
        for name, first, same, other in [
            ("update_tags", tags(1, [1, 2]), tags(-1, [2, 1]), tags(1, [1, 3])),
            ("update_recipes", recipes(1, [1, 2], b"rest"), recipes(-1, [2, 1], b"rest"), recipes(1, [1, 2], b"tail")),
            ("registries of fabric", registries(1), registries(-1), registries(1, second="x")),
            ("commands", b"ab", b"ab", b"ba"),
        ]:
            with self.subTest(name):
                self.assertEqual(digest(name, first), digest(name, same))
                self.assertNotEqual(digest(name, first), digest(name, other))
