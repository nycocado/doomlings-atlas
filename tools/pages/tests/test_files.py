import os
import stat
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

        self.assertEqual(raised.exception.filename, str(self.file.resolve()))
        self.assertEqual([it.name for it in self.file.parent.iterdir()], ["page.json"])
        self.assertEqual(self.file.read_bytes(), b"old")

    def test_a_link_goes_on_being_one_and_its_target_is_written(self):
        link = self.file.with_name("link.json")
        try:
            link.symlink_to(self.file)
        except OSError:
            self.skipTest("Windows only lets some users make links")

        write_whole(link, b"new")

        self.assertTrue(link.is_symlink())
        self.assertEqual(self.file.read_bytes(), b"new")

    @unittest.skipIf(os.name == "nt", "Windows has no such permissions")
    def test_a_file_keeps_who_may_read_it(self):
        self.file.chmod(0o600)

        write_whole(self.file, b"new")

        self.assertEqual((stat.S_IMODE(self.file.stat().st_mode), self.file.read_bytes()), (0o600, b"new"))

    @unittest.skipIf(os.name != "nt" and os.geteuid() == 0, "root writes any file")
    def test_a_read_only_file_is_refused(self):
        self.file.chmod(0o444)
        self.addCleanup(self.file.chmod, 0o644)

        with self.assertRaises(PermissionError) as raised:
            write_whole(self.file, b"new")

        self.assertEqual(raised.exception.filename, str(self.file.resolve()))
        self.assertEqual([it.name for it in self.file.parent.iterdir()], ["page.json"])
        self.assertEqual(self.file.read_bytes(), b"old")


if __name__ == "__main__":
    unittest.main()
