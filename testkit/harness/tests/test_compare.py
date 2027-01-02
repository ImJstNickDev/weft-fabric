import pathlib
import tempfile
import unittest

from weftkit.compare import first_event

EVENT = "1\tplace 1\tblock 1 2 3 is stone\tA.b:1\n"
STATE = "1\tminecraft:overworld\tentity minecraft:pig#7: x={}\t\n"


class FirstEvent(unittest.TestCase):
    def explain(self, *traces):
        with tempfile.TemporaryDirectory() as folder:
            runs = [pathlib.Path(folder, name) for name in ("one", "two")]
            for run, trace in zip(runs, traces):
                (run / "weftkit").mkdir(parents=True)
                (run / "weftkit/trace.txt").write_text(trace)
            return "\n".join(first_event(*runs, ["place 1"]))

    def test_an_event_comes_before_a_state(self):
        text = self.explain(EVENT + STATE.format(1), EVENT.replace("stone", "sand") + STATE.format(2))
        self.assertIn("is stone", text)
        self.assertNotIn("pig", text)

    def test_a_state_is_shown_if_the_events_are_equal(self):
        text = self.explain(EVENT + STATE.format(1), EVENT + STATE.format(2))
        self.assertIn("the state of 1 things is different", text)
        self.assertIn("x=2", text)

    def test_equal_traces(self):
        self.assertIn("the traces are equal", self.explain(EVENT + STATE.format(1), EVENT + STATE.format(1)))


if __name__ == "__main__":
    unittest.main()
