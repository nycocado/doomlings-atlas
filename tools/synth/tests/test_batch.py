import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent / "scripts"))

import batch  # noqa: E402


class Resume(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.out = Path(tmp.name)
        for d in ("raw", "final", "labels"):
            (self.out / d).mkdir()

    def add(self, name, *folders, **fields):
        for d in folders:
            text = json.dumps({"cards": [], **fields}) if d == "labels" else ""
            (self.out / d / f"{name}{batch.EXT[d]}").write_text(text)

    def resume(self, scene, count, views=False):
        batch.drop_unfinished(self.out)
        return batch.next_chunk(self.out, scene, count, views)

    def test_a_new_batch_starts_past_the_samples(self):
        self.add("a_003", "final", "labels")
        self.assertEqual(self.resume("A", 8), (1000, 8))
        self.assertEqual(self.resume("C", 1, views=True), (5000, 1))

    def test_continues_after_finished_photos_and_leftover_raws(self):
        self.add("a_1000", "final", "labels")
        self.add("a_1001", "raw", "labels")
        self.assertEqual(self.resume("A", 8), (1002, 8))
        self.assertTrue((self.out / "raw/a_1001.png").exists())

    def test_a_raw_without_a_label_is_rendered_again(self):
        self.add("b_1000", "final", "labels")
        self.add("b_1001", "raw")
        self.assertEqual(self.resume("B", 6), (1001, 6))
        self.assertFalse((self.out / "raw/b_1001.png").exists())

    def test_a_label_cut_off_halfway_is_rendered_again(self):
        self.add("b_1000", "final", "labels")
        (self.out / "labels/b_1000.json").write_text('{"cards": [')
        self.assertEqual(self.resume("B", 6), (1000, 6))
        self.assertFalse((self.out / "final/b_1000.jpg").exists())

    def test_a_label_without_its_photo_is_rendered_again(self):
        self.add("b_1000", "labels")
        self.assertEqual(self.resume("B", 6), (1000, 6))

    def test_a_table_with_a_view_missing_is_rendered_again_whole(self):
        for k in range(3):
            self.add(f"c_5000_v{k}", "final", "labels", views=3)
        self.add("c_5001_v0", "raw", "labels", views=3)
        self.add("c_5001_v1", "raw")
        self.assertEqual(self.resume("C", 1, views=True), (5001, 1))
        self.assertEqual(list((self.out / "raw").iterdir()), [])
        self.assertEqual(len(list((self.out / "labels").iterdir())), 3)

    def test_a_photo_redone_in_the_middle_never_repeats_the_finished_ones(self):
        for i in (1000, 1003):
            self.add(f"a_{i}", "final", "labels")
        self.assertEqual(self.resume("A", 8), (1001, 2))

    def test_samples_are_left_alone(self):
        self.add("a_003", "raw")
        self.resume("A", 8)
        self.assertTrue((self.out / "raw/a_003.png").exists())


if __name__ == "__main__":
    unittest.main()
