import functools
import pathlib
import tempfile
import types
import unittest

from weftkit.cmd_machines import LEVEL, WIDE, Ground, areas_of
from weftkit.plot import Plot, turned

PLAIN = types.SimpleNamespace(group="", level=None)  # a machine without wishes


class Turned(unittest.TestCase):
    def check(self, state, *expected):
        """The states after one, two and three quarter turns, and the same again after four."""
        self.assertEqual([turned(state, turns) for turns in range(5)], [state, *expected, state])

    def test_facing(self):
        self.check("piston[facing=north,extended=false]", *(f"piston[facing={side},extended=false]" for side in ("east", "south", "west")))
        self.check("dropper[facing=up]", *["dropper[facing=up]"] * 3)

    def test_arms(self):
        self.check("redstone_wire[north=side,east=up]", "redstone_wire[east=side,south=up]", "redstone_wire[south=side,west=up]", "redstone_wire[west=side,north=up]")

    def test_rails(self):
        self.check("rail[shape=north_south]", "rail[shape=east_west]", "rail[shape=north_south]", "rail[shape=east_west]")
        self.check("rail[shape=ascending_east]", "rail[shape=ascending_south]", "rail[shape=ascending_west]", "rail[shape=ascending_north]")
        self.check("rail[shape=south_east]", "rail[shape=south_west]", "rail[shape=north_west]", "rail[shape=north_east]")

    def test_stairs(self):
        self.check("oak_stairs[facing=west,shape=inner_left]", *(f"oak_stairs[facing={side},shape=inner_left]" for side in ("north", "east", "south")))

    def test_other_directions(self):
        self.check("oak_log[axis=x]", "oak_log[axis=z]", "oak_log[axis=x]", "oak_log[axis=z]")
        self.check("oak_sign[rotation=14]", "oak_sign[rotation=2]", "oak_sign[rotation=6]", "oak_sign[rotation=10]")
        self.check("crafter[orientation=north_up]", "crafter[orientation=east_up]", "crafter[orientation=south_up]", "crafter[orientation=west_up]")

    def test_data_stays(self):
        data = '{Items:[{Slot:0b,id:"minecraft:stone",count:1,components:{"a":[1,2]}}]}'
        self.check(f"hopper[facing=down]{data}", *[f"hopper[facing=down]{data}"] * 3)
        self.check(f"chest{data}", *[f"chest{data}"] * 3)
        self.check(f"some-mod:minecraft/anvil[facing=north]{data}", *(f"some-mod:minecraft/anvil[facing={side}]{data}" for side in ("east", "south", "west")))

    def test_nonsense(self):
        self.assertRaises(ValueError, turned, "hopper [facing=north]", 1)


class Places(unittest.TestCase):
    def plots(self):
        return [Plot("test", (100, 60, -40), (5, 3, 2), turns) for turns in range(4)]

    def test_box_keeps_its_corner(self):
        self.assertEqual([plot.box for plot in self.plots()], [([100, 60, -40], [104, 62, -39]), ([100, 60, -40], [101, 62, -36])] * 2)

    def test_every_block_has_one_place_in_the_box(self):
        for plot in self.plots():
            low, high = plot.box
            places = {plot.at(x, y, z) for x in range(5) for y in range(3) for z in range(2)}
            self.assertEqual(len(places), 30)
            self.assertTrue(all(a <= value <= b for place in places for a, value, b in zip(low, place, high)))

    def test_neighbours_turn_like_directions(self):
        steps = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
        for plot in self.plots():
            x, _, z = plot.at(1, 0, 1)
            for name, (dx, dz) in steps.items():
                x2, _, z2 = plot.at(1 + dx, 0, 1 + dz)
                facing = turned(f"hopper[facing={name}]", plot.turns)
                self.assertEqual(facing, f"hopper[facing={next(side for side, step in steps.items() if step == (x2 - x, z2 - z))}]")

    def test_middle_of_a_block(self):
        for plot in self.plots():
            x, y, z = plot.at(3, 1, 0)
            self.assertEqual(plot.point(3.5, 1, 0.5), (x + 0.5, y, z + 0.5))


class Items(unittest.TestCase):
    def test_numbers_are_unique_and_counted(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        plot.number = 2
        self.assertEqual(plot.item(slot=4), '{Slot:4b,id:"minecraft:cobblestone",count:1,components:{"minecraft:custom_data":{weft:20000}}}')
        self.assertEqual(plot.item("mod:thing", components=',"a":1', count=9), '{id:"mod:thing",count:9,components:{"minecraft:custom_data":{weft:20001},"a":1}}')
        self.assertEqual(plot.stack("bow"), "bow[custom_data={weft:20002}] 1")
        box = plot.shulker({3: plot.item()}, slot=1, count=2)
        self.assertTrue(box.startswith('{Slot:1b,id:"minecraft:shulker_box",count:2,components:{"minecraft:custom_name":"weft 20004","minecraft:container":[{slot:3,item:{id:'), box)
        self.assertEqual(plot.numbers, {20000: 1, 20001: 9, 20002: 1, 20003: 1, 20004: 2})

    def test_a_container_has_its_number_in_its_name(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        self.assertEqual(plot.named("barrel"), 'barrel{CustomName:"weft 0"}')
        self.assertEqual(plot.named("hopper[facing=down]{Items:[]}"), 'hopper[facing=down]{CustomName:"weft 1",Items:[]}')

    def test_when_numbered_items_come(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        plot.block(1, 0, 0, plot.named("barrel"), 7)
        plot.block(0, 0, 0, f"chest{{Items:[{plot.item(slot=0, count=5)}]}}", 9)
        plot.item()  # in no command, which must not stay unnoticed
        self.assertEqual(plot.come(6), {2: 1})
        self.assertEqual(plot.come(7), {0: 1, 2: 1})
        self.assertEqual(plot.come(9), {0: 1, 1: 5, 2: 1})

    def test_the_other_place_belongs_to_the_same_machine(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1), 1, "minecraft:the_nether", "m3")
        there = plot.beside("minecraft:overworld", (80, 60, 0), (2, 1, 1))
        there.item()
        plot.item()
        there.block(1, 0, 0, "stone", 7)
        self.assertEqual(plot.numbers, {0: 1, 1: 1})
        self.assertEqual(plot.commands, {7: ["setblock 81 60 0 stone"]})
        self.assertEqual([other.name for other in plot.others], ["test, there"])


class FarApart(unittest.TestCase):
    def test_every_place_gets_land_of_its_own(self):
        ground = Ground(WIDE)
        plot = Plot("test", ground.take(PLAIN, "border along x", (5, 4, 3), 1), (5, 4, 3), 1, tag="m0")
        plot.ground = functools.partial(ground.take, PLAIN, "border along x")
        there, further = plot.apart((9, 4, 3)), plot.apart((3, 2, 1), 2)
        corners = [place.corner for place in (plot, there, further)]
        for axis, other in ((0, 1), (0, 2), (1, 2)):
            self.assertGreater(max(abs(corners[axis][0] - corners[other][0]), abs(corners[axis][2] - corners[other][2])), WIDE * 16 - 20)
        self.assertEqual([place.turns for place in plot.others], [0, 2])
        self.assertEqual([place.dimension for place in plot.others], [plot.dimension] * 2)
        self.assertIs(there.random, plot.random)

    def test_position_of_the_middle(self):
        x, y, z = Ground(WIDE).take(PLAIN, "border along z", (6, 4, 2), 1)
        self.assertEqual(((x + 1) % (WIDE * 16), y + 2, (z + 3) % (WIDE * 16)), (0, LEVEL, 8))
        x, _, z = Ground(WIDE).take(PLAIN, "corner of regions", (2, 2, 2), 0)
        self.assertEqual(((x + 1) % 512, (z + 1) % 512), (0, 0))

    def areas(self, lines, enough):
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        plot.beside("minecraft:overworld", (800, 60, 0), (3, 1, 1))
        with tempfile.TemporaryDirectory() as name:
            folder = pathlib.Path(name)
            (folder / "weftkit").mkdir()
            (folder / "weftkit/areas.txt").write_text("".join("\t".join(line) + "\n" for line in lines))
            return areas_of(folder, plot, enough)

    def test_areas_meet_and_part(self):
        first, second = "test", "test, there"
        apart = [("1", "4", first), ("3", "5", second)]  # in the first tick only one of them has land
        self.assertEqual(self.areas(apart, 2), (2,))
        self.assertEqual(self.areas([*apart, ("1", "0", "somebody else"), ("50", "4", second), ("70", "5", second)], 2), (2, 1, 2))
        self.assertEqual(self.areas([*apart, ("50", "-1", second), ("70", "5", second)], 2), (2,))
        self.assertEqual(self.areas([*apart, ("50", "4", second)], 1), (1,))
        self.assertEqual(self.areas([], 2), ())


class Travel(unittest.TestCase):
    def test_chunks_are_named_by_a_block(self):
        plot = Plot("test", (-20, 60, 32), (40, 1, 1), 1)
        plot.load(39, 0, 5)
        plot.unload(39, 0, 9)
        self.assertEqual(plot.commands, {5: ["forceload add -20 71"], 9: ["forceload remove -20 71"]})

    def test_the_place_a_player_goes_to_needs_land(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1))
        name = plot.player(0.5, 0, 0.5)
        plot.send(name, "minecraft:the_end", 100, 70, 4000, 10)
        self.assertEqual(plot.visits, [("minecraft:the_end", 100, 4000)])
        self.assertEqual(plot.commands[10], [f"execute in minecraft:the_end run tp {name} 100.5 70 4000.5"])
        self.assertTrue(set(plot.commands[12]) <= plot.unsure)


class Commands(unittest.TestCase):
    def test_commands(self):
        plot = Plot("test", (0, 60, 0), (3, 1, 1), 1, "minecraft:the_end")
        plot.block(2, 0, 0, "observer[facing=west]")
        plot.pulse(0, 0, 0, 20)
        plot.summon("minecart", 0.5, 0, 0.5, "Tags:[a]", motion=(0.5, 0, 0), facing="east", tick=5)
        plot.expect(2, 0, 0, "observer[facing=west]", 7)
        self.assertEqual(plot.commands, {
            1: ["execute in minecraft:the_end run setblock 0 60 2 observer[facing=north]"],
            5: ["execute in minecraft:the_end run summon minecart 0.5 60 0.5 {Tags:[a],Motion:[0.0d,0.0d,0.5d],Rotation:[0f,0f]}"],
            7: ["execute in minecraft:the_end run execute if block 0 60 2 observer[facing=north]"],
            20: ["execute in minecraft:the_end run setblock 0 60 0 redstone_block"],
            22: ["execute in minecraft:the_end run setblock 0 60 0 air"],
        })


class Chunks(unittest.TestCase):
    def test_what_is_still_loaded_at_the_restart(self):
        plot = Plot("test", (0, 60, 0), (48, 1, 1))
        for x in (8, 24, 40):
            plot.load(x, 0, 1)
        plot.unload(24, 0, 10)
        plot.unload(40, 0, 10)
        plot.load(40, 0, 20)
        plot.unload(8, 0, 30)
        self.assertEqual(plot.kept(30), ["forceload add 8 0", "forceload add 40 0"])
        self.assertEqual(plot.kept(31), ["forceload add 40 0"])


if __name__ == "__main__":
    unittest.main()
