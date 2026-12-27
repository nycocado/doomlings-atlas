import os
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from pictures import DAY, without_git

from comparison import Version
from problem import Problem
from repo import REFERENCE, Repo


class SavedImages(unittest.TestCase):
    """The images two commits of a small repository differ in."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        # Without the hooks and the signing of whoever runs the tests, for Repo too.
        own = {"GIT_CONFIG_GLOBAL": os.devnull, "GIT_CONFIG_SYSTEM": os.devnull}
        env = mock.patch.dict(os.environ, {**without_git(os.environ), **own}, clear=True)
        env.start()
        self.addCleanup(env.stop)
        self.git("init", "--quiet")
        # As on a machine where git doesn't look for renames by itself.
        self.git("config", "diff.renames", "false")

    def git(self, *arguments):
        who = ["-c", "user.name=Test", "-c", "user.email=test@example.com"]
        subprocess.run(["git", *who, *arguments], cwd=self.root, check=True, stdout=subprocess.DEVNULL)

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


class Programs(unittest.TestCase):
    def test_a_program_that_isnt_installed_is_named(self):
        with tempfile.TemporaryDirectory() as folder, mock.patch.dict(os.environ, {"PATH": folder}):
            for name, ask in (("git", lambda it: it.commit("HEAD")), ("gh", lambda it: it.commits_of(1))):
                with self.subTest(name), self.assertRaisesRegex(Problem, f"^{name} is not installed"):
                    ask(Repo(Path(folder)))


class OtherRepository(unittest.TestCase):
    def test_the_tests_leave_alone_the_repository_a_hook_runs_in(self):
        with tempfile.TemporaryDirectory() as folder:
            clean = without_git(os.environ)

            def git(*arguments):
                done = subprocess.run(["git", *arguments], cwd=folder, env=clean, check=True, stdout=subprocess.PIPE)
                return done.stdout

            git("init", "--quiet")
            Path(folder, "work.txt").write_text("work", encoding="utf-8")
            git("add", "work.txt")
            before = git("status", "--porcelain"), Path(folder, ".git/config").read_bytes()
            hook = {"GIT_DIR": str(Path(folder, ".git")), "GIT_INDEX_FILE": str(Path(folder, ".git/index"))}

            with mock.patch.dict(os.environ, hook):
                result = unittest.TestResult()
                unittest.defaultTestLoader.loadTestsFromTestCase(SavedImages).run(result)

            self.assertTrue(result.wasSuccessful(), result.errors + result.failures)
            self.assertGreater(result.testsRun, 0)
            self.assertEqual((git("status", "--porcelain"), Path(folder, ".git/config").read_bytes()), before)


if __name__ == "__main__":
    unittest.main()
