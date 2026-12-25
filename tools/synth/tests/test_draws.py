import collections
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent / "scripts"))

from draws import draw  # noqa: E402

LIGHTS = ["cafe", "room", "park", "lounge"]
SHOTS = ["overview", "close"]


class Draws(unittest.TestCase):
    def test_same_index_same_draw_on_every_machine(self):
        # Literals, so a change of the algorithm (which changes every photo) shows.
        got = [draw(1, "B", i, "light", LIGHTS) for i in range(1000, 1006)]
        self.assertEqual(got, ["lounge", "lounge", "cafe", "lounge", "park", "lounge"])

    def test_seed_changes_the_draw(self):
        one, two = ([draw(s, "B", i, "light", LIGHTS) for i in range(50)] for s in (1, 2))
        self.assertNotEqual(one, two)

    def test_every_shot_gets_every_light(self):
        seen = collections.Counter(
            (draw(1, "C", i, "shot", SHOTS), draw(1, "C", i, "light", LIGHTS)) for i in range(1000, 1800)
        )
        self.assertEqual(len(seen), 8)
        self.assertGreater(min(seen.values()), 60)  # 100 expected of each


if __name__ == "__main__":
    unittest.main()
