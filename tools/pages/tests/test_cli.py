import json
import os
import shlex
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from pictures import RED, png, screen
from PIL import Image

from raster import Box

COMMAND = Path(__file__).resolve().parent.parent / "pages"


class CommandLine(unittest.TestCase):
    """The command itself, run from a folder that isn't the repo's."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        # The Python that runs the tests, wherever its packages are.
        (self.folder / "bin").mkdir()
        self.python(f'exec "{sys.executable}" "$@"')

    def python(self, script):
        python = self.folder / "bin/python3"
        python.write_text(f"#!/bin/sh\n{script}\n")
        python.chmod(0o755)

    def run_it(self, *arguments):
        path = f"{self.folder / 'bin'}{os.pathsep}{os.environ['PATH']}"
        own = {"PATH": path, "XDG_CACHE_HOME": str(self.folder / "my cache"), "ATLAS_PAGES": str(self.folder / "pages")}
        return subprocess.run(
            [COMMAND, *arguments],
            cwd=self.folder,
            env={**os.environ, **own},
            capture_output=True,
            text=True,
        )

    def test_without_arguments_it_lists_the_commands(self):
        done = self.run_it()

        self.assertEqual(done.returncode, 1)
        self.assertTrue(done.stderr.startswith("tools/pages/pages <command>\n"), done.stderr)

    def test_a_mistake_in_the_arguments_is_said_with_the_commands(self):
        for arguments in (["paint", "1"], ["build"], ["build", "a", "b"], ["new", "report", "1", "--color", "red"]):
            with self.subTest(arguments):
                done = self.run_it(*arguments)

                self.assertEqual(done.returncode, 1)
                self.assertIn("tools/pages/pages <command>", done.stderr)

    def test_an_option_goes_before_or_after_the_rest(self):
        for page, arguments in (
            ("7", ["new", "report", "7", "--lang", "en"]),
            ("8", ["--lang", "en", "new", "report", "8"]),
        ):
            with self.subTest(arguments):
                done = self.run_it(*arguments)

                self.assertEqual((done.returncode, done.stderr), (0, ""))
                data = json.loads((self.folder / f"pages/{page}-report/page.json").read_text())
                self.assertEqual(data["lang"], "en")

    def test_look_enlarges_part_of_an_image(self):
        page = self.folder / "pages/7-report"
        page.mkdir(parents=True)
        (page / "a.png").write_bytes(png(screen((Box(10, 20, 30, 40), RED))))

        done = self.run_it("look", "7-report", "a.png", "10,20,30,40")

        shown = page / "look/a-10-20-30-40.png"
        self.assertEqual((done.returncode, done.stdout), (0, f"{shown}\n"))
        with Image.open(shown) as image:
            # Four times as large, with a border of 24 around it.
            self.assertEqual(image.size, (30 * 4 + 48, 40 * 4 + 48))
            self.assertEqual(image.convert("RGB").getpixel((84, 104)), (0xEB, 0x42, 0x44))

    def test_without_its_packages_it_says_in_one_line_how_to_install_them(self):
        # Without the packages of any folder, as a Python nobody installed anything in.
        self.python(f'exec "{sys.executable}" -S "$@"')

        done = self.run_it("build", "7-report")

        self.assertEqual(done.returncode, 1)
        self.assertEqual(done.stderr.count("\n"), 1, done.stderr)
        make, install = done.stderr.partition(": ")[2].split(" && ")
        venv = self.folder / "my cache/atlas-pages-tool/venv"
        # Over what an install that failed halfway left there, too.
        self.assertEqual(shlex.split(make), ["python3", "-m", "venv", "--clear", str(venv)])
        requirements = str(COMMAND.parent / "requirements.txt")
        self.assertEqual(shlex.split(install), [str(venv / "bin/pip"), "install", "-r", requirements])

    def test_an_older_python_is_said_to_be_too_old(self):
        run = "import runpy, sys; sys.version_info = (3, 11, 9); del sys.argv[0]; sys.path[0] = sys.argv[0][:-7]"
        self.python(f"""exec "{sys.executable}" -c '{run}; runpy.run_path(sys.argv[0], run_name="__main__")' "$@" """)

        done = self.run_it("build", "7-report")

        self.assertEqual(done.returncode, 1)
        self.assertEqual(done.stderr.count("\n"), 1, done.stderr)
        self.assertIn("needs Python 3.12 or newer, and this one is 3.11", done.stderr)
        self.assertNotIn("python3 -m venv", done.stderr)


if __name__ == "__main__":
    unittest.main()
