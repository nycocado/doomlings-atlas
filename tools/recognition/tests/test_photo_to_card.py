import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import cv2
import numpy as np
import torch

sys.path.insert(0, str(Path(__file__).parent.parent))

import photo_set as ps  # noqa: E402
import photo_to_card as p2c  # noqa: E402
import trained_corners as tc  # noqa: E402
import training_photos as tp  # noqa: E402
import zero_shot as zs  # noqa: E402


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

    def test_a_right_card_from_a_poor_outline_is_not_a_wrong_card(self):
        ranked = {"top1": np.array([True, True, False]), "top5": np.array([True, True, True])}
        found = np.array([True, False, True])
        counted, opens_right = p2c.judged(ranked, found)
        self.assertEqual(counted["top1"].tolist(), [True, False, False])
        self.assertEqual(opens_right.tolist(), [True, True, False])

    def test_counts_what_opens_and_what_opens_wrong(self):
        row = p2c.opened(self.SURE, self.RIGHT, 0.4, np.ones(8, bool))
        self.assertEqual(row, {"open directly": 0.75, "wrong, of those": 0.1667, "wrong": 1})


class Corners(unittest.TestCase):
    def test_the_share_within_a_size_is_given_of_the_found_and_of_all_cards(self):
        card = np.array([[0.0, 0], [100, 0], [100, 140], [0, 140]])
        query = {"corners": card.tolist()}
        # One right, one off by 5% of the width, one on another card and one with nothing.
        found = [card.tolist(), (card + [5, 0]).tolist(), (card + [500, 0]).tolist(), None]
        rows = dict(p2c.accuracy([query] * 4, found, {}, {"overall": np.ones(4, bool)}))
        self.assertEqual(rows["overall"]["found"], 0.5)
        self.assertEqual(rows["overall"]["all corners within 2%, of the found"], 0.5)
        self.assertEqual(rows["overall"]["all corners within 2%, of all cards"], 0.25)


class FewPhotos(unittest.TestCase):
    def test_every_photo_stays_in_its_half(self):
        queries = list(range(20))
        self.assertEqual(p2c.some_pairs(queries, 1), queries)
        self.assertEqual(p2c.some_pairs(queries, 4), [0, 1, 8, 9, 16, 17])


class Folder(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)

    @contextlib.contextmanager
    def refused(self, *words):
        with self.assertRaises(SystemExit) as stopped:
            yield
        for word in words:
            self.assertIn(word, str(stopped.exception))


class Labels(Folder):
    def test_saved_detections_are_judged_by_the_labels_of_today(self):
        for d in ("final", "labels"):
            (self.root / d).mkdir()
        cv2.imwrite(str(self.root / "final" / "a_1000.jpg"), np.zeros((8, 8, 3), np.uint8))
        card = np.array([[0.0, 0], [100, 0], [100, 140], [0, 140]])

        def queries(corners):
            shown = {"id": "x", "face_up": True, "visible_fraction": 1.0, "corners": corners.tolist()}
            label = {"image": "a_1000.jpg", "scene": "A", "flash": False, "cards": [shown]}
            (self.root / "labels" / "a_1000.json").write_text(json.dumps(label), encoding="utf-8")
            return ps.load_queries(self.root, tp.MIN_VISIBLE)[0]

        path = self.root / "detections-sam2.json"
        ps.save_results(path, ps.photo_hashes(self.root, queries(card)), [card.tolist()])
        for corners, found in ((card, 1.0), (card + [500, 0], 0.0)):
            today = queries(corners)
            saved, _ = ps.load_results(path, self.root, today)
            rows = dict(p2c.accuracy(today, saved, {}, {"overall": np.ones(1, bool)}))
            self.assertEqual(rows["overall"]["found"], found)


class Photos(Folder):
    def setUp(self):
        super().setUp()
        for d in ("final", "labels"):
            (self.root / d).mkdir()
        for i in range(4):
            card = {"id": "x", "face_up": True, "visible_fraction": 1.0, "corners": [[0, 0], [1, 0], [1, 1], [0, 1]]}
            label = {"image": f"a_{1000 + i}.jpg", "scene": "A", "flash": False, "cards": [card]}
            (self.root / "labels" / f"a_{1000 + i}.json").write_text(json.dumps(label), encoding="utf-8")
            cv2.imwrite(str(self.root / "final" / f"a_{1000 + i}.jpg"), np.full((8, 8, 3), 50 * i, np.uint8))
        self.queries = ps.load_queries(self.root, tp.MIN_VISIBLE)[0]
        self.hashes = ps.photo_hashes(self.root, self.queries)


class SeenPhotos(Photos):
    """The check that the trained detector is not measured on photos it saw."""

    def refuse(self, training, held_out):
        weights = self.root / "best.pt"
        photos = {"training": training, "held out": held_out}
        torch.save({"net": {}, "settings": tc.NETWORK, "photos": photos}, weights)
        p2c.refuse_seen(weights, self.root, self.queries)

    def test_the_tuning_half_may_have_been_seen(self):
        self.refuse({"a_1000.jpg": self.hashes["a_1000.jpg"]}, {"a_1002.jpg": self.hashes["a_1002.jpg"]})

    def test_a_check_photo_seen_in_training_or_held_out_is_refused(self):
        seen = {"a_1003.jpg": self.hashes["a_1003.jpg"]}
        with self.refused("a_1003.jpg", "training", "check half"):
            self.refuse(seen, {})
        with self.refused("a_1003.jpg", "held out", "check half"):
            self.refuse({}, seen)

    def test_a_check_photo_is_known_under_another_number_and_a_number_with_another_photo(self):
        with self.refused("a_9000.jpg", "same photo as a_1001.jpg"):
            self.refuse({"a_9000.jpg": self.hashes["a_1001.jpg"]}, {})
        with self.refused("a_1001.jpg", "same number"):
            self.refuse({"a_1001.jpg": "another"}, {})


class OtherNetwork(Photos):
    def test_its_weights_are_refused_before_any_detector_runs(self):
        weights = self.root / "best.pt"
        torch.save({"net": {}, "photos": {}, "settings": {"size": 64}}, weights)
        args = ["photo_to_card.py", "--data", str(self.root), "--out", str(self.root), "--weights", str(weights)]
        for more in ([], ["--reuse"]):
            with (
                self.subTest(more),
                mock.patch.object(sys, "argv", args + more),
                mock.patch.object(zs, "load_cards", return_value={}),
                mock.patch.object(p2c, "detect", side_effect=AssertionError("a detector ran")),
                contextlib.redirect_stdout(io.StringIO()),
                self.refused(str(weights), "starting weights", "batch norm eps"),
            ):
                p2c.main()


class SavedDetections(Folder):
    def test_a_file_that_does_not_say_which_weights_made_it_is_refused(self):
        path = self.root / "detections-sam2.json"
        with self.refused(str(path), "doesn't say", "make it again"):
            p2c.check_detections(path, {"seconds": 0.1}, "sam2@1")

    def test_other_weights_are_refused(self):
        extra = {"seconds": 0.1, "parameters": 5, "made_by": "sam2@1"}
        p2c.check_detections("x", extra, "sam2@1")
        with self.refused("other weights"):
            p2c.check_detections("x", extra, "sam2@2")


class SavedSignals(Folder):
    def setUp(self):
        super().setUp()
        self.path = self.root / "signals.npz"
        self.hashes = {"a_1.jpg": "x", "a_2.jpg": "y"}
        self.found = [None, [[0, 0], [1, 0], [1, 1], [0, 1]]]
        self.enterContext(mock.patch.object(zs, "ASSETS", str(self.root)))
        (self.root / "kidney.webp").write_bytes(b"art")
        self.cards = {"kidney": {"id": "kidney", "name": "Kidney", "image": "kidney.webp"}}
        p2c.save_signals(self.path, self.made_from(), {"names": np.ones((2, 3))})

    def made_from(self, hashes=None, found=None, cards=None):
        return p2c.made_from(hashes or self.hashes, found or self.found, cards or self.cards)

    def test_come_back_for_the_same_photos_corners_and_cards(self):
        signals = p2c.load_signals(self.path, self.made_from())
        self.assertEqual(list(signals), ["names"])
        np.testing.assert_array_equal(signals["names"], np.ones((2, 3)))

    def test_are_refused_for_other_photos_or_corners(self):
        for other in (self.made_from(hashes={**self.hashes, "a_2.jpg": "z"}), self.made_from(found=[None, None])):
            with self.refused(str(self.path), "delete it, and the next run makes it again"):
                p2c.load_signals(self.path, other)

    def test_are_refused_after_a_fix_of_the_card_data_or_a_card_image(self):
        renamed = {"kidney": {**self.cards["kidney"], "name": "Kidneys"}}
        with self.refused(str(self.path)):
            p2c.load_signals(self.path, self.made_from(cards=renamed))
        (self.root / "kidney.webp").write_bytes(b"new art")
        with self.refused(str(self.path)):
            p2c.load_signals(self.path, self.made_from())

    def test_only_the_missing_ones_are_read(self):
        read = []

        def reader(*names):
            return lambda: read.append(names) or {n: np.zeros((2, 3)) for n in names}

        readers = {("names",): reader("names"), ("step1",): reader("step1"), ("best",): reader("best")}
        signals = p2c.complete({"names": np.ones((2, 3))}, readers, lambda s: None)
        self.assertEqual(read, [("step1",), ("best",)])
        self.assertEqual(set(signals), {"names", "step1", "best"})
        self.assertEqual(signals["names"].sum(), 6)


if __name__ == "__main__":
    unittest.main()
