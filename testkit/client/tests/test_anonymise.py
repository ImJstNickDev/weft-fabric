import contextlib
import gzip
import io
import json
import pathlib
import struct
import tempfile
import unittest
import unittest.mock

import anonymise
from weftclient import nbt
from weftclient.connection import offline_uuid

PERSON = "Marlow_7"  # invented
SHORT = "To"  # a second player, whose name is also a part of harmless words
RARE = "attic"  # stands for everything only one player has
IDS = [f"00000000-0000-4000-8000-00000000000{number}" for number in range(6)]
PLACE = nbt.List([nbt.Double(-31337.5), nbt.Double(71.0), nbt.Double(8191.25)])


def item(name, **components):
    return {"id": name, "count": nbt.Int(1), "components": {f"minecraft:{key}": value for key, value in components.items()}}


def player_file(number):
    unique = [f"pack:{RARE}"] if number == 0 else []
    letter = item("minecraft:written_book", written_book_content={"title": {"raw": RARE}, "author": PERSON, "pages": nbt.List([{"raw": RARE}])})
    sword = item("minecraft:diamond_sword", custom_name=PERSON, lore=nbt.List([RARE]), enchantments={"minecraft:sharpness": nbt.Int(5), "x": nbt.Int(-31337), **dict.fromkeys(unique, nbt.Int(1))},
                 damage=nbt.Int(12), custom_data={"owner": PERSON}, attribute_modifiers=nbt.List([{"id": RARE}]))
    chest = item("minecraft:shulker_box", custom_name=RARE, container=nbt.List([
        {"slot": nbt.Int(0), "item": sword}, {"slot": nbt.Int(1), "item": letter}, {"slot": nbt.Int(2), "item": item("minecraft:bundle", bundle_contents=nbt.List([letter, sword]))},
        {"slot": nbt.Int(3), "item": item("minecraft:compass", lodestone_tracker={"target": {"pos": nbt.IntArray([-31337, 71, 8191]), "dimension": "minecraft:overworld"}})},
    ]))
    return {
        "DataVersion": nbt.Int(4556), "Pos": PLACE, "Rotation": nbt.List([nbt.Float(1), nbt.Float(2)]), "Dimension": f"pack:{RARE}", "UUID": nbt.IntArray([0, 16384, -2147483648, number]),
        "LastDeathLocation": {"pos": nbt.IntArray([-31337, 71, 8191]), "dimension": "minecraft:overworld"}, "respawn": {"pos": nbt.IntArray([-31337, 71, 8191])},
        "Tags": nbt.List(["member", f"friend_of_{PERSON}", *unique]), "CustomName": PERSON, "bukkit": {"lastKnownName": PERSON},
        "Inventory": nbt.List([sword | {"Slot": nbt.Byte(0)}, chest | {"Slot": nbt.Byte(9)},
                               item("minecraft:player_head", profile={"name": PERSON, "id": nbt.IntArray([1, 2, 3, 4])}) | {"Slot": nbt.Byte(10)},
                               item("minecraft:potion", potion_contents={"potion": "minecraft:healing", "custom_name": RARE}) | {"Slot": nbt.Byte(11)}]),
        "EnderItems": nbt.List([], nbt.COMPOUND), "equipment": {"head": sword, RARE: sword},
        "recipeBook": {"recipes": nbt.List(["minecraft:torch", *unique]), "toBeDisplayed": nbt.List([], nbt.STRING), "isGuiOpen": nbt.Byte(1)},
        "cardinal_components": {"mod:homes": {RARE: PLACE}}, "abilities": {"flying": nbt.Byte(1)},
    }


ADVANCEMENTS = {
    "minecraft:story/root": {"criteria": {"crafting_table": "2024-03-02 21:14:09 +0100"}, "done": True},
    "pack:met_everybody": {"criteria": {PERSON: "2024-03-02 21:14:09 +0100", "anybody": "2024-03-02 21:14:09 +0100"}, "done": False},
    f"pack:friend_of/{PERSON.lower()}": {"criteria": {"met": "2024-03-02 21:14:09 +0100"}, "done": True},
    f"pack:{IDS[1]}": {"criteria": {}, "done": False}, f"pack:{PERSON.lower()}s_house": {"criteria": {}, "done": True},
    f"pack:friend_of/{SHORT.lower()}": {"criteria": {}, "done": True}, "DataVersion": 4556,
}
STATISTICS = {"stats": {"minecraft:custom": {"minecraft:play_time": 1234567, "minecraft:jump": 7}, "minecraft:used": {f"mod:{PERSON}": 5}}, "DataVersion": 4556}


class Anonymise(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.server = pathlib.Path(folder.name)
        self.world, self.out = self.server / "world", self.server / "out"
        for name in anonymise.FOLDERS:
            (self.world / name).mkdir(parents=True)
        for number in range(4):
            self.put(number, player_file(number), ADVANCEMENTS, STATISTICS)
        (self.server / "usercache.json").write_text(json.dumps([{"name": PERSON, "uuid": IDS[0]}, {"name": SHORT}, "broken", {"name": 5}]))

    def put(self, number, player, advancements, statistics):
        (self.world / "playerdata" / f"{IDS[number]}.dat").write_bytes(gzip.compress(nbt.write(player)))
        (self.world / "advancements" / f"{IDS[number]}.json").write_text(json.dumps(advancements))
        (self.world / "stats" / f"{IDS[number]}.json").write_text(json.dumps(statistics))

    def run_it(self, count=25):
        with contextlib.redirect_stdout(io.StringIO()) as output:
            anonymise.anonymise(self.world, self.out, count)
        return output.getvalue()

    def read(self, number=1):
        name = offline_uuid(f"p{number:02d}")
        return (nbt.read((self.out / "playerdata" / f"{name}.dat").read_bytes()), json.loads((self.out / "advancements" / f"{name}.json").read_text()),
                json.loads((self.out / "stats" / f"{name}.json").read_text()))

    def test_nothing_private_is_left(self):
        output = self.run_it()
        written = [file.read_bytes() for file in self.out.rglob("*") if file.is_file()]
        self.assertEqual(len(written), 12)
        everything = b"".join(gzip.decompress(data) if data[:2] == b"\x1f\x8b" else data for data in written).lower() + output.encode().lower()
        for private in (PERSON, RARE, "friend", "overworld", "2024", "homes", *IDS):
            self.assertFalse(private.lower().encode() in everything, private)
        for place in (struct.pack(">d", -31337.5), struct.pack(">i", -31337), struct.pack(">i", 8191), struct.pack(">2i", 0, 16384)):
            self.assertFalse(place in everything, place)
        self.assertEqual({file.stem for file in self.out.rglob("*") if file.is_file()}, {str(offline_uuid(f"p{number:02d}")) for number in range(1, 5)})

    def test_what_costs_the_server_time_is_kept(self):
        self.run_it()
        player, advancements, statistics = self.read()
        sword = {"id": "minecraft:diamond_sword", "count": 1, "components": {"minecraft:enchantments": {"minecraft:sharpness": 5}, "minecraft:damage": 12}}
        book = {"id": "minecraft:written_book", "count": 1, "components": {}}
        self.assertEqual(player["Inventory"][0], sword | {"Slot": 0})
        self.assertEqual(player["Inventory"][1]["components"], {"minecraft:container": [
            {"slot": 0, "item": sword}, {"slot": 1, "item": book}, {"slot": 2, "item": {"id": "minecraft:bundle", "count": 1, "components": {"minecraft:bundle_contents": [book, sword]}}},
            {"slot": 3, "item": {"id": "minecraft:compass", "count": 1, "components": {}}}]})
        self.assertEqual(player["Inventory"][3]["components"], {"minecraft:potion_contents": {"potion": "minecraft:healing"}})
        self.assertEqual((player["equipment"], player["Tags"], player["DataVersion"]), ({"head": sword}, ["member"], 4556))
        self.assertEqual(player["recipeBook"], {"recipes": ["minecraft:torch"], "toBeDisplayed": []})
        self.assertEqual(advancements, {
            "minecraft:story/root": {"criteria": {"crafting_table": anonymise.SOME_DAY}, "done": True},
            "pack:met_everybody": {"criteria": {"anybody": anonymise.SOME_DAY}, "done": False}, "DataVersion": 4556,
        })
        self.assertEqual(statistics, {"stats": {"minecraft:custom": {"minecraft:play_time": 1200000, "minecraft:jump": 7}, "minecraft:used": {}}, "DataVersion": 4556})

    def test_the_most_active_players_are_chosen(self):
        for number in range(4):
            self.put(number, player_file(number) | {"Tags": nbt.List(["often" if number else "never"])}, ADVANCEMENTS, {"stats": {"minecraft:custom": {"minecraft:play_time": number}}})
        output = self.run_it(count=3)
        self.assertIn("3 synthetic players from 4 real ones", output)
        self.assertEqual([self.read(number)[0]["Tags"] for number in (1, 2, 3)], [["often"]] * 3)

    def test_old_and_broken_files(self):
        self.put(4, player_file(4) | {"DataVersion": nbt.Int(3000)}, ADVANCEMENTS, STATISTICS)
        nested = b"\x0a\0\0" * 3000
        for name, data in [(IDS[5], nested), ("00000000-0000-4000-8000-0000000000aa", b""), ("00000000-0000-4000-8000-0000000000ab", gzip.compress(bytes(nbt.MAX_BYTES + 1)))]:
            (self.world / "playerdata" / f"{name}.dat").write_bytes(data)
        (self.world / "playerdata" / f"{PERSON}.dat").write_bytes(b"")
        (self.world / "playerdata" / "00000000-0000-4000-8000-0000000000ac.dat").symlink_to(self.server / "usercache.json")
        (self.world / "playerdata" / "00000000-0000-4000-8000-0000000000ad.dat").mkdir()
        (self.world / "advancements" / f"{IDS[0]}.json").write_text("[" * 200000)
        (self.world / "stats" / f"{IDS[1]}.json").write_bytes(b"\xff\xfe\x00")
        output = self.run_it()
        self.assertIn("4 synthetic players from 5 real ones", output)
        self.assertIn("7 files could not be read", output)

    def test_wrong_types_everywhere(self):
        wrong = [nbt.Int(5), "text", nbt.List([nbt.List(["a"])]), {"a": {"b": "c"}}, nbt.IntArray([1])]
        for number in range(4):
            value = wrong[number]
            self.put(number, {key: value for key in player_file(0)} | {"Inventory": nbt.List([{"id": value, "count": value, "components": value}])},
                     ["x", {"minecraft:a": "x"}, {"minecraft:a": {"criteria": 3}}, 7][number], [[], {"stats": 1}, {"stats": {"a": [1]}}, {"stats": {"a": {"b": "c"}}}][number])
        self.run_it()
        for file in self.out.rglob("*.dat"):
            self.assertEqual(set(nbt.read(file.read_bytes())) - {"DataVersion", "Inventory", "EnderItems", "Tags", "equipment", "recipeBook"}, set())

    def test_impossible_numbers(self):
        for number in range(4):
            bow = item("minecraft:bow", damage=nbt.Float("nan"), repair_cost=nbt.Double("inf"))
            self.put(number, player_file(number) | {"Inventory": nbt.List([bow])}, ADVANCEMENTS | {"DataVersion": 10 ** 400}, STATISTICS)
        self.run_it()
        player, advancements, _ = self.read()
        self.assertEqual((player["Inventory"][0]["components"], advancements["DataVersion"]), ({}, None))

    def test_a_wrong_folder_is_an_error(self):
        self.world = self.server
        with self.assertRaises(SystemExit):
            self.run_it()

    def test_a_missing_list_of_names_is_reported(self):
        (self.server / "usercache.json").unlink()
        self.assertIn("WARNING", self.run_it())

    def test_output_is_new_and_not_in_the_repository(self):
        for out in (self.server, anonymise.REPOSITORY / "testkit/client/players"):
            with self.assertRaises(SystemExit), unittest.mock.patch("sys.argv", ["anonymise.py", str(self.world), str(out)]):
                anonymise.main()
