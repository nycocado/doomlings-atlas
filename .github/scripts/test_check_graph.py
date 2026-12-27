# Runs check-graph.sh on made-up graphs with a fake gh: python3 -m unittest discover -s .github/scripts
import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("check-graph.sh").resolve()
HEAD = "a" * 40
OTHER = "b" * 40


class CheckGraphTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        # PR 7 is the one the run is of; PR 8 is another one.
        gh = self.folder / "gh"
        gh.write_text(
            f'#!/bin/sh\ncase "$2" in\nrepos/o/r/pulls/7) echo {HEAD} ;;\nrepos/o/r/pulls/8) echo {OTHER} ;;\n'
            "*) exit 1 ;;\nesac\n"
        )
        gh.chmod(0o755)

    def graph(self, **changes):
        job = {"id": "111", "correlator": "dependency_graph-graph"}
        graph = {"version": 0, "job": job, "sha": HEAD, "ref": "refs/pull/7/merge", "manifests": {"m": {"name": "m"}}}
        return graph | changes

    def check(self, graph):
        """Runs the script on a graph, or on a text as it is."""
        file = self.folder / "graph.json"
        file.write_text(graph if isinstance(graph, str) else json.dumps(graph))
        env = os.environ | {"PATH": f"{self.folder}:{os.environ['PATH']}", "GITHUB_REPOSITORY": "o/r"}
        env |= {"HEAD_SHA": HEAD, "RUN_ID": "111", "CORRELATOR": "dependency_graph-graph"}
        return subprocess.run(["bash", SCRIPT, file], env=env, capture_output=True, text=True)

    def assertRefused(self, graph, reason):
        result = self.check(graph)
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(result.stdout, "")
        self.assertIn("::error::", result.stderr)
        self.assertIn(reason, result.stderr)

    def test_graph_of_the_pr_is_printed_whole(self):
        result = self.check(self.graph())
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(json.loads(result.stdout), self.graph())

    def test_only_the_fields_of_a_snapshot_are_printed(self):
        self.assertEqual(json.loads(self.check(self.graph(url="x")).stdout), self.graph())

    def test_another_commit_is_refused(self):
        self.assertRefused(self.graph(sha=OTHER), "not of commit")

    def test_a_branch_is_refused(self):
        for ref in ["refs/heads/main", "main", "refs/pull/7/head", "refs/pull/7/merge/x", None]:
            with self.subTest(ref=ref):
                self.assertRefused(self.graph(ref=ref), "not a PR's")

    def test_ref_with_a_line_after_it_is_refused(self):
        self.assertRefused(self.graph(ref="refs/pull/7/merge\n"), "not of commit")

    def test_another_pr_is_refused(self):
        self.assertRefused(self.graph(ref="refs/pull/8/merge"), "PR #8, whose head is")

    def test_pr_that_does_not_exist_is_refused(self):
        self.assertRefused(self.graph(ref="refs/pull/9/merge"), "PR #9 could not be read")

    def test_another_job_or_run_is_refused(self):
        for job in [
            {"id": "111", "correlator": "dependency_submission-submit"},
            {"id": "222", "correlator": "dependency_graph-graph"},
            "dependency_graph-graph",
        ]:
            with self.subTest(job=job):
                self.assertRefused(self.graph(job=job), "not of commit")

    def test_repeated_key_is_printed_as_it_was_checked(self):
        text = json.dumps(self.graph())
        result = self.check('{"ref": "refs/heads/main", ' + text[1:])
        self.assertEqual(result.stdout.count('"ref"'), 1)
        self.assertEqual(json.loads(result.stdout)["ref"], "refs/pull/7/merge")

    def test_anything_but_one_object_is_refused(self):
        text = json.dumps(self.graph())
        for content in ["", "not json", "[]", '"text"', text + text]:
            with self.subTest(content=content[:10]):
                self.assertRefused(content, "not a JSON object")


if __name__ == "__main__":
    unittest.main()
