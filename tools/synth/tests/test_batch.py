import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent / "scripts"))

import batch  # noqa: E402


class Folders(unittest.TestCase):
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

    def names(self, folder):
        return sorted(p.stem for p in (self.out / folder).iterdir())


class Resume(Folders):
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

    def test_finished_photos_missing_a_file_are_kept(self):
        self.add("b_1000", "labels")
        self.add("b_1001", "final")
        self.assertEqual(self.resume("B", 6), (1002, 6))
        self.assertEqual((self.names("labels"), self.names("final")), (["b_1000"], ["b_1001"]))

    def test_a_finished_table_missing_a_file_is_kept(self):
        for k in range(3):
            self.add(f"c_5000_v{k}", "final", "labels", views=3)
        (self.out / "labels/c_5000_v1.json").unlink()
        self.assertEqual(self.resume("C", 1, views=True), (5001, 1))
        self.assertEqual(len(self.names("final")), 3)

    def test_refuses_to_start_when_every_label_is_gone(self):
        self.add("a_1000", "final")
        for _ in range(2):  # with an empty labels folder, then without one
            with self.assertRaisesRegex(SystemExit, "no labels"):
                self.resume("A", 8)
            if (self.out / "labels").exists():
                (self.out / "labels").rmdir()
        self.assertEqual(self.names("final"), ["a_1000"])

    def test_refuses_to_start_when_a_label_cannot_be_read(self):
        self.add("a_1000", "final", "labels")
        self.add("a_1001", "final")
        (self.out / "labels/a_1001.json").mkdir()  # reading it is an OSError on every OS, and for root too
        with self.assertRaisesRegex(SystemExit, "a_1001"):
            self.resume("A", 8)
        self.assertEqual(self.names("final"), ["a_1000", "a_1001"])

    def test_a_table_cut_off_between_two_views_is_rendered_again_whole(self):
        for k in range(2):
            self.add(f"c_5000_v{k}", "raw", "labels", views=3)
        self.assertEqual(self.resume("C", 1, views=True), (5000, 1))
        self.assertEqual(self.names("raw") + self.names("labels"), [])

    def test_an_old_table_without_the_views_field_is_kept_and_reported(self):
        self.add("c_5000_v0", "final", "labels")
        text = io.StringIO()
        with contextlib.redirect_stdout(text):
            self.assertEqual(self.resume("C", 1, views=True), (5001, 1))
        self.assertIn("can't tell whether every view is there: c_5000", text.getvalue())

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


class Chunk(Folders):
    """run_chunk with a stand-in for Blender that finishes some photos and then exits its own way."""

    def run_chunk(self, finished, end):
        code = f"""
import os, pathlib, sys
for i in range({finished}):
    for f in ("raw/a_%d.png", "labels/a_%d.json"):
        pathlib.Path({str(self.out)!r}, f % (1000 + i)).write_text("{{}}")
pathlib.Path({str(self.out)!r}, "raw/a_%d.png" % (1000 + {finished})).touch()
{end}
"""
        return batch.run_chunk([sys.executable, "-c", code], self.out, "A", 1000, 8)[0]

    def test_a_python_error_stops_the_batch_with_its_traceback(self):
        with self.assertRaisesRegex(SystemExit, "(?s)Traceback.*forced"):
            self.run_chunk(2, "raise RuntimeError('forced')")

    def test_a_crash_after_some_photos_goes_on(self):
        self.assertEqual(self.run_chunk(2, "os._exit(139)"), 2)
        self.assertEqual(self.resume("A", 8), (1002, 8))

    def test_the_uncheckable_tables_are_not_listed_again_after_a_chunk(self):
        self.add("c_5000_v0", "final", "labels")
        text = io.StringIO()
        with contextlib.redirect_stdout(text):
            self.run_chunk(2, "")
        self.assertNotIn("c_5000", text.getvalue())

    def test_a_crash_on_paired_views_says_so(self):
        with self.assertRaisesRegex(SystemExit, "C views 5000"):
            batch.run_chunk([sys.executable, "-c", "import os; os._exit(139)"], self.out, "C", 5000, 1, True)

    def test_a_crash_before_any_photo_stops_the_batch(self):
        with self.assertRaisesRegex(SystemExit, "139"):
            self.run_chunk(0, "os._exit(139)")


if __name__ == "__main__":
    unittest.main()
