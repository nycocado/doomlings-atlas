import sys
import unittest
from pathlib import Path

import numpy as np
import torch

sys.path.insert(0, str(Path(__file__).parent.parent))

import combined_signals as cs  # noqa: E402
import trained_recognition as tr  # noqa: E402


def interval(low, high, difference=0.0):
    return {"difference": difference, "95% interval": [low, high]}


class Answer(unittest.TestCase):
    def test_a_gain_that_stays_on_unseen_sets_is_a_yes(self):
        self.assertTrue(tr.answer(interval(0.004, 0.02), interval(-0.005, 0.011)).startswith("yes"))

    def test_no_sure_gain_is_a_no(self):
        self.assertTrue(tr.answer(interval(0.0, 0.02), interval(-0.005, 0.011)).startswith("no"))

    def test_a_fall_on_unseen_sets_is_a_no_and_says_how_much(self):
        found = tr.answer(interval(0.004, 0.02), interval(0.003, 0.018, 0.011))
        self.assertTrue(found.startswith("no"))
        self.assertIn("falls by 1.1 points", found)

    def test_an_interval_too_wide_to_tell_is_a_no(self):
        found = tr.answer(interval(0.004, 0.02), interval(-0.01, 0.03, 0.01))
        self.assertTrue(found.startswith("no"))
        self.assertIn("can't tell", found)


class Weights(unittest.TestCase):
    def setUp(self):
        # 3 photos of cards 0, 1, 2. The image puts card 3 first by 0.45 on the first two, and only the points know.
        self.true = np.array([0, 1, 2])
        self.images = torch.tensor([[0.5, 0, 0, 0.95], [0, 0.5, 0, 0.95], [0, 0, 0.9, 0.1]])
        self.names = np.zeros((3, 4), np.float32)
        self.points = np.array([[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 0, 0]], bool)
        self.matches = {"points": self.points, "color": np.zeros((3, 4), bool)}

    def test_takes_the_weights_that_put_most_cards_first(self):
        chosen, right = tr.choose_weights(self.images, self.names, self.matches, self.true)
        self.assertGreater(chosen["points"], 0.45)
        self.assertEqual(right, 1.0)

    def test_equal_ones_stay_nearest_to_the_present_weights(self):
        self.matches["points"] = np.zeros((3, 4), bool)
        self.assertEqual(tr.choose_weights(self.images, self.names, self.matches, self.true)[0], cs.WEIGHTS)


class UnseenSets(unittest.TestCase):
    def test_each_photo_is_judged_by_the_model_that_left_its_group_out(self):
        groups = np.array(["group 1", "group 2", "group 3", "group 1"])
        judged = {
            "group 1": {"top1": np.array([True, False, False, False])},
            "group 2": {"top1": np.array([False, True, False, True])},
            "group 3": {"top1": np.array([False, False, False, True])},
        }
        self.assertEqual(tr.by_group(judged, groups)["top1"].tolist(), [True, True, False, False])


if __name__ == "__main__":
    unittest.main()
