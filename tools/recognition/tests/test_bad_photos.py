import sys
import unittest
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))

import bad_photos as bp  # noqa: E402
import zero_shot as zs  # noqa: E402

CARD = [[400, 300], [700, 300], [700, 720], [400, 720]]


def drawn(width, height):
    """Something with edges everywhere, neither black nor white."""
    small = np.random.default_rng(0).integers(40, 200, (height // 20, width // 20, 3), np.uint8)
    return cv2.resize(small, (width, height), interpolation=cv2.INTER_NEAREST)


def changed(a, b):
    return np.abs(a.astype(float) - b).mean()


class Teaching(unittest.TestCase):
    def setUp(self):
        self.crop = drawn(zs.ART_W, zs.ART_H)

    def test_each_defect_gives_another_crop_of_the_same_size(self):
        for spoil in bp.TEACHING:
            for seed in range(20):
                with self.subTest(spoil.__name__, seed=seed):
                    found = spoil(self.crop, np.random.default_rng(seed))
                    self.assertEqual((found.shape, found.dtype), (self.crop.shape, np.uint8))
                    self.assertGreater(changed(found, self.crop), 1)

    def test_the_same_draw_gives_the_same_crop_and_another_draw_another(self):
        first, again, other = (bp.spoiled(self.crop, np.random.default_rng(s)) for s in (1, 1, 2))
        self.assertTrue((first == again).all())
        self.assertFalse((first == other).all())


class Measuring(unittest.TestCase):
    def setUp(self):
        self.photo = drawn(1500, 1000)

    def spoiled(self, defect, strength, seed=1):
        return bp.with_defect(self.photo, defect, strength, CARD, seed)

    def test_a_stronger_defect_changes_the_photo_more(self):
        for defect in bp.DEFECTS:
            found = [self.spoiled(defect, s) for s in bp.STRENGTHS]
            with self.subTest(defect):
                self.assertEqual({(x.shape, x.dtype) for x in found}, {(self.photo.shape, np.dtype(np.uint8))})
                weak, medium, strong = (changed(x, self.photo) for x in found)
                self.assertTrue(0 < weak < medium < strong, (weak, medium, strong))

    def test_every_run_measures_the_same_photo(self):
        for defect in bp.DEFECTS:
            with self.subTest(defect):
                self.assertTrue((self.spoiled(defect, "medium") == self.spoiled(defect, "medium")).all())

    def test_the_glare_has_its_share_of_the_cards_area(self):
        self.photo[:] = 100
        # Half as bright as in the middle, where the soft edge is.
        lit = self.spoiled("glare", "medium")[..., 0] > 174
        # The reflection may leave the card on one side, so its whole area counts.
        self.assertAlmostEqual(lit.sum() / (300 * 420), 0.35, delta=0.03)

    def test_a_card_with_fewer_pixels_than_asked_stays_as_it_is(self):
        small = [[400, 300], [430, 300], [430, 342], [400, 342]]
        found = bp.with_defect(self.photo, "few pixels", "strong", small, 1)
        self.assertTrue((found == self.photo).all())


if __name__ == "__main__":
    unittest.main()
