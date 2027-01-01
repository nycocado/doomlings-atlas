import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent))

import covered_cards as cc  # noqa: E402

WIDTH, HEIGHT = 200, 280


def card(y, height_mm, x=300, name="one", owner=0, turned=False, width=WIDTH):
    """An upright card in the photo, or one half a turn around, with its top at the bottom."""
    corners = [[x, y], [x + width, y], [x + width, y + HEIGHT], [x, y + HEIGHT]]
    return {
        "id": f"classic/traits/{name}",
        "corners": corners[2:] + corners[:2] if turned else corners,
        "height_mm": height_mm,
        "owner": owner,
        "face_up": True,
    }


def label(*cards, image="c_1.jpg", shot="close"):
    return {"image": image, "shot": shot, "width": 2000, "height": 1500, "cards": list(cards)}


class InSight(unittest.TestCase):
    def test_a_card_laid_over_the_top_leaves_the_bottom_in_sight(self):
        under, over = card(500, 1), card(500 - 0.3 * HEIGHT, 2)
        end, share = cc.in_sight(under, [under, over])
        self.assertEqual(end, "bottom")
        self.assertAlmostEqual(share, 0.3)
        self.assertIsNone(cc.in_sight(over, [under, over]))

    def test_a_card_laid_over_the_bottom_leaves_the_top_in_sight(self):
        under, over = card(500, 1), card(500 + 0.4 * HEIGHT, 2)
        end, share = cc.in_sight(under, [under, over])
        self.assertEqual(end, "top")
        self.assertAlmostEqual(share, 0.4)

    def test_the_end_is_the_one_of_the_card_not_of_the_photo(self):
        under, over = card(500, 1, turned=True), card(500 - 0.3 * HEIGHT, 2, turned=True)
        self.assertEqual(cc.in_sight(under, [under, over])[0], "top")

    def test_only_the_card_right_above_counts(self):
        pile = [card(500 - 0.3 * HEIGHT * i, i) for i in (0, 2, 1)]
        self.assertAlmostEqual(cc.in_sight(pile[0], pile)[1], 0.3)

    def test_a_card_of_the_next_column_covers_nothing(self):
        under, beside = card(500, 1), card(480, 2, x=300 + WIDTH)
        self.assertIsNone(cc.in_sight(under, [under, beside]))


class Strips(unittest.TestCase):
    def test_the_box_is_at_the_end_in_sight(self):
        self.assertEqual(cc.box("whole"), None)
        self.assertEqual(cc.box(("bottom", 0.25)), (0, 0.75, 1, 1))
        self.assertEqual(cc.box(("top", 0.25)), (0, 0, 1, 0.25))

    def test_no_strip_is_taller_than_what_shows(self):
        self.assertEqual(cc.fitting(0.37), [0.35, 0.28, 0.22, 0.17])
        self.assertEqual(cc.fitting(0.275), [0.28, 0.22, 0.17])
        self.assertEqual(cc.fitting(0.1), [])


class Covered(unittest.TestCase):
    def pile(self, n=3, **more):
        return [card(900 - 90 * i, i, name=str(i), **more) for i in range(n)]

    def test_every_card_of_a_pile_but_the_last_is_covered(self):
        found = cc.covered([label(*self.pile())])
        self.assertEqual([(c["id"][-1], c["end"]) for c in found], [("0", "bottom"), ("1", "bottom")])
        self.assertEqual(found[0]["corners"], card(900, 0)["corners"])

    def test_piles_cut_short_or_narrow_or_of_nobody_do_not_measure(self):
        cut = self.pile(x=1900)
        for name, pile in {
            "outside the photo": cut,
            "two cards": self.pile(2),
            "narrow": self.pile(width=100),
            "no player": self.pile(owner="central"),
        }.items():
            with self.subTest(name):
                self.assertEqual(cc.covered([label(*pile)]), [])

    def test_the_piles_of_two_players_are_apart(self):
        found = cc.covered([label(*self.pile(), *self.pile(x=900, owner=1))])
        self.assertEqual([c["pile"] for c in found], [0, 0, 1, 1])

    def test_each_kind_of_shot_gives_at_most_its_share_and_always_the_same(self):
        labels = [label(*self.pile(), image=f"c_{i}.jpg", shot=("close", "seat")[i < 100]) for i in range(130)]
        photos = {c["image"] for c in cc.covered(labels)}
        self.assertEqual(len(photos), cc.PER_SHOT + 30)
        self.assertEqual(photos, {c["image"] for c in cc.covered(labels)})


if __name__ == "__main__":
    unittest.main()
