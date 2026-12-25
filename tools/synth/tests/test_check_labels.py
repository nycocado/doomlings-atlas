import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

CHECK = Path(__file__).parent.parent / "scripts" / "check_labels.py"


def card(x, y, height_mm=2.17, owner=0):
    """A 300 x 420 px card with its top left corner at (x, y)."""
    c = {
        "id": "classic/traits/x",
        "face_up": True,
        "corners": [[x, y], [x + 300, y], [x + 300, y + 420], [x, y + 420]],
        "visible_fraction": 1.0,
        "points_circle": None,
        "occluded_by_hand": False,
        "owner": owner,
    }
    return c if height_mm is None else {**c, "height_mm": height_mm}


class CheckLabels(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        for d in ("labels", "final"):
            (self.root / "out" / d).mkdir(parents=True)

    def photo(self, name, cards=(), **fields):
        label = {
            "image": f"{name}.jpg",
            "scene": name[0].upper(),
            "width": 1500,
            "height": 2000,
            "lighting": "comfy_cafe",
            "playmat": None,
            "shot": "card",
            "cards": list(cards),
            **fields,
        }
        (self.root / "out/labels" / f"{name}.json").write_text(json.dumps(label))
        (self.root / "out/final" / f"{name}.jpg").touch()

    def check(self):
        run = subprocess.run([sys.executable, CHECK, "--root", self.root], capture_output=True, text=True)
        return run.returncode, run.stdout

    def test_scene_b_cards_overlapping_at_the_same_height_fail(self):
        self.photo("b_1000", [card(100, 100), card(300, 100)])
        code, out = self.check()
        self.assertEqual(code, 1)
        self.assertIn("labels/b_1000.json: cards 0 and 1 overlap at the same height", out)

    def test_overlapping_cards_without_a_height_fail(self):
        self.photo("b_1000", [card(100, 100, None, None), card(300, 100, None, None)])
        self.assertIn("overlap at the same height", self.check()[1])

    def test_one_card_on_top_of_the_other_passes(self):
        self.photo("b_1000", [card(100, 100, 2.17), card(300, 100, 2.51)])
        code, out = self.check()
        self.assertEqual(code, 0, out)

    def test_cards_side_by_side_at_the_same_height_pass(self):
        self.photo("b_1000", [card(100, 100), card(400, 100)])
        code, out = self.check()
        self.assertEqual(code, 0, out)

    def test_corners_that_only_touch_pass(self):
        # 8 x 8 px of 300 x 420: the printed cards have rounded corners, so these two don't meet.
        self.photo("b_1000", [card(100, 100), card(392, 512)])
        code, out = self.check()
        self.assertEqual(code, 0, out)

    def test_prints_how_often_each_light_and_playmat_appears_by_kind(self):
        self.photo("b_1000", lighting="comfy_cafe", playmat="player-beach")
        self.photo("b_1001", lighting="aft_lounge", playmat=None)
        self.photo("b_1002", lighting="aft_lounge", playmat=None)
        code, out = self.check()
        self.assertEqual(code, 0, out)
        self.assertIn("B card (3 photos)", out)
        self.assertIn("lighting: aft_lounge 2, comfy_cafe 1", out)
        self.assertIn("playmat: none 2, player-beach 1", out)

    def test_a_kind_with_many_photos_and_a_single_light_fails(self):
        for i in range(30):
            self.photo(f"c_{1000 + i}", shot="close", playmat=f"mat-{i % 2}")
        code, out = self.check()
        self.assertEqual(code, 1)
        self.assertIn("C close: every photo has the lighting comfy_cafe", out)
        self.assertNotIn("every photo has the playmat", out)

    def test_a_table_missing_one_of_its_views_fails(self):
        for k in range(2):
            self.photo(f"c_5000_v{k}", group="c_5000", views=3)
        code, out = self.check()
        self.assertEqual(code, 1)
        self.assertIn("c_5000: 2 of its 3 views", out)

    def test_a_table_without_the_views_field_is_reported_as_uncheckable(self):
        self.photo("c_5000_v0", group="c_5000")
        code, out = self.check()
        self.assertEqual(code, 0, out)
        self.assertIn("can't tell whether every view is there: c_5000", out)

    def test_a_kind_with_many_photos_and_no_playmat_fails(self):
        for i in range(30):
            self.photo(f"b_{1000 + i}", lighting=f"light-{i % 2}")
        code, out = self.check()
        self.assertEqual(code, 1)
        self.assertIn("B card: no photo has a playmat", out)


if __name__ == "__main__":
    unittest.main()
