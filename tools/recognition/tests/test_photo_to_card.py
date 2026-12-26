import contextlib
import sys
import tempfile
import unittest
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))

import photo_to_card as p2c  # noqa: E402


class Upright(unittest.TestCase):
    CARD = [[0, 0], [63, 0], [63, 88], [0, 88]]

    def test_the_short_side_goes_on_top_whichever_corner_comes_first(self):
        for start in range(4):
            corners = np.roll(self.CARD, -start, axis=0)
            for quad in p2c.upright(corners):
                self.assertEqual(np.linalg.norm(quad[1] - quad[0]), 63)

    def test_the_two_orientations_are_half_a_turn_apart(self):
        a, b = p2c.upright(self.CARD)
        np.testing.assert_array_equal(np.roll(a, 2, axis=0), b)


class Rankings(unittest.TestCase):
    def test_the_orientation_with_the_highest_score_gives_the_ranking(self):
        scores = np.array([[0.1, 0.9, 0.2], [0.8, 0.3, 0.1], [0.5, 0.1, 0.2], [0.1, 0.2, 0.7]], np.float32)
        best = p2c.rankings(scores, [0, 2], 3)
        np.testing.assert_array_equal(best[0], scores[0])
        np.testing.assert_array_equal(best[2], scores[3])

    def test_a_photo_without_a_detection_is_never_sure(self):
        sure = p2c.certainty(p2c.rankings(np.array([[0.5, 0.2], [0.1, 0.1]], np.float32), [1], 2), [1])
        self.assertEqual(sure[0], -np.inf)
        self.assertAlmostEqual(sure[1], 0.3, places=6)


class Difference(unittest.TestCase):
    def interval(self, gained, lost, same):
        a = np.array([True] * gained + [False] * lost + [True] * same)
        b = np.array([False] * gained + [True] * lost + [True] * same)
        return p2c.difference(a, b)

    def test_matches_the_normal_interval_of_a_paired_difference(self):
        # 40 gained and 10 lost of 1000: 0.03 +- 1.96 * sqrt(0.05 - 0.03 ** 2) / sqrt(1000).
        d = self.interval(40, 10, 950)
        self.assertEqual((d["difference"], d["only the first right"], d["only the second right"]), (0.03, 40, 10))
        np.testing.assert_allclose(d["95% interval"], [0.0163, 0.0437], atol=0.0011)

    def test_equal_gains_and_losses_are_chance(self):
        low, high = self.interval(20, 20, 960)["95% interval"]
        self.assertLess(low, 0)
        self.assertGreater(high, 0)

    def test_the_answer_names_the_image_models_that_gain(self):
        yes, no = {"95% interval": [0.001, 0.03]}, {"95% interval": [0.0, 0.03]}
        self.assertEqual(p2c.verdict({"step1": yes, "best": yes}), "yes, with every image model")
        self.assertEqual(p2c.verdict({"step1": yes, "best": no}), "only with step1")
        self.assertEqual(p2c.verdict({"step1": no, "best": no}), "no")


class Opening(unittest.TestCase):
    # From the surest photo to the least sure.
    SURE = np.array([0.9, 0.8, 0.7, 0.6, 0.5, 0.4, 0.3, -np.inf])
    RIGHT = np.array([True, True, True, False, True, True, False, False])

    def test_the_point_opens_as_many_photos_as_the_wrong_share_allows(self):
        # 1 of the first 6 is wrong (17%), and 2 of the first 7 (29%).
        self.assertEqual(p2c.opening_point(self.SURE, self.RIGHT, 0.2), 0.4)
        self.assertEqual(p2c.opening_point(self.SURE, self.RIGHT, 0.0), 0.7)

    def test_photos_that_are_equally_sure_open_together(self):
        sure = np.array([0.9, 0.5, 0.5])
        self.assertEqual(p2c.opening_point(sure, np.array([True, True, False]), 0.0), 0.9)

    def test_there_may_be_no_such_point(self):
        self.assertIsNone(p2c.opening_point(np.array([0.9, 0.5]), np.array([False, True]), 0.1))

    def test_counts_what_opens_and_what_opens_wrong(self):
        row = p2c.opened(self.SURE, self.RIGHT, 0.4, np.ones(8, bool))
        self.assertEqual(row, {"open directly": 0.75, "wrong, of those": 0.1667, "wrong": 1})


class SavedSignals(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name) / "signals.npz"
        self.hashes = {"a_1.jpg": "x", "a_2.jpg": "y"}
        self.found = [None, [[0, 0], [1, 0], [1, 1], [0, 1]]]
        p2c.save_signals(self.path, self.hashes, self.found, {"names": np.ones((2, 3))})

    @contextlib.contextmanager
    def refused(self):
        with self.assertRaises(SystemExit) as stopped:
            yield
        self.assertIn(str(self.path), str(stopped.exception))

    def test_come_back_for_the_same_photos_and_corners(self):
        signals = p2c.load_signals(self.path, self.hashes, self.found)
        np.testing.assert_array_equal(signals["names"], np.ones((2, 3)))

    def test_are_refused_for_other_photos_or_corners(self):
        with self.refused():
            p2c.load_signals(self.path, {**self.hashes, "a_2.jpg": "z"}, self.found)
        with self.refused():
            p2c.load_signals(self.path, self.hashes, [None, None])


if __name__ == "__main__":
    unittest.main()
