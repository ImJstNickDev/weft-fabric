"""What the harness makes of the files that a run with areas leaves."""
import argparse
import pathlib
import tempfile
import unittest

from weftkit import engine
from weftkit.cmd_machines import races


def use(what, stack):
    return f"{what}\t{stack}"


NOT_SEEN = "\t"
WRITES = use("area 1 writes", "a.Shared.add < a.Mob.tick")
READS = use("area 2 reads", "a.Shared.get < a.Cart.tick")


class Engine(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = pathlib.Path(folder.name)
        self.addCleanup(engine._shared.clear)
        engine._shared.clear()
        engine._shared["a.Cache", "*"] = "always the same"

    def run_folder(self, name, *lines):
        """`lines` are (field, first use, second use)."""
        folder = self.folder / name
        (folder / "weftkit").mkdir(parents=True)
        (folder / "weftkit/races.txt").write_text("".join(f"{field}\t3\t57\t{first}\t{second}\n" for field, first, second in lines))
        return folder

    def test_both_stacks_are_shown(self):
        race, = races(self.run_folder("one", ("a.Shared.list", WRITES, READS), ("a.Cache.size", WRITES, READS)), None)
        text = str(race)
        for part in ("a.Shared.list, 3 times", "round 57", "area 1 writes", "at a.Mob.tick", "area 2 reads", "at a.Cart.tick"):
            self.assertIn(part, text)

    def test_a_run_is_repeated_for_the_first_stack(self):
        first = self.run_folder("one", ("a.Shared.list", NOT_SEEN, READS), ("a.Shared.rare", NOT_SEEN, READS))
        second = self.run_folder("two", ("a.Shared.list", WRITES, READS), ("a.Other.new", WRITES, READS))
        asked = []
        found = races(first, lambda fields: asked.append(fields) or second)
        self.assertEqual(asked, [{"a.Shared.list", "a.Shared.rare"}])
        self.assertEqual([(race.field, race.is_complete) for race in found], [("a.Shared.rare", False), ("a.Shared.list", True)])
        self.assertIn("the first area was not seen", str(found[0]))

    def test_a_run_is_not_repeated_for_what_may_be_shared(self):
        self.assertEqual(races(self.run_folder("one", ("a.Cache.size", NOT_SEEN, READS)), lambda fields: self.fail("repeated")), [])

    def test_a_collection_without_a_name_is_judged_by_who_uses_it(self):
        def why(first, second, who="area 1 writes"):
            return engine.Race(engine.NAMELESS, 1, 1, ((who, first), ("area 2 reads", second))).why_harmless()

        engine._shared["a.Table", "get()"] = "has a lock"
        self.assertEqual(why("java.util.HashMap.put < a.Table.get < b.C.d", "java.util.HashMap.get < a.Cache.any"), "has a lock")
        self.assertTrue(why("java.util.HashMap.merge < weftfabric.testkit.probe.Turns.call", "a.Table.get"))
        self.assertIsNone(why("java.util.HashMap.put < a.Table.get", "java.util.HashMap.get < a.Other.get"))
        self.assertIsNone(why("java.util.HashMap.put < a.Table.put", "java.util.HashMap.get < a.Table.get"))
        self.assertIsNone(why("", "java.util.HashMap.get < a.Table.get", who=""))

    def test_the_list_of_what_may_be_shared(self):
        engine._shared.clear()
        self.assertTrue(engine.may_be_shared())
        self.assertTrue(all(engine.may_be_shared().values()))

    def test_why_it_stopped(self):
        self.assertIsNone(engine.why_stopped(self.folder))
        file = self.folder / engine.STOPPED
        file.parent.mkdir(parents=True)
        file.write_text("# what this file is\n\nsomething happened\nmore\n")
        self.assertIn("something happened (", engine.why_stopped(self.folder))

    def test_options_that_do_nothing(self):
        args = argparse.Namespace(stall=True, late_calls=0, touches=False)
        self.assertEqual(engine.pressure(args, "threads"), {"stall": True, "lateCalls": 0, "touches": False})
        for form in ("one", ""):
            self.assertRaises(SystemExit, engine.pressure, args, form)


if __name__ == "__main__":
    unittest.main()
