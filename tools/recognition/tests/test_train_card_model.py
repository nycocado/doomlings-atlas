import sys
import unittest
from pathlib import Path
from unittest import mock

import numpy as np
import torch

sys.path.insert(0, str(Path(__file__).parent.parent))
sys.path.insert(0, str(Path(__file__).parent))

from test_train_recognition import Drawn, tiny  # noqa: E402

import covered_cards as cc  # noqa: E402
import train_card_model as tcm  # noqa: E402
import train_recognition as tr  # noqa: E402
import zero_shot as zs  # noqa: E402


class WhatAPhotoTeaches(unittest.TestCase):
    def test_the_shares_of_the_parts_are_whole(self):
        self.assertAlmostEqual(sum(tcm.PARTS.values()), 1)
        self.assertEqual(set(tcm.PARTS), {"whole", *cc.STRIPS})

    def test_a_strip_shows_its_end_of_the_card(self):
        # A card with a dark top and a bright bottom.
        crop = np.zeros((zs.ART_H, zs.ART_W, 3), np.uint8)
        crop[zs.ART_H // 2 :] = 255
        dark, bright = zs.to_tensor(crop[:20]).mean().item(), zs.to_tensor(crop[-20:]).mean().item()
        with mock.patch.object(tcm, "EDGE", 0):
            for end, height in cc.STRIPS:
                strip = tcm.strip_of(crop, (end, height), np.random.default_rng(0))
                with self.subTest(end, height=height):
                    self.assertEqual(strip.shape, zs.to_tensor(crop, cc.box((end, height))).shape)
                    self.assertAlmostEqual(strip.mean().item(), bright if end == "bottom" else dark, places=4)

    def test_the_edge_of_the_next_card_is_on_the_hidden_side(self):
        crop = np.full((zs.ART_H, zs.ART_W, 3), 255, np.uint8)
        with mock.patch.object(tcm, "EDGE", 1):
            for end in ("bottom", "top"):
                strips = [tcm.strip_of(crop, (end, 0.45), np.random.default_rng(s)) for s in range(10)]
                # How far each row is from white.
                rows = np.mean(
                    [1 - (s.numpy() * zs.STD[:, None, None] + zs.MEAN[:, None, None]) for s in strips], (0, 1, 3)
                )
                shown, hidden = (rows[-1], rows[0]) if end == "bottom" else (rows[0], rows[-1])
                with self.subTest(end):
                    self.assertLess(shown, 0.01)
                    self.assertGreater(hidden, 0.1)

    def test_only_traits_are_held_out_as_strips(self):
        photos = [{"id": "trait"}] * 2 + [{"id": "age"}]
        found = tcm.held_out_pieces(photos, {"trait": "trait", "age": "age"})
        self.assertEqual(
            found,
            [
                (0, "whole"),
                (0, ("bottom", 0.45)),
                (0, ("top", 0.45)),
                (1, "whole"),
                (1, ("bottom", 0.35)),
                (1, ("top", 0.35)),
                (2, "whole"),
            ],
        )

    def test_whole_cards_bottoms_and_tops_count_the_same_when_to_stop(self):
        found = {
            "whole": {"loss": [0.0] * 8, "right": [True] * 8},
            ("bottom", 0.45): {"loss": [1.0], "right": [True]},
            ("bottom", 0.17): {"loss": [3.0], "right": [False]},
            ("top", 0.35): {"loss": [4.0], "right": [False]},
        }
        report = tcm.held_out_report(found)
        self.assertEqual(report["held out loss"], 2.0)
        self.assertEqual(report["held out top-1, bottom"], 0.5)
        self.assertEqual(report["held out top-1, short strips"], 0.0)


class SecondStage(Drawn):
    lesson, script = tcm.CardsAndStrips, tcm.SCRIPT

    def setUp(self):
        super().setUp()
        self.art = {p: {i: zs.to_tensor(x, cc.box(p)) for i, x in self.images.items()} for p in tcm.PARTS}

    def train(self, out, *given, **changed):
        return super().train(out, *given, **{"spoiled": 0.4, **changed})

    def test_the_loss_goes_down(self):
        with mock.patch.object(tr.tc, "COLORS", lambda x: x):
            history = self.train("a", epochs=20, patience=20, spoiled=0)
        self.assertLess(history[-1]["loss"], 0.7 * history[1]["loss"])
        self.assertLess(history[-1]["held out loss"], history[0]["held out loss"])

    def test_the_workers_and_an_interruption_change_nothing(self):
        self.train("whole")
        self.train("cut", 1)
        self.train("cut", None, 2)
        whole, cut = self.saved("whole")["net"], self.saved("cut")["net"]
        for k, a in whole.items():
            self.assertTrue(torch.equal(a, cut[k]), k)

    def test_it_goes_on_from_the_first_stage_and_from_no_other(self):
        with mock.patch.multiple(self, lesson=tr.WholeCards, art=self.art["whole"]):
            super().train("first", epochs=1)
        first = self.root / "first" / "best.pt"
        self.make = lambda: tr.load(first, tiny)
        self.train("a", epochs=1, lr=0.0, **{"goes on from": "first"})
        for k, a in self.saved("first", "best.pt")["net"].items():
            self.assertTrue(torch.equal(a, self.saved("a")["net"][k]), k)
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", epochs=1, lr=0.0, **{"goes on from": "another"})
        self.assertIn("goes on from", str(stopped.exception))

    def test_each_card_is_compared_with_its_look_alikes_of_the_same_part(self):
        ids = list(self.cards)
        teaching = self.lesson(
            tr.zs.both_summaries(tiny()),
            self.fit,
            self.held_out,
            self.cards,
            self.art,
            None,
            {"setup": "step1", "seed": 1, "spoiled": 0.4, "temperature": 0.05},
            "cpu",
        )
        part = ("bottom", 0.35)
        with mock.patch.multiple(tcm, ALIKE=1, RANDOM=0):
            # The last card has the bottom of the first, and nothing else of it.
            teaching.art[part][ids[-1]] = teaching.art[part][ids[0]]
            teaching.try_out()
            teaching.samples(1)
            self.assertEqual(teaching.compared(part, [0]), [0, len(ids) - 1])
            self.assertEqual(teaching.compared(part, [0, len(ids) - 1, 0]), [0, len(ids) - 1])

    def test_a_group_left_out_teaches_nothing(self):
        self.train("a", epochs=1, left_out="group 2")
        self.assertEqual(
            set(self.saved("a", "best.pt")["photos"]["card images"]), {i for i in self.cards if "overlush" not in i}
        )

    def test_a_damaged_file_names_the_command_that_makes_it_again(self):
        self.train("a", epochs=1)
        (self.root / "a" / "last.pt").write_bytes(b"text")
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", epochs=1)
        self.assertIn("run train_card_model.py again", str(stopped.exception))


if __name__ == "__main__":
    unittest.main()
