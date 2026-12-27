import json
import multiprocessing
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import cv2
import numpy as np
from torch.utils.data import DataLoader, Dataset

TOOL = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(TOOL))

import system  # noqa: E402


class Threads(Dataset):
    """How many threads OpenCV may use in the process that loads it."""

    def __len__(self):
        return 2

    def __getitem__(self, i):
        return cv2.getNumThreads()


class Loading(unittest.TestCase):
    def test_a_worker_uses_one_thread_however_it_is_started(self):
        self.addCleanup(cv2.setNumThreads, cv2.getNumThreads())
        self.addCleanup(multiprocessing.set_start_method, multiprocessing.get_start_method(), force=True)
        for how in multiprocessing.get_all_start_methods():
            with self.subTest(how):
                multiprocessing.set_start_method(how, force=True)
                cv2.setNumThreads(4)
                options = system.loading(2)
                self.assertEqual(list(DataLoader(Threads(), batch_size=None, **options)), [1, 1])


class Written(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)

    def test_text_is_the_same_on_every_system(self):
        system.write_text(self.folder / "a.md", "Å ☃\n2\n")
        self.assertEqual((self.folder / "a.md").read_bytes(), b"\xc3\x85 \xe2\x98\x83\n2\n")

    def test_an_image_goes_to_a_folder_with_any_name(self):
        path = self.folder / "Å ☃.jpg"
        system.write_jpeg(path, np.full((40, 30, 3), (0, 0, 250), np.uint8), 90)
        image = cv2.imdecode(np.frombuffer(path.read_bytes(), np.uint8), cv2.IMREAD_COLOR)
        self.assertEqual(image.shape, (40, 30, 3))
        self.assertGreater(image[20, 15, 2], 200)

    def test_the_paths_a_report_keeps_have_the_same_slashes(self):
        given = {"out": str(Path("a", "b")), "extra": [str(Path("c", "d"))], "seed": 1, "photos": None}
        kept = json.loads(json.dumps(system.as_saved(given)))
        self.assertEqual(kept, {"out": "a/b", "extra": ["c/d"], "seed": 1, "photos": None})

    def test_what_a_script_says_is_utf_8(self):
        said = subprocess.run(
            [sys.executable, "-c", "import system; system.say_in_utf8(); print('☃')"],
            cwd=TOOL,
            env={**os.environ, "PYTHONIOENCODING": "cp1252"},
            capture_output=True,
        )
        self.assertEqual(said.stdout.strip(), "☃".encode())

    def test_a_path_that_is_not_utf_8_does_not_silence_a_script(self):
        code = "import sys, system; system.say_in_utf8(); sys.exit('no photos in caf\\udce9')"
        said = subprocess.run([sys.executable, "-c", code], cwd=TOOL, capture_output=True)
        self.assertIn(b"no photos in caf\\udce9", said.stderr)

    def test_a_path_that_is_not_utf_8_does_not_stop_a_script(self):
        code = "import system; system.say_in_utf8(); print('weights in caf\\udce9'); print('done')"
        # The handler of a normal locale, and the one of the C locale, which gives back the byte of the path.
        for handler, path in (("strict", b"caf\\udce9"), ("surrogateescape", b"caf\xe9")):
            with self.subTest(handler):
                said = subprocess.run(
                    [sys.executable, "-c", code],
                    cwd=TOOL,
                    env={**os.environ, "PYTHONIOENCODING": f"utf-8:{handler}"},
                    capture_output=True,
                )
                self.assertEqual(said.stdout.splitlines(), [b"weights in " + path, b"done"], said.stderr)


if __name__ == "__main__":
    unittest.main()
