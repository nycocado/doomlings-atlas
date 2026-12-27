import unittest

import numpy as np
from pictures import BLUE, RED, fill, picture, rows, screen

from difference import Difference, Kind, _common_rows, differences
from raster import Box


def of_kind(found, kind):
    return [it for it in found if it.kind is kind]


class Differences(unittest.TestCase):
    def test_equal_images_have_no_difference(self):
        self.assertEqual(differences(screen(), screen()), [])

    def test_a_recolored_icon_is_one_change_at_its_place(self):
        icon = Box(100, 500, 40, 40)

        self.assertEqual(differences(screen((icon, RED)), screen((icon, BLUE))), [Difference(Kind.CHANGED, icon, icon)])

    def test_changes_far_apart_are_listed_one_by_one(self):
        places = [Box(20, 500, 40, 40), Box(300, 500, 40, 40)]

        found = differences(screen(), screen(*((it, RED) for it in places)))

        self.assertEqual(found, [Difference(Kind.CHANGED, it, it) for it in places])

    def test_a_single_pixel_is_listed(self):
        dot = Box(7, 9, 1, 1)

        self.assertEqual(differences(screen(), screen((dot, RED))), [Difference(Kind.CHANGED, dot, dot)])

    def test_a_block_that_grows_is_one_change_and_all_it_pushes_down_is_one_move(self):
        before = rows(screen((Box(20, 40, 360, 60), BLUE)), 140, 5)
        after = rows(screen((Box(20, 40, 360, 90), BLUE)), 170, 5)

        grown, moved = differences(before, after)

        self.assertIs(grown.kind, Kind.CHANGED)
        # Only the 30 new rows of the block differ.
        self.assertEqual(grown.after, Box(20, 100, 360, 30))
        self.assertEqual(moved, Difference(Kind.MOVED, Box(20, 140, 360, 440), Box(20, 170, 360, 440), (30,)))

    def test_a_change_inside_what_moved_keeps_its_place_in_both_images(self):
        before = rows(screen((Box(20, 40, 360, 60), BLUE)), 140, 5)
        after = fill(rows(screen((Box(20, 40, 360, 90), BLUE)), 170, 5), Box(300, 380, 40, 40), RED)

        inside = of_kind(differences(before, after), Kind.CHANGED)[1]

        self.assertEqual(inside.after, Box(300, 380, 40, 40))
        self.assertEqual(inside.before, Box(300, 350, 40, 40))

    def test_what_stays_over_moved_content_is_no_change(self):
        def scrolled(start, header):
            shown = rows(screen(), start, 8)
            # Round at both ends, as the dock is, so no two of its rows are alike.
            for line in range(60):
                fill(shown, Box(110 - line, 700 + line, 180 + line, 1), BLUE)
            return fill(shown, header, RED)

        found = differences(scrolled(40, Box(20, 4, 60, 10)), scrolled(60, Box(20, 4, 60, 30)))

        self.assertEqual([it.kind for it in found], [Kind.CHANGED, Kind.MOVED], found)
        self.assertEqual(found[1].by, (20,))

    def test_a_pane_that_moves_beside_one_that_stays_is_a_move(self):
        def panes(right, header):
            shown = fill(rows(picture(800, 800), 40, 7), Box(420, right - 20, 360, 10), BLUE)
            for line in range(200):
                fill(shown, Box(420 + line, right + line, 100, 1), RED)
            return fill(shown, header, RED)

        found = differences(panes(60, Box(420, 4, 360, 10)), panes(100, Box(420, 4, 360, 50)))

        (move,) = of_kind(found, Kind.MOVED)
        self.assertEqual(move.by, (40,))
        self.assertEqual(min(it.after.x for it in found), 420)

    def test_a_block_that_comes_in_is_one_change_whatever_is_in_it(self):
        before = rows(screen(), 40, 4)
        after = fill(fill(rows(screen(), 40, 1), Box(20, 140, 60, 40), RED), Box(300, 200, 60, 40), RED)
        after.pixels[290:] = rows(screen(), 40, 4).pixels[130:640]

        found = of_kind(differences(before, after), Kind.CHANGED)

        self.assertEqual([it.after for it in found], [Box(20, 140, 340, 100)])

    def test_a_taller_image_is_compared_too(self):
        block = (Box(20, 20, 360, 60), BLUE)

        (found,) = differences(picture(400, 100, block), picture(400, 200, block, (Box(20, 120, 360, 60), RED)))

        self.assertEqual(found.after, Box(20, 120, 360, 60))

    def test_only_more_empty_space_is_listed(self):
        block = (Box(20, 20, 360, 60), BLUE)

        self.assertEqual(len(differences(picture(400, 100, block), picture(400, 130, block))), 1)

    def test_an_image_of_another_width_is_compared_too(self):
        block = (Box(20, 20, 60, 60), BLUE)

        (found,) = differences(picture(200, 100, block), picture(210, 100, block))

        self.assertEqual(found.place, Box(200, 0, 10, 100))

    def test_space_that_grows_is_the_change_and_what_it_pushes_down_the_move(self):
        block = (Box(20, 40, 360, 60), BLUE)

        space, moved = differences(rows(screen(block), 140, 5), rows(screen(block), 170, 5))

        self.assertIs(space.kind, Kind.CHANGED)
        self.assertIsNone(space.before)
        self.assertEqual(space.after.height, 30)
        self.assertEqual(moved, Difference(Kind.MOVED, Box(20, 140, 360, 440), Box(20, 170, 360, 440), (30,)))

    def test_space_that_makes_up_for_a_move_is_no_change(self):
        end = (Box(20, 700, 360, 60), BLUE)

        found = differences(rows(screen(end), 140, 3), rows(screen(end), 170, 3))

        self.assertEqual([it.kind for it in found], [Kind.CHANGED, Kind.MOVED], found)
        self.assertEqual(found[0].after.height, 30)

    def test_differences_up_to_three_cells_of_8_apart_are_one_change(self):
        for top, count in ((424, 1), (432, 2)):
            with self.subTest(top):
                after = screen((Box(40, 400, 8, 8), RED), (Box(40, top, 8, 8), RED))

                self.assertEqual(len(differences(screen(), after)), count)

    def test_parts_that_moved_by_different_amounts_are_one_move_with_both(self):
        def apart(first, second):
            shown = rows(screen(), first, 2)
            for line in range(60):
                fill(shown, Box(40, second + line, 100 + 3 * line, 1), BLUE)
            return shown

        moved = differences(apart(100, 400), apart(130, 460))[-1]

        self.assertIs(moved.kind, Kind.MOVED)
        self.assertEqual(moved.by, (30, 60))
        self.assertEqual((moved.before.y, moved.after.y), (100, 130))
        self.assertEqual((moved.before.bottom, moved.after.bottom), (460, 520))

    def test_what_moved_has_at_least_12_rows_unlike_each_other(self):
        def stair(top, count):
            return screen(*((Box(40, top + line, 100 + 9 * line, 1), BLUE) for line in range(count)))

        for count, moves in ((12, 1), (11, 0)):
            with self.subTest(count):
                found = differences(stair(100, count), stair(105, count))

                self.assertEqual(len(of_kind(found, Kind.MOVED)), moves, found)

    def test_equal_rows_after_a_break_match_from_9_on(self):
        for count, pairs in ((9, 9), (8, 0)):
            with self.subTest(count):
                same = list(range(10, 10 + count))

                found = _common_rows(np.array([1, *same, 2]), np.array([3, 4, *same, 5]))

                self.assertEqual(found, [(1 + it, 2 + it) for it in range(pairs)])


if __name__ == "__main__":
    unittest.main()
