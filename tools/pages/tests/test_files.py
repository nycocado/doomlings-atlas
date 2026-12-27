import tempfile
import unittest
from pathlib import Path
from unittest import mock

import pictures  # noqa: F401

from files import write_whole


class WriteWhole(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.file = Path(tmp.name, "page.json")
        self.file.write_bytes(b"old")

    def replacing(self, *done):
        """Windows refuses to replace a file while another program, such as an antivirus, has it open."""
        return mock.patch("files.os.replace", side_effect=done), mock.patch("files.time.sleep")

    def test_a_file_open_for_a_moment_is_written_after_it(self):
        replaced, waits = self.replacing(PermissionError, PermissionError, None)
        with replaced as replace, waits:
            write_whole(self.file, b"new")

        self.assertEqual(replace.call_count, 3)

    def test_a_file_that_stays_open_is_left_as_it_was(self):
        replaced, waits = self.replacing(*[PermissionError] * 100)
        with replaced, waits, self.assertRaises(PermissionError) as raised:
            write_whole(self.file, b"new")

        self.assertEqual(raised.exception.filename, str(self.file))
        self.assertEqual([it.name for it in self.file.parent.iterdir()], ["page.json"])
        self.assertEqual(self.file.read_bytes(), b"old")


if __name__ == "__main__":
    unittest.main()
