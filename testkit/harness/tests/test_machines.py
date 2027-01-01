"""The plan of every machine can be built. Without this a wrong name shows up only after the servers before it have run."""
import unittest

from weftkit import machines
from weftkit.cmd_machines import layout


class Plans(unittest.TestCase):
    def test_every_copy_of_every_machine(self):
        for machine in machines.load():
            with self.subTest(machine.id):
                copies = layout([machine], 1)
                self.assertEqual(len(copies), len(machine.copies))


if __name__ == "__main__":
    unittest.main()
