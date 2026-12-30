import json
import sys
import unittest
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))
sys.path.insert(0, str(Path(__file__).parent))

from test_training_photos import CARD, Folders  # noqa: E402

import recognition_photos as rp  # noqa: E402
import zero_shot as zs  # noqa: E402

UNDER = [[140, 120], [200, 120], [200, 204], [140, 204]]
AWAY = [[200, 250], [260, 250], [260, 334], [200, 334]]


def card(set_name, name, number=""):
    return {"id": f"{set_name}/traits/{name}{number}", "set": set_name, "type": "trait", "name": name}


def by_id(*cards):
    return {c["id"]: c for c in cards}


class Groups(unittest.TestCase):
    def test_every_card_of_the_app_is_in_one_balanced_group(self):
        cards = zs.load_cards()
        groups = rp.groups_of(cards)
        self.assertEqual(groups.keys(), cards.keys())
        for g in rp.GROUPS:
            share = list(groups.values()).count(g) / len(cards)
            self.assertTrue(0.28 < share < 0.38, (g, share))

    def test_a_set_without_a_group_is_refused(self):
        with self.assertRaises(SystemExit) as stopped:
            rp.groups_of(by_id(card("a-new-set", "x")))
        self.assertIn("a-new-set", str(stopped.exception))

    def test_leaving_a_group_out_takes_its_cards_and_their_namesakes(self):
        cards = by_id(card("classic", "Kidney"), card("overlush", "Kidney"), card("overlush", "Bloom"))
        self.assertEqual(rp.left_out_cards(cards, "group 1"), {"classic/traits/Kidney", "overlush/traits/Kidney"})
        self.assertEqual(rp.left_out_cards(cards, None), set())

    def test_the_same_drawing_in_two_groups_is_refused(self):
        cards = by_id(card("classic", "One"), card("overlush", "Two"), card("upgrade", "Three"))
        rng = np.random.default_rng(0)
        one, other = (rng.integers(0, 255, (757, 541, 3), np.uint8) for _ in range(2))
        near = cv2.convertScaleAbs(one, alpha=0.9, beta=5)
        rp.refuse_same_drawing(cards, dict(zip(cards, (one, other, near))).get)
        with self.assertRaises(SystemExit) as stopped:
            rp.refuse_same_drawing(cards, dict(zip(cards, (one, near, other))).get)
        self.assertIn("overlush/traits/Two", str(stopped.exception))

    def test_namesakes_may_share_a_drawing(self):
        cards = by_id(card("classic", "Kidney"), card("overlush", "Kidney"))
        same = np.random.default_rng(0).integers(0, 255, (757, 541, 3), np.uint8)
        rp.refuse_same_drawing(cards, lambda i: same)


class Teaching(Folders):
    def label(self, folder, name, cards, scene=None):
        """cards: (id, corners, height, face up)"""
        self.photo(folder, name)
        path = self.root / folder / "labels" / f"{name}.json"
        lab = json.loads(path.read_text(encoding="utf-8"))
        lab["cards"] = [
            {"id": i, "corners": c, "height_mm": h, "face_up": up, "visible_fraction": 1.0} for i, c, h, up in cards
        ]
        path.write_text(json.dumps(lab), encoding="utf-8")

    def taught(self, *extra, share=0.2):
        return rp.load(self.root / "measured", [self.root / e for e in extra], share, 1)

    def test_only_the_extra_photos_teach(self):
        self.measured()
        for i in range(10):
            self.photo("extra", f"a_{10000 + i}")
        fit, held_out = self.taught("extra")
        self.assertEqual((len(fit), len(held_out)), (8, 2))
        self.assertTrue(all(p["image"].startswith("a_100") for p in fit + held_out))

    def test_no_extra_photos_is_refused(self):
        self.measured()
        with self.refused("--extra"):
            self.taught()

    def test_a_photo_of_either_half_is_refused(self):
        self.measured()
        for number in (1000, 1001):
            self.photo("extra", "a_10000", like=f"measured/final/a_{number}.jpg")
            self.photo("extra", "a_10001")
            with self.subTest(number=number), self.refused("a_10000.jpg", f"a_{number}.jpg", "same photo"):
                self.taught("extra")

    def test_a_table_photo_is_refused_too_since_it_measures_the_covered_cards(self):
        self.measured()
        self.photo("measured", "c_5000_v1")
        self.photo("extra", "a_10000", like="measured/final/c_5000_v1.jpg")
        self.photo("extra", "a_10001")
        with self.refused("a_10000.jpg", "c_5000_v1.jpg", "same photo"):
            self.taught("extra")

    def seen(self, name, *others):
        self.label("extra", name, [("main", CARD, 1.0, True), *others])
        return rp.cards_in_crop(self.root / "extra", {"image": f"{name}.jpg"})

    def test_a_card_on_top_of_the_main_one_is_in_its_crop(self):
        self.assertEqual(self.seen("b_1", ("top", UNDER, 2.0, True)), ["main", "top"])

    def test_cards_below_beside_or_face_down_are_not(self):
        others = [("below", UNDER, 0.5, True), ("beside", AWAY, 2.0, True), ("back", UNDER, 2.0, False)]
        self.assertEqual(self.seen("b_1", *others), ["main"])

    def test_nothing_covers_a_held_card_but_the_hand(self):
        self.assertEqual(self.seen("a_1", ("table", UNDER, 2.0, True)), ["main"])

    def test_a_photo_with_a_left_out_card_in_its_crop_does_not_teach(self):
        photos = [{"image": "1", "cards": ["x"]}, {"image": "2", "cards": ["x", "y"]}, {"image": "3", "cards": ["y"]}]
        self.assertEqual([p["image"] for p in rp.without(photos, {"y"})], ["1"])


class Crop(unittest.TestCase):
    def setUp(self):
        # A white card on a red table.
        self.photo = np.zeros((400, 300, 3), np.uint8)
        self.photo[..., 0] = 255
        cv2.fillConvexPoly(self.photo, np.int32(CARD), (255, 255, 255))

    def test_nothing_around_the_card_is_left(self):
        rng = np.random.default_rng(0)
        for _ in range(20):
            crop = rp.teaching_crop(self.photo, CARD, rng)
            # Red is the table, and the only thing here with much more red than both others. The edge pixels mix.
            color = crop[0, 0].astype(int)
            table = (np.abs(crop.astype(int) - (255, 0, 0)).sum(2) < 60) & (np.abs(color - (255, 0, 0)).sum() > 120)
            self.assertLess(table.mean(), 0.002)

    def test_without_noise_the_card_fills_the_crop_but_its_round_corners(self):
        crop = rp.teaching_crop(self.photo, CARD)
        self.assertEqual(crop.shape, (zs.ART_H, zs.ART_W, 3))
        self.assertEqual(crop[0, 0].tolist(), [128, 128, 128])
        self.assertGreater((crop > 200).all(2).mean(), 0.98)

    def test_the_noise_moves_the_card_a_little(self):
        corners = rp.noisy(CARD, np.random.default_rng(0))
        moved = np.linalg.norm(corners - np.array(CARD), axis=1)
        self.assertTrue(((moved > 0) & (moved <= rp.NOISE * 60 + 1e-6)).all())


class WhatTheWeightsSaw(unittest.TestCase):
    def setUp(self):
        self.cards = by_id(card("classic", "Kidney"), card("overlush", "Kidney"), card("overlush", "Bloom"))
        self.measured = [{"image": "a_1000.jpg", "sha256": "m"}]
        self.saved = {
            "settings": {"setup": "best", "left out": "group 1"},
            "photos": {
                "training": {"a_10000.jpg": {"sha256": "x", "cards": ["overlush/traits/Bloom"]}},
                "held out": {"a_10001.jpg": {"sha256": "y", "cards": ["overlush/traits/Bloom"]}},
                "card images": {"overlush/traits/Bloom": "z"},
            },
        }

    def check(self, setup="best", left_out="group 1"):
        rp.refuse_what_it_saw("w.pt", self.saved, {"setup": setup, "left out": left_out}, self.cards, self.measured)

    def refused(self, *words, **options):
        with self.assertRaises(SystemExit) as stopped:
            self.check(**options)
        for w in words:
            self.assertIn(w, str(stopped.exception))

    def test_clean_weights_pass(self):
        self.check()

    def test_a_left_out_card_anywhere_is_refused(self):
        for side in ("training", "held out"):
            self.saved["photos"][side]["b_10002.jpg"] = {"sha256": "q", "cards": ["overlush/traits/Kidney"]}
            with self.subTest(side):
                self.refused(side, "overlush/traits/Kidney")
            del self.saved["photos"][side]["b_10002.jpg"]
        self.saved["photos"]["card images"]["classic/traits/Kidney"] = "k"
        self.refused("card images", "classic/traits/Kidney")

    def test_a_measured_photo_is_refused(self):
        self.saved["photos"]["held out"]["a_10009.jpg"] = {"sha256": "m", "cards": []}
        self.refused("a_10009.jpg", "a_1000.jpg")

    def test_weights_of_another_group_are_refused(self):
        self.refused("group 1", left_out="group 2")

    def test_weights_of_another_model_are_refused(self):
        self.refused("setup", "best", setup="step1")

    def test_weights_with_every_set_must_have_seen_every_card(self):
        self.saved["settings"]["left out"] = None
        self.refused("card images", left_out=None)


if __name__ == "__main__":
    unittest.main()
