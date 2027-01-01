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


class SomePhotos(unittest.TestCase):
    def test_the_photos_that_teach_are_drawn_first(self):
        # The order of a quick try from before this function: with another, it couldn't go on.
        pick = np.random.default_rng(339).permutation
        fit, held_out = pick(1700)[:64].tolist(), pick(190)[:12].tolist()
        self.assertEqual(tr.some_photos(range(1700), range(190), 64, 339), (fit, held_out))


class Answer(unittest.TestCase):
    def answer(self, gain=(0.004, 0.02), fall=(-0.005, 0.011), fell=0.003, unseen=(-0.004, 0.018)):
        return tr.answer(interval(*gain), interval(*fall, fell), interval(*unseen, 0.007))

    def test_a_gain_that_stays_on_unseen_sets_is_a_yes(self):
        self.assertTrue(self.answer().startswith("yes"))

    def test_no_sure_gain_is_a_no(self):
        self.assertTrue(self.answer(gain=(0.0, 0.02)).startswith("no"))

    def test_a_fall_on_unseen_sets_is_a_no(self):
        found = self.answer(fall=(0.003, 0.018), fell=0.011)
        self.assertTrue(found.startswith("no"))
        self.assertIn("falls", found)

    def test_an_interval_too_wide_to_tell_is_a_no(self):
        found = self.answer(fall=(-0.01, 0.03), fell=0.01)
        self.assertTrue(found.startswith("no"))
        self.assertIn("can't tell", found)

    def test_the_fall_and_what_a_new_set_gets_are_always_given(self):
        for options in ({}, {"gain": (0.0, 0.02)}, {"fall": (0.003, 0.018)}, {"fall": (-0.01, 0.03)}):
            found = self.answer(**options)
            low, high = options.get("fall", (-0.005, 0.011))
            with self.subTest(options):
                self.assertIn(f"+0.3 points ({100 * low:+.1f} to {100 * high:+.1f})", found)
                self.assertIn("+0.7 points (-0.4 to +1.8)", found)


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


class Measured(unittest.TestCase):
    """Three groups with two cards each and a Kidney in all of them. Each model is right about the cards it is given."""

    SETS = {"group 1": "classic", "group 2": "overlush", "group 3": "imaginary-ends"}

    def setUp(self):
        self.cards = {}
        for s in self.SETS.values():
            for name in (f"{s} one", f"{s} two", "Kidney"):
                self.cards[f"{s}/{name}"] = {"id": f"{s}/{name}", "set": s, "type": "trait", "name": name}
        # Each card twice in a row: one photo of the tuning half, one of the check half.
        self.queries = [{"id": i, "scene": "A", "flash": False} for i in self.cards for _ in range(2)]
        self.nothing = np.zeros((len(self.queries), len(self.cards)), bool)

    def model(self, knows):
        ids = list(self.cards)
        sims = np.zeros(self.nothing.shape, np.float32)
        for row, q in enumerate(self.queries):
            at = ids.index(q["id"])
            sims[row, at if self.cards[q["id"]]["set"] in knows else at - 1] = 1
        return torch.from_numpy(sims)

    def differences(self, sims):
        names, matches = self.nothing.astype(np.float32), {"points": self.nothing, "color": self.nothing}
        tuning = np.arange(len(self.queries)) % 2 == 0
        ways, _, groups, fair = tr.measure(sims, names, matches, self.queries, self.cards, tuning)
        parts = {"overall": ~tuning} | {g: (groups == g) & ~tuning for g in self.SETS}
        return tr.tables(ways, parts, fair)[1]["image alone"]

    def test_the_fair_comparison_takes_the_model_without_the_next_group(self):
        everything = self.model(self.SETS.values())
        sims = {tr.UNTRAINED: everything, None: everything}
        for g, own in self.SETS.items():
            sims[g] = self.model([s for s in self.SETS.values() if s != own])
        rows = dict(self.differences(sims)[f"{tr.SAME_AMOUNT} minus {tr.UNSEEN}"])
        # Two photos a group: the Kidney isn't one of them, since no model without a group saw it.
        self.assertEqual({k: r["n"] for k, r in rows.items()}, {"overall": 6, **{g: 2 for g in self.SETS}})
        self.assertEqual({r["difference"] for r in rows.values()}, {1.0})

        # A model that knows only its previous group is right in this comparison, so the rule is the next group.
        for g, before in (("group 2", "classic"), ("group 3", "overlush"), ("group 1", "imaginary-ends")):
            sims[g] = self.model([before])
        rows = dict(self.differences(sims)[f"{tr.SAME_AMOUNT} minus {tr.UNSEEN}"])
        self.assertEqual({r["difference"] for r in rows.values()}, {1.0})

    def test_the_ticket_comparison_keeps_every_photo(self):
        everything = self.model(self.SETS.values())
        sims = {m: everything for m in (tr.UNTRAINED, None, *self.SETS)}
        self.assertEqual(dict(self.differences(sims)[f"{tr.SEEN} minus {tr.UNSEEN}"])["overall"]["n"], 9)


class SavedSignals(unittest.TestCase):
    def test_moved_corners_make_other_signals(self):
        hashes = {"a_1.jpg": "x"}
        query = {"image": "a_1.jpg", "corners": [[0, 0], [1, 0], [1, 1], [0, 1]]}
        moved = {**query, "corners": [[0, 0], [1, 0], [1, 1], [0, 2]]}
        first = tr.source_of(hashes, [query], {}, "print")
        self.assertEqual(first, tr.source_of(hashes, [dict(query)], {}, "print"))
        self.assertNotEqual(first, tr.source_of(hashes, [moved], {}, "print"))
        self.assertNotEqual(first, tr.source_of(hashes, [query], {}, "images"))


if __name__ == "__main__":
    unittest.main()
