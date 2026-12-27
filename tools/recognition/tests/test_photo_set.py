import contextlib
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))

import photo_set as ps  # noqa: E402


class PhotoSet(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.data = Path(tmp.name)
        for d in ("final", "labels"):
            (self.data / d).mkdir()

    def photo(self, name, shade=100, visible=1.0):
        card = {"id": "classic/traits/x", "face_up": True, "visible_fraction": visible}
        label = {"image": f"{name}.jpg", "scene": name[0].upper(), "flash": False, "cards": [card]}
        (self.data / "labels" / f"{name}.json").write_text(json.dumps(label), encoding="utf-8")
        cv2.imwrite(str(self.path(name)), np.full((40, 30, 3), shade, np.uint8))

    def path(self, name):
        return self.data / "final" / f"{name}.jpg"

    def queries(self):
        return ps.load_queries(self.data, 0.5)[0]

    @contextlib.contextmanager
    def refused(self, *words):
        """The scripts stop with a message that has all the words."""
        with self.assertRaises(SystemExit) as stopped:
            yield
        for word in words:
            self.assertIn(word, str(stopped.exception))


class LoadQueries(PhotoSet):
    def test_takes_the_main_card_of_scenes_a_and_b(self):
        for name in ("a_1000", "b_1000", "c_1000"):
            self.photo(name)
        self.assertEqual([q["image"] for q in self.queries()], ["a_1000.jpg", "b_1000.jpg"])

    def test_a_folder_without_photos_says_so(self):
        with self.refused("no scene A or B photos", str(self.data)):
            self.queries()

    def test_photos_without_labels_say_so(self):
        self.photo("a_1000")
        (self.data / "labels" / "a_1000.json").unlink()
        with self.refused("no labels", str(self.data)):
            self.queries()

    def test_a_damaged_label_is_named(self):
        self.photo("a_1000")
        (self.data / "labels" / "a_1000.json").write_text('{"image": "a_10', encoding="utf-8")
        with self.refused("a_1000.json", "damaged"):
            self.queries()

    def test_photos_that_are_all_skipped_say_why(self):
        self.photo("a_1000", visible=0.2)
        with self.refused("visible_fraction < 0.5"):
            self.queries()


class LoadPhoto(PhotoSet):
    def setUp(self):
        super().setUp()
        self.photo("a_1000")

    def load(self):
        return ps.load_photo(self.data, self.queries()[0])

    def test_a_good_photo_is_rgb(self):
        cv2.imwrite(str(self.path("a_1000")), np.full((40, 30, 3), (0, 0, 250), np.uint8))
        r, g, b = self.load()[20, 15]
        self.assertGreater(r, 200)
        self.assertLess(max(g, b), 50)

    def test_a_missing_photo_is_named(self):
        self.photo("a_1001")
        self.path("a_1000").unlink()
        with self.refused("a_1000.jpg", "missing"):
            self.load()

    def test_a_photo_cut_short_is_named(self):
        # OpenCV doesn't open it, and says nothing, so the second look of Windows never gets it.
        whole = self.path("a_1000").read_bytes()
        self.path("a_1000").write_bytes(whole[:-20])
        with self.refused("a_1000.jpg", "damaged", "it is no photo"):
            self.load()

    def test_a_photo_damaged_in_the_middle_is_named(self):
        # OpenCV opens it at full size, with wrong rows, and only prints a warning without the path.
        noise = np.random.default_rng(0).integers(0, 255, (400, 300, 3), np.uint8)
        cv2.imwrite(str(self.path("a_1000")), noise)
        whole = self.path("a_1000").read_bytes()
        third = len(whole) // 3
        for middle in (b"", bytes(third)):
            with self.subTest(zeroed=bool(middle)):
                self.path("a_1000").write_bytes(whole[:third] + middle + whole[2 * third :])
                with self.refused("a_1000.jpg", "damaged"):
                    self.load()

    def test_the_second_look_of_windows_says_the_same(self):
        read = cv2.imdecode

        def in_silence(*given):
            """As on Windows, where OpenCV says nothing of a damaged photo."""
            stderr, nowhere = os.dup(2), os.open(os.devnull, os.O_WRONLY)
            os.dup2(nowhere, 2)
            try:
                return read(*given)
            finally:
                os.dup2(stderr, 2)
                os.close(stderr)
                os.close(nowhere)

        with mock.patch.object(ps, "WINDOWS", True), mock.patch.object(cv2, "imdecode", in_silence):
            self.test_a_good_photo_is_rgb()
            self.test_a_photo_damaged_in_the_middle_is_named()

    def test_a_file_that_is_no_photo_is_named(self):
        self.path("a_1000").write_bytes(b"not a photo\xff\xd9")
        with self.refused("a_1000.jpg", "damaged"):
            self.load()

    def test_an_empty_file_is_named(self):
        self.path("a_1000").write_bytes(b"")
        with self.refused("a_1000.jpg", "damaged"):
            self.load()


class SavedResults(PhotoSet):
    def setUp(self):
        super().setUp()
        self.photo("a_1000", shade=50)
        self.photo("a_1001", shade=100)
        self.saved = self.data / "readings.json"
        queries = self.queries()
        ps.save_results(self.saved, ps.photo_hashes(self.data, queries), [["Kidney"], None], seconds=1.5)

    def load(self):
        return ps.load_results(self.saved, self.data, self.queries())

    def test_come_back_for_the_same_photos(self):
        results, extra = self.load()
        self.assertEqual(results, [["Kidney"], None])
        self.assertEqual(extra, {"seconds": 1.5})

    def test_come_back_for_some_of_the_photos(self):
        results, _ = ps.load_results(self.saved, self.data, self.queries()[1:])
        self.assertEqual(results, [None])

    def test_are_refused_for_another_photo_under_the_same_name(self):
        self.photo("a_1001", shade=200)
        with self.refused(str(self.saved), "other photos", "1 of 2", "a_1001.jpg"):
            self.load()

    def test_are_refused_for_a_photo_they_do_not_have(self):
        self.photo("a_1002")
        with self.refused(str(self.saved), "no result for 1 of 3", "a_1002.jpg"):
            self.load()

    def test_a_missing_file_is_named(self):
        self.saved.unlink()
        with self.refused(str(self.saved), "missing"):
            self.load()

    def test_a_half_written_file_is_named(self):
        self.saved.write_text(self.saved.read_text(encoding="utf-8")[:50], encoding="utf-8")
        with self.refused(str(self.saved), "damaged"):
            self.load()

    def test_survive_a_save_that_fails_halfway(self):
        hashes = ps.photo_hashes(self.data, self.queries())
        with self.assertRaises(TypeError):
            ps.save_results(self.saved, hashes, [["Swarm"], object()])
        self.assertEqual(self.load()[0], [["Kidney"], None])

    def test_are_refused_without_a_record_of_their_photos(self):
        self.saved.write_text(json.dumps({"a_1000.jpg": ["Kidney"], "a_1001.jpg": None}), encoding="utf-8")
        with self.refused(str(self.saved), "doesn't say which photos"):
            self.load()


if __name__ == "__main__":
    unittest.main()
