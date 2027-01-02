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


    def test_no_player_dies_right_after_coming(self):
        """For 60 ticks nothing hurts a player who has just come, also after the restart."""
        flows = [machine for machine in machines.load() if machine.group == "flows"]
        for _, plot in layout(flows, 1):
            came = {}
            for tick, commands in sorted(plot.commands.items()):
                for command in commands:
                    what, player, *more = command.split()
                    if what == "player" and more[0] == "spawn":
                        came[player] = tick
                    elif what == "damage" and "generic_kill" in more:
                        since = max(came.get(player, 0), plot.restart if tick > plot.restart else 0)
                        self.assertGreaterEqual(tick - since, 60, f"{plot.name}: {command} in tick {tick}")

if __name__ == "__main__":
    unittest.main()
