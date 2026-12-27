import os
import subprocess
import tempfile
import unittest
from pathlib import Path

from pictures import DAY

from comparison import Version
from repo import REFERENCE, Repo


class SavedImages(unittest.TestCase):
    """The images two commits of a small repository differ in."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.git("init", "--quiet")
        # As on a machine where git doesn't look for renames by itself.
        self.git("config", "diff.renames", "false")

    def git(self, *arguments):
        # Without the hooks and the signing of whoever runs the tests.
        env = {**os.environ, "GIT_CONFIG_GLOBAL": os.devnull, "GIT_CONFIG_SYSTEM": os.devnull}
        who = ["-c", "user.name=Test", "-c", "user.email=test@example.com"]
        subprocess.run(["git", *who, *arguments], cwd=self.root, env=env, check=True, stdout=subprocess.DEVNULL)

    def commit(self, **images):
        """Commits these images, by the name of their screen, and no others."""
        self.git("rm", "-r", "--quiet", "--ignore-unmatch", ".")
        for screen, content in images.items():
            file = self.root / self.path(screen)
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(content)
        (self.root / "code.kt").write_bytes(b"".join(images.values()))
        self.git("add", "--all")
        self.git("commit", "--quiet", "--message", "images")
        return Repo(self.root).commit("HEAD")

    def path(self, screen):
        return f"{REFERENCE}/dir/{screen}Screenshot{DAY}"

    def test_each_image_that_differs_has_what_it_was_and_what_it_is(self):
        renamed = b"the same picture, under another name\n" * 9
        base = self.commit(Changed=b"old", Gone=b"gone", OldName=renamed, Same=b"same")
        head = self.commit(Changed=b"changed", Added=b"added", NewName=renamed, Same=b"same")

        versions, others = Repo(self.root).saved_images(base, head)

        changed, gone, added = map(self.path, ("Changed", "Gone", "Added"))
        self.assertCountEqual(
            versions,
            [
                Version(changed, changed, b"old", b"changed"),
                Version(gone, None, b"gone", None),
                Version(self.path("OldName"), self.path("NewName"), renamed, renamed),
                Version(None, added, None, b"added"),
            ],
        )
        self.assertEqual(others, [self.path("Same")])

    def test_a_name_with_accents_and_spaces_is_read_as_it_is(self):
        base = self.commit(Same=b"same")
        head = self.commit(Same=b"same", **{"Coração novo": b"new"})

        ((version,), _) = Repo(self.root).saved_images(base, head)

        self.assertEqual(version.after_path, self.path("Coração novo"))


if __name__ == "__main__":
    unittest.main()
