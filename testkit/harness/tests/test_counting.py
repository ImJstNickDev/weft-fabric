"""The check of the numbered items, with files like those of the probe."""
import json
import pathlib
import tempfile
import unittest

from weftkit.cmd_machines import Result
from weftkit.machines import Machine
from weftkit.plot import Plot


def machine(**more):
    settings = {"loaded": True, "loses": False, "away": False} | more
    return Machine("X1", "test", (3, 1, 1), None, None, 100, (), "", None, "minecraft:overworld", level=None, random=False, **settings)


class Counting(unittest.TestCase):
    def check(self, lines, *wrong, offset=0, comes=1, **more):
        """A chest with three of number 0 comes in tick `comes`, and the run has 100 ticks. `lines` is (tick, how many) for every change, `wrong` are parts of the complaints."""
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        plot.block(1, 0, 0, f"chest{{Items:[{plot.item(slot=0, count=3)}]}}", comes)
        result = Result([(machine(**more), plot)])
        with tempfile.TemporaryDirectory() as folder:
            folder = pathlib.Path(folder)
            (folder / "result.json").write_text('{"ticks": 100}')
            (folder / "numbers.txt").write_text("".join(f"{tick} 0 {count}\n" for tick, count in lines))
            left = lines[-1][1] if lines else 0
            (folder / "numbers.json").write_text(json.dumps({"0": {"overworld chest 1, 60, 0": left}} if left else {}))
            holders = result.count_numbers(folder, offset, 1)
        self.assertEqual(holders["test"]["chest"], left)
        found = result.items.get("test", [])
        self.assertEqual(len(found), len(wrong), found)
        for text, line in zip(wrong, found):
            self.assertIn(text, line)
        return result.gone["X1", 1]

    def test_all_there(self):
        self.check([(20, 3)])

    def test_too_many(self):
        self.check([(20, 3), (40, 4), (60, 3)], "second arm: 4 instead of 3 of number 0 in tick 40")
        self.check([(20, 4)], "4 instead of 3", loses=True)
        self.check([(20, 4)], "4 instead of 3", away=True)

    def test_missing(self):
        self.check([], "0 instead of 3")
        self.check([(20, 3), (40, 2)], "2 instead of 3 of number 0 since tick 140", offset=100)
        self.check([(20, 3), (40, 2)], "2 instead of 3", away=True)

    def test_comes_later(self):
        self.check([], comes=101)
        self.assertEqual(self.check([], comes=101, loses=True), 0)
        self.check([], "0 instead of 3", comes=101, offset=100)

    def test_missing_for_a_while(self):
        lines = [(20, 3), (40, 0), (60, 3)]
        self.check(lines, "for a while only 0 instead of 3 of number 0, in tick 40")
        self.check(lines, away=True)
        self.check(lines, loaded=False)

    def test_at_the_cursor(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        plot.block(1, 0, 0, f"chest{{Items:[{plot.item(slot=0, count=3)}]}}", 1)
        result = Result([(machine(), plot)])
        for offset, places, wrong in (0, {"cursor of somebody": 2, "chest 1, 60, 0": 1}, 0), (100, {"chest 1, 60, 0": 1}, 0), (100, {}, 1):
            with tempfile.TemporaryDirectory() as folder:
                folder = pathlib.Path(folder)
                (folder / "result.json").write_text('{"ticks": 100}')
                (folder / "numbers.txt").write_text(f"20 0 {sum(places.values())}\n")
                (folder / "numbers.json").write_text(json.dumps({"0": {f"overworld {place}": some for place, some in places.items()}}))
                result.count_numbers(folder, offset, 0)
            self.assertEqual(len(result.items.get("test", [])), wrong, "what is not saved may be gone after the restart, but nothing else")

    def test_destroyed(self):
        self.assertEqual(self.check([(20, 3), (40, 1)], loses=True), 2)
        self.assertEqual(self.check([], loses=True), 3)
        self.assertEqual(self.check([(20, 1)], loses=True, offset=100), 0, "they were destroyed before the restart")


if __name__ == "__main__":
    unittest.main()
