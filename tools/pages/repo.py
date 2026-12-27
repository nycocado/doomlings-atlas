"""The git repository, read at any commit without touching the files checked out."""

import json
import subprocess
from dataclasses import dataclass
from pathlib import Path

from comparison import Version, pairs
from problem import Problem

REFERENCE = "app/src/screenshotTestDebug/reference"


@dataclass(frozen=True)
class Repo:
    root: Path

    def url(self):
        remote = self._git("remote", "get-url", "origin").strip()
        return "https://github.com/" + remote.removesuffix(".git").rpartition("github.com")[2].lstrip(":/")

    def commit(self, revision):
        return self._git("rev-parse", "--verify", f"{revision}^{{commit}}").strip()

    def file(self, commit, path):
        return self._run("git", "show", f"{commit}:{path}")

    def text(self, commit, path):
        return self.file(commit, path).decode(errors="replace")

    def commits_of(self, pr):
        """The base and the last commit of a PR, open or merged, fetched if they aren't here."""
        answer = json.loads(self._run("gh", "pr", "view", str(pr), "--json", "baseRefOid,headRefOid"))
        base, head = answer["baseRefOid"], answer["headRefOid"]
        missing = [it for it in (base, head) if not self._has(it)]
        if missing:
            self._git("fetch", "--quiet", "origin", *missing)
        return self._git("merge-base", base, head).strip(), head

    def saved_images(self, base, head):
        """The saved images of the screenshot tests that differ between two commits, and the paths of the others."""
        fields = iter(
            self._paths("-c", "diff.renameLimit=0", "diff", "--name-status", "-M", "-z", base, head, "--", REFERENCE)
        )
        before, after, renames = [], [], {}
        for status in fields:
            path = next(fields)
            if status != "A":
                before.append(path)
            if status.startswith("R"):
                renames[path] = next(fields)
                after.append(renames[path])
            elif status in ("A", "M"):
                after.append(path)
        versions = [
            Version(old, new, old and self.file(base, old), new and self.file(head, new))
            for old, new in pairs(before, after, renames)
        ]
        everything = self._paths("ls-tree", "-r", "-z", "--name-only", head, "--", REFERENCE)
        return versions, [it for it in everything if it not in set(after)]

    def _has(self, commit):
        command = ["git", "rev-parse", "--verify", "--quiet", f"{commit}^{{commit}}"]
        return self._done(command).returncode == 0

    def _git(self, *arguments):
        return self._run("git", *arguments).decode()

    def _paths(self, *arguments):
        return [it for it in self._git(*arguments).split("\0") if it]

    def _run(self, *command):
        done = self._done(command)
        if done.returncode:
            raise Problem(f"failed: {' '.join(command)}")
        return done.stdout

    def _done(self, command):
        try:
            return subprocess.run(command, cwd=self.root, stdout=subprocess.PIPE)
        except FileNotFoundError:
            # Windows doesn't say which.
            raise Problem(f"{command[0]} is not installed, or not in the PATH") from None
