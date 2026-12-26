import contextlib
import json
import sys
import tempfile
import unittest
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))

import photo_set as ps  # noqa: E402
import training_photos as tp  # noqa: E402

CARD = [[100, 100], [160, 100], [160, 184], [100, 184]]


class Folders(unittest.TestCase):
    """Folders like tools/synth's output, with small photos that all differ."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.noise = np.random.default_rng(0)

    def photo(self, folder, name, cards=None, like=None):
        """cards: (corners, visible, face up). like: a photo to copy byte by byte."""
        for d in ("final", "labels"):
            (self.root / folder / d).mkdir(parents=True, exist_ok=True)
        cards = [
            {"id": "classic/traits/x", "face_up": up, "visible_fraction": visible, "corners": corners}
            for corners, visible, up in cards or [(CARD, 1.0, True)]
        ]
        label = {"image": f"{name}.jpg", "scene": name[0].upper(), "width": 300, "height": 400, "flash": False}
        (self.root / folder / "labels" / f"{name}.json").write_text(json.dumps({**label, "cards": cards}))
        path = self.root / folder / "final" / f"{name}.jpg"
        if like:
            path.write_bytes((self.root / like).read_bytes())
        else:
            cv2.imwrite(str(path), self.noise.integers(0, 255, (40, 30, 3), np.uint8))

    def measured(self, n=10):
        for i in range(n):
            self.photo("measured", f"a_{1000 + i}")
        for table in range(5000, 5004):
            for view in range(3):
                self.photo("measured", f"c_{table}_v{view}")

    def load(self, *extra, share=0.25, seed=1):
        return tp.load(self.root / "measured", [self.root / e for e in extra], share, seed)

    @contextlib.contextmanager
    def refused(self, *words):
        with self.assertRaises(SystemExit) as stopped:
            yield
        for word in words:
            self.assertIn(word, str(stopped.exception))


def names(photos):
    return {p["image"].removesuffix(".jpg") for p in photos}


class Split(Folders):
    def test_trains_on_the_tuning_half_and_scene_c_only(self):
        self.measured(4)
        fit, held_out = self.load()
        tables = {f"c_{t}_v{v}" for t in range(5000, 5004) for v in range(3)}
        self.assertEqual(names(fit) | names(held_out), {"a_1000", "a_1002"} | tables)

    def test_views_of_one_table_stay_on_one_side(self):
        self.measured()
        fit, held_out = self.load()
        self.assertEqual(len(held_out), 1 + 3)
        self.assertFalse({n[:6] for n in names(fit)} & {n[:6] for n in names(held_out)})

    def test_the_seed_decides_the_split(self):
        self.measured(40)
        self.assertEqual(self.load(), self.load())
        self.assertNotEqual(names(self.load()[1]), names(self.load(seed=2)[1]))

    def test_the_split_does_not_depend_on_where_the_folders_are(self):
        self.measured(20)
        for i in range(20):
            self.photo("extra", f"a_{10000 + i}")
        before = names(self.load("extra")[1])
        (self.root / "extra").rename(self.root / "zebra")
        (self.root / "measured").rename(self.root / "zoo")
        (self.root / "measured").symlink_to(self.root / "zoo")
        self.assertEqual(names(self.load("zebra")[1]), before)

    def test_every_extra_photo_is_for_training(self):
        self.measured(4)
        self.photo("extra", "a_10000")
        self.photo("extra", "a_10001")
        self.photo("more", "b_10000")
        fit, held_out = self.load("extra", "more")
        self.assertLessEqual({"a_10000", "a_10001", "b_10000"}, names(fit) | names(held_out))

    def test_an_extra_folder_without_photos_says_so(self):
        self.measured(4)
        with self.refused("extra", "no scene A or B photos"):
            self.load("extra")

    def test_a_photo_still_to_be_rendered_is_named(self):
        self.measured(4)
        self.photo("extra", "a_10000")
        self.photo("extra", "a_10001")
        (self.root / "extra/final/a_10000.jpg").unlink()
        with self.refused("a_10000.jpg", "missing"):
            self.load("extra")


class SamePhotoTwice(Folders):
    def setUp(self):
        super().setUp()
        self.measured(4)

    def test_an_extra_with_a_measured_number_is_refused(self):
        self.photo("extra", "a_1001")
        with self.refused("a_1001.jpg", "same number"):
            self.load("extra")

    def test_an_extra_view_of_a_measured_table_is_refused(self):
        self.photo("extra", "c_5000_v9")
        with self.refused("c_5000_v9.jpg", "same number"):
            self.load("extra")

    def test_a_measured_photo_under_another_number_is_refused(self):
        self.photo("extra", "a_10000", like="measured/final/a_1001.jpg")
        with self.refused("a_10000.jpg", "a_1001.jpg", "same photo"):
            self.load("extra")

    def test_two_extra_folders_with_one_number_are_refused(self):
        self.photo("extra", "a_10000")
        self.photo("more", "a_10000")
        with self.refused("a_10000.jpg", "same number"):
            self.load("extra", "more")

    def test_a_check_photo_copied_into_the_tuning_half_is_refused(self):
        self.photo("measured", "a_1002", like="measured/final/a_1001.jpg")
        with self.refused("a_1002.jpg", "a_1001.jpg", "same photo"):
            self.load()

    def test_a_model_that_saw_the_check_half_is_refused(self):
        queries = ps.load_queries(self.root / "measured", tp.MIN_VISIBLE)[0]
        check = tp.identified(self.root / "measured", tp.check_half(queries))
        fit, held_out = self.load()
        tp.refuse_shared(fit + held_out, check, "training", "the check half")
        with self.refused("a_1003.jpg"):
            tp.refuse_shared(fit + check[1:], check, "training", "the check half")


class Cards(Folders):
    def cards(self, name):
        fit, held_out = self.load()
        return next((p["cards"] for p in fit + held_out if names([p]) == {name}), None)

    def test_scenes_a_and_b_teach_only_their_main_card(self):
        self.measured(4)
        other = [[200, 200], [260, 200], [260, 284], [200, 284]]
        self.photo("measured", "a_1000", [(CARD, 1.0, True), (other, 1.0, True)])
        self.assertEqual(self.cards("a_1000"), [CARD])

    def test_scene_c_teaches_each_card_that_can_be_seen_whole_enough(self):
        self.measured(4)
        outside = [[-5, 100], [55, 100], [55, 184], [-5, 184]]
        tiny = [[100, 100], [130, 100], [130, 142], [100, 142]]
        self.photo(
            "measured",
            "c_5000_v0",
            [(CARD, 1.0, True), (CARD, 0.4, True), (CARD, 1.0, False), (outside, 0.9, True), (tiny, 1.0, True)],
        )
        self.assertEqual(self.cards("c_5000_v0"), [CARD])

    def test_a_photo_without_such_a_card_is_left_out(self):
        self.measured(4)
        self.photo("measured", "c_5000_v0", [(CARD, 0.4, True)])
        self.assertIsNone(self.cards("c_5000_v0"))


if __name__ == "__main__":
    unittest.main()
