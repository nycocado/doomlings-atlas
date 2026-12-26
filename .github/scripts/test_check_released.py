# Runs check-released.sh on made-up repositories with a fake gh: python3 -m unittest discover -s .github/scripts
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("check-released.sh").resolve()


class CheckReleasedTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.repo = Path(folder.name, "repo")
        self.bin = Path(folder.name, "bin")
        self.repo.mkdir()
        self.bin.mkdir()
        self.git("init", "-q", "-b", "main")
        self.commit("docs: release v0.4.1 (#1)", "0.4.1")
        self.git("tag", "v0.4.1")

    def git(self, *args):
        config = ["-c", "user.name=t", "-c", "user.email=t@example.com", "-c", "commit.gpgsign=false"]
        config += ["-c", "tag.gpgsign=false", "-c", "core.hooksPath=/dev/null"]
        done = subprocess.run(["git", *config, *args], cwd=self.repo, check=True, capture_output=True, text=True)
        return done.stdout.strip()

    def commit(self, subject, *versions):
        """Commits a CHANGELOG.md with these versions, newest first; without any, a change to another file."""
        if versions:
            sections = "".join(f"## {version} (2026-12-26)\n\n### Fixes\n\n- One\n\n" for version in versions)
            (self.repo / "CHANGELOG.md").write_text(f"# Changelog\n\n{sections}")
        else:
            (self.repo / "code").write_text(subject)
        self.git("add", ".")
        self.git("commit", "-qm", subject)
        return self.git("rev-parse", "HEAD")

    def check(self, runs=None):
        """Runs the script; runs maps a commit to the id of its release-pr.yml run."""
        cases = "".join(f"*head_sha={sha}*) echo {run} ;;\n" for sha, run in (runs or {}).items())
        gh = self.bin / "gh"
        gh.write_text(f'#!/bin/sh\ncase "$*" in\n{cases}*) exit 1 ;;\nesac\n')
        gh.chmod(0o755)
        env = os.environ | {"PATH": f"{self.bin}:{os.environ['PATH']}", "GITHUB_REPOSITORY": "o/r"}
        env["GITHUB_RUN_ID"] = "999"
        return subprocess.run(["bash", SCRIPT], cwd=self.repo, env=env, capture_output=True, text=True)

    def test_newest_version_with_its_tag_passes(self):
        self.commit("fix: something (#2)")
        self.assertEqual(self.check().returncode, 0)

    def test_release_merged_with_an_edited_title_names_its_own_run(self):
        merge = self.commit("docs: everything new for the holidays (#3)", "0.5.0", "0.4.1")
        result = self.check({merge: 111})
        self.assertEqual(result.returncode, 1)
        self.assertIn("v0.5.0 has no tag", result.stdout)
        self.assertIn("gh run rerun 111", result.stdout)

    def test_run_that_starts_before_the_tag_names_the_run_of_the_merge(self):
        merge = self.commit("docs: release v0.5.0 (#3)", "0.5.0", "0.4.1")
        later = self.commit("fix: something (#4)")
        result = self.check({merge: 111, later: 222})
        self.assertEqual(result.returncode, 1)
        self.assertIn("gh run rerun 111", result.stdout)
        self.assertNotIn("222", result.stdout)
        # The merge's run may have made the tag and then failed to start release.yml.
        self.assertLess(result.stdout.index("rerun 111 --failed"), result.stdout.index("rerun 999 --failed"))
        # All of this run's jobs, once the tag exists, could start release.yml a second time.
        self.assertIn("gh run rerun 999 --failed", result.stdout)

        self.git("tag", "v0.5.0", merge)
        self.assertEqual(self.check().returncode, 0)

    def test_later_edit_of_the_changelog_is_not_taken_for_the_merge(self):
        merge = self.commit("docs: release v0.5.0 (#3)", "0.5.0", "0.4.1")
        later = self.commit("docs: old version out of the changelog (#4)", "0.5.0")
        self.assertIn("gh run rerun 111", self.check({merge: 111, later: 222}).stdout)

    def test_run_that_cannot_be_found_still_names_the_commit(self):
        merge = self.commit("docs: release v0.5.0 (#3)", "0.5.0", "0.4.1")
        result = self.check()
        self.assertEqual(result.returncode, 1)
        self.assertIn(f"git fetch origin && git push origin {merge}:refs/tags/v0.5.0", result.stdout)

    def test_changelog_without_a_version_fails(self):
        (self.repo / "CHANGELOG.md").write_text("# Changelog\n")
        result = self.check()
        self.assertEqual(result.returncode, 1)
        self.assertIn("no version", result.stdout)


if __name__ == "__main__":
    unittest.main()
