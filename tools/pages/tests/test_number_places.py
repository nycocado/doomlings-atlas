import unittest

from pictures import BLUE, RED, fill, picture

from number_places import Mark, number_places
from raster import Box


def striped(raster, box):
    """Draws all over [box], so a number costs the most there."""
    for x in range(box.x, box.right, 2):
        fill(raster, Box(x, box.y, 1, box.height), RED)


class NumberPlaces(unittest.TestCase):
    """On an image 420 wide everything is twice its size on the page: a number is 64x48, and the line of a mark 14 away."""

    def setUp(self):
        self.image = picture(420, 800)

    def place(self, mark):
        return number_places([Mark([(self.image, mark)])])[0]

    def test_a_mark_under_44_on_the_page_has_its_number_beside_it(self):
        self.assertEqual(self.place(Box(100, 300, 200, 87)), "above")
        self.assertEqual(self.place(Box(100, 300, 87, 200)), "above")
        self.assertEqual(self.place(Box(100, 300, 88, 88)), "nw")

    def test_a_wide_image_is_320_wide_on_the_page(self):
        self.image = picture(640, 400)

        self.assertEqual(self.place(Box(200, 150, 200, 87)), "above")
        self.assertEqual(self.place(Box(200, 150, 200, 88)), "nw")

    def test_the_corners_are_tried_in_order(self):
        mark = Box(100, 300, 200, 200)
        corners = {
            "nw": Box(66, 244, 64, 48),
            "ne": Box(270, 244, 64, 48),
            "sw": Box(66, 508, 64, 48),
            "se": Box(270, 508, 64, 48),
        }
        found = []
        for box in corners.values():
            found.append(self.place(mark))
            striped(self.image, box)

        self.assertEqual(found, list(corners))

    def test_the_sides_of_a_small_mark_are_tried_in_order(self):
        mark = Box(200, 400, 40, 40)
        sides = {
            "above": Box(186, 328, 64, 48),
            "right": Box(264, 386, 64, 48),
            "left": Box(112, 386, 64, 48),
            "below": Box(186, 464, 64, 48),
        }
        found = []
        for box in sides.values():
            found.append(self.place(mark))
            striped(self.image, box)

        self.assertEqual(found, list(sides))

    def test_the_number_on_a_corner_starts_10_to_the_left_of_the_line(self):
        mark = Box(100, 300, 200, 200)
        fill(self.image, Box(64, 200, 1, 150), BLUE)
        self.assertEqual(self.place(mark), "nw")

        fill(self.image, Box(66, 200, 1, 150), BLUE)
        self.assertEqual(self.place(mark), "above")

    def test_the_number_on_a_corner_starts_21_above_the_line(self):
        mark = Box(100, 300, 200, 200)
        for y in (242, 293):
            fill(self.image, Box(60, y, 80, 1), BLUE)
        self.assertEqual(self.place(mark), "nw")

        fill(self.image, Box(60, 244, 20, 1), BLUE)
        self.assertNotEqual(self.place(mark), "nw")


if __name__ == "__main__":
    unittest.main()
