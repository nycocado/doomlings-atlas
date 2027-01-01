import sys
import tempfile
import types
import unittest
from pathlib import Path

import numpy as np
import torch

sys.path.insert(0, str(Path(__file__).parent.parent))

import bad_and_covered as bc  # noqa: E402
import recognition_photos as rp  # noqa: E402
import train_card_model as tcm  # noqa: E402
import trained_recognition as trec  # noqa: E402


class WhoJudges(unittest.TestCase):
    def test_each_photo_goes_to_the_model_that_saw_its_set_and_to_the_one_that_did_not(self):
        def model(number):
            return types.SimpleNamespace(
                cards={"whole": [0, 0]}, similarities=lambda x, _: np.full((len(x), 2), number)
            )

        models = {
            (m, left_out): model(10 * i + j)
            for i, m in enumerate((bc.TODAY, bc.NEW))
            for j, left_out in enumerate((None, *rp.GROUPS))
        }
        found = bc.by_way(models, ["group 2", "group 1", "group 2"], [None] * 3, "whole")
        self.assertEqual(
            {way: x[:, 0].tolist() for way, x in found.items()},
            {
                "today": [0, 0, 0],
                "new": [10, 10, 10],
                "today, without the set": [2, 1, 2],
                "new, without the set": [12, 11, 12],
            },
        )


class WholeCards(unittest.TestCase):
    def answers(self, sure, right):
        """Every way gives the same answers: how far the first card is ahead, and whether it is right."""
        sure, right = np.array(sure), np.array(right)
        judged = {"top1": right, "top5": right, "sure": sure, "opens right": right}
        return {"found": right, **{f"{way}: {k}": v for way in bc.WAYS for k, v in judged.items()}}

    def test_the_margin_comes_from_the_tuning_half_and_the_counts_from_the_check_half(self):
        tuning = np.array([True, False] * 3)
        original = self.answers([0.5, 0.4, 0.3, 0.05, 0.02, 0.2], [True, True, True, False, False, True])
        spoiled = self.answers([0.31, 0.09, 0.01], [True, False, False])
        report = bc.whole_report({(bc.ORIGINAL, None): original, ("blur", "weak"): spoiled}, tuning)
        self.assertEqual(
            report["margins"][bc.NEW][0],
            (
                "chosen again",
                {
                    "margin": 0.3,
                    "open, tuning": 2,
                    "wrong, tuning": 0,
                    "open, check": 1,
                    "wrong, check": 0,
                },
            ),
        )
        opened = dict(report["opened / wrong, of those"])
        self.assertEqual([opened[c]["new, its own margin"] for c in ("original", "blur weak")], ["1 / 0", "1 / 0"])
        self.assertEqual([opened[c]["new, margin 0.0806"] for c in ("original", "blur weak")], ["2 / 0", "2 / 1"])
        top1 = dict(report["top-1"])
        self.assertEqual(
            [(top1[c]["n"], top1[c]["new"]) for c in ("original", "blur weak")], [(3, 0.6667), (3, 0.3333)]
        )


class CoveredCards(unittest.TestCase):
    def test_counts_each_end_by_the_tallest_strip_that_fits_and_by_each_height(self):
        covered = [{"end": "bottom"}, {"end": "bottom"}, {"end": "top"}]
        # One shows 35% of the card, the others 28%.
        fits = np.array(
            [[False, True, True, True, True], [False, False, True, True, True], [False, False, True, True, True]]
        )
        right = np.array([[False, True, False, True, True], [False, False, True, True, False], [False] * 5])
        report = bc.covered_report(covered, {"fits": fits, **{way: right for way in bc.WAYS}})
        bottom, top = (dict(rows) for rows in report.values())
        self.assertEqual(
            {k: (r["n"], r["new"]) for k, r in bottom.items()},
            {
                bc.TALLEST: (2, 1.0),
                "45%": (0, None),
                "35%": (1, 1.0),
                "28%": (2, 0.5),
                "22%": (2, 1.0),
                "17%": (2, 0.5),
            },
        )
        self.assertEqual((top[bc.TALLEST]["n"], top[bc.TALLEST]["new"]), (1, 0.0))


class WhatItRefuses(unittest.TestCase):
    CARDS = {"classic/traits/one": {"id": "classic/traits/one", "set": "classic", "type": "trait", "name": "one"}}

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.path = Path(tmp.name, "best.pt")

    def stopped(self, model, recipe, photo="x"):
        content = {
            "net": {},
            "settings": {**trec.which_training("step1", None), **recipe},
            "photos": {
                "training": {"a_10000.jpg": {"sha256": photo, "cards": list(self.CARDS)}},
                "held out": {},
                "card images": {i: "z" for i in self.CARDS},
            },
        }
        torch.save(content, self.path)
        try:
            bc.refuse_seen({(model, None): self.path}, self.CARDS, [{"image": "c_5000_v1.jpg", "sha256": "table"}])
        except SystemExit as e:
            return str(e)
        return None

    def test_the_models_can_not_be_swapped_and_the_first_stage_is_not_the_new_model(self):
        whole = tcm.recipe(tcm.SECOND)
        self.assertIsNone(self.stopped(bc.TODAY, {}))
        self.assertIsNone(self.stopped(bc.NEW, whole))
        self.assertIn("spoiled", self.stopped(bc.TODAY, whole))
        self.assertIn("spoiled", self.stopped(bc.NEW, {}))
        self.assertIn("trained with another", self.stopped(bc.NEW, tcm.recipe(tcm.FIRST)))

    def test_a_model_that_learned_from_a_table_photo_is_refused(self):
        self.assertIn("c_5000_v1.jpg", self.stopped(bc.NEW, tcm.recipe(tcm.SECOND), "table"))


if __name__ == "__main__":
    unittest.main()
