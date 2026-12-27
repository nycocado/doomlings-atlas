import tempfile
import unittest
from pathlib import Path

from pictures import BLUE, DAY, RED, changed, picture, rows, screen, version
from PIL import Image

from comparison import compare
from crops import Piece, crop_around, sheet
from folder import save_images
from raster import Box, Size

PAPER_COLOR = (0xFF, 0xF4, 0xE8)
RED_COLOR = (0xEB, 0x42, 0x44)
BLUE_COLOR = (0x01, 0x92, 0xD0)
BESIDE = (0x80, 0x80, 0x80)


class CropAround(unittest.TestCase):
    def test_a_small_change_has_at_least_260x118_around_it(self):
        self.assertEqual(crop_around(Box(500, 1000, 40, 40), Size(1000, 2000)), Box(390, 961, 260, 118))

    def test_a_large_change_has_44_more_at_the_sides_and_34_above_and_below(self):
        self.assertEqual(crop_around(Box(300, 500, 300, 200), Size(1000, 2000)), Box(256, 466, 388, 268))

    def test_a_crop_stays_inside_the_image(self):
        self.assertEqual(crop_around(Box(0, 1990, 10, 10), Size(1000, 2000)), Box(0, 1936, 135, 64))

    def test_a_crop_of_more_than_half_of_the_image_is_none(self):
        # With what is around them, 400x200 and 400x201 of an image of 400x400.
        self.assertEqual(crop_around(Box(44, 100, 312, 132), Size(400, 400)), Box(0, 66, 400, 200))
        self.assertIsNone(crop_around(Box(44, 100, 312, 133), Size(400, 400)))


class Sheet(unittest.TestCase):
    def test_the_pieces_stand_side_by_side_four_times_as_large(self):
        old, new = picture(30, 20, (Box(0, 0, 30, 20), BLUE)), picture(30, 20, (Box(0, 0, 30, 20), RED))

        shown = sheet([[Piece.whole(old), Piece.whole(new)]])

        self.assertEqual(shown.size, (24 + 120 + 24 + 120 + 24, 24 + 80 + 24))
        self.assertEqual([shown.getpixel((x, 60)) for x in (24, 143, 168, 287)], [BLUE_COLOR] * 2 + [RED_COLOR] * 2)
        self.assertEqual([shown.getpixel((x, 60)) for x in (23, 144, 167, 288)], [BESIDE] * 4)

    def test_a_large_image_is_reduced_to_a_sheet_of_1500(self):
        self.assertEqual(sheet([[Piece.whole(picture(2904, 100))]]).size, (1500, 24 + 50 + 24))

    def saved(self, version):
        """The sheet of the only change of a comparison."""
        with tempfile.TemporaryDirectory() as folder:
            comparison = compare([version])
            save_images(comparison, [version], Path(folder))
            with Image.open(Path(folder, f"look/{comparison.changes[-1].id}.png")) as image:
                return image.convert("RGB")

    def test_a_change_is_shown_before_on_the_left_and_after_on_the_right(self):
        icon = Box(180, 400, 40, 40)
        name = f"dir/AboutScreenshot{DAY}"

        shown = self.saved(version(name, name, screen((icon, BLUE)), screen((icon, RED))))

        # Crops of 260x118 in two columns, 1428 / 520 times as large: the icon is in the middle of each.
        self.assertEqual(shown.size, (24 + 714 + 24 + 714 + 24, 24 + 324 + 24))
        self.assertEqual(shown.getpixel((24 + 357, 24 + 162)), BLUE_COLOR)
        self.assertEqual(shown.getpixel((762 + 357, 24 + 162)), RED_COLOR)

    def test_a_change_only_in_the_image_after_is_shown_at_the_same_place_before(self):
        shown = self.saved(changed(f"AboutScreenshot{DAY}", (Box(180, 400, 40, 40), RED)))

        self.assertEqual(shown.getpixel((24 + 357, 24 + 162)), PAPER_COLOR)
        self.assertEqual(shown.getpixel((762 + 357, 24 + 162)), RED_COLOR)

    def test_what_moved_is_outlined_where_it_was_and_where_it_is(self):
        name = f"dir/AboutScreenshot{DAY}"
        before = rows(screen((Box(20, 40, 360, 60), BLUE)), 140, 5)
        after = rows(screen((Box(20, 40, 360, 90), BLUE)), 170, 5)

        shown = self.saved(version(name, name, before, after))

        # Two whole images, 1.785 times as large. The line is 3 wide, 2 away from the rows at 140 before and 170 after.
        self.assertEqual(shown.size, (24 + 714 + 24 + 714 + 24, 24 + 1428 + 24))
        for left, top in ((24, 24 + 249), (762, 24 + 303)):
            with self.subTest(left):
                middle = left + 357
                self.assertEqual([shown.getpixel((middle, top - it)) for it in (5, 4, 3)], [RED_COLOR] * 3)
                self.assertNotIn(RED_COLOR, [shown.getpixel((middle, top - it)) for it in (6, 2)])
                side = left + 35
                self.assertEqual([shown.getpixel((side - it, 700)) for it in (5, 4, 3)], [RED_COLOR] * 3)
                self.assertNotIn(RED_COLOR, [shown.getpixel((side - it, 700)) for it in (6, 2)])


if __name__ == "__main__":
    unittest.main()
