import json
import os
import signal
import subprocess
import sys
import tempfile
import unittest
import venv
from pathlib import Path
from unittest import mock

import PIL
from pictures import RED, png, screen, without_git
from PIL import Image
from write_page import write_page

import pages
from raster import Box

COMMAND = Path(__file__).resolve().parent.parent / "pages.py"


class CommandLine(unittest.TestCase):
    """The command itself, run from a folder that isn't the repo's."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        self.home = self.folder / "my home"
        self.venv = self.home / ".cache/atlas-pages-tool/venv"
        # Path.home() reads one on Windows and the other elsewhere.
        homes = {"HOME": str(self.home), "USERPROFILE": str(self.home)}
        self.env = {**without_git(os.environ), **homes, "ATLAS_PAGES": str(self.folder / "pages")}

    def run_it(self, *arguments, python=(sys.executable,)):
        return subprocess.run(
            [*python, COMMAND, *arguments],
            cwd=self.folder,
            env=self.env,
            capture_output=True,
            encoding="utf-8",
        )

    def make_venv(self, name=None, content=""):
        """The tool's own venv, with one file among its packages and nothing else."""
        venv.create(self.venv)
        # Two where lib64 is a link to lib.
        packages = min(self.venv.glob("**/site-packages"))
        if name:
            (packages / name).parent.mkdir(exist_ok=True)
            (packages / name).write_text(content, encoding="utf-8")
        return self.venv / ("Scripts/python.exe" if os.name == "nt" else "bin/python")

    def assert_one_line(self, done, *said):
        self.assertEqual((done.returncode, done.stdout), (1, ""))
        self.assertEqual(done.stderr.count("\n"), 1, done.stderr)
        for it in said:
            self.assertIn(it, done.stderr)

    def test_without_arguments_it_lists_the_commands(self):
        done = self.run_it()

        self.assertEqual(done.returncode, 1)
        self.assertTrue(done.stderr.startswith("python tools/pages/pages.py <command>"), done.stderr)

    def test_a_mistake_in_the_arguments_is_said_with_the_commands(self):
        for arguments in (["paint", "1"], ["build"], ["build", "a", "b"], ["new", "report", "1", "--color", "red"]):
            with self.subTest(arguments):
                done = self.run_it(*arguments)

                self.assertEqual(done.returncode, 1)
                self.assertIn("python tools/pages/pages.py <command>", done.stderr)

    def test_an_option_goes_before_or_after_the_rest(self):
        for page, arguments in (
            ("7", ["new", "report", "7", "--lang", "en"]),
            ("8", ["--lang", "en", "new", "report", "8"]),
        ):
            with self.subTest(arguments):
                done = self.run_it(*arguments)

                self.assertEqual((done.returncode, done.stderr), (0, ""))
                data = json.loads((self.folder / f"pages/{page}-report/page.json").read_text(encoding="utf-8"))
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

    def test_what_it_says_is_utf8_whatever_the_system_uses(self):
        self.env["PYTHONIOENCODING"] = "cp1252"

        done = self.run_it("build", "Ação")

        self.assertEqual(done.stderr, '"Ação" can\'t be the name of a page\n')

    def test_the_pages_are_in_the_cache_of_the_home_folder(self):
        del self.env["ATLAS_PAGES"]

        done = self.run_it("new", "report", "7")

        self.assertEqual((done.returncode, done.stderr), (0, ""))
        self.assertTrue((self.home / ".cache/atlas-pages/7-report/page.json").is_file())

    def test_it_runs_with_the_packages_of_its_venv(self):
        self.make_venv("packages.pth", f"{Path(PIL.__file__).parent.parent}\n")
        # Without the packages of any folder, as a Python nobody installed anything in.
        bare = (sys.executable, "-S")

        done = self.run_it("new", "report", "7", python=bare)

        self.assertEqual((done.returncode, done.stderr), (0, ""))
        self.assertEqual(self.run_it("build", "8-report", python=bare).returncode, 1)

    def test_without_its_packages_it_says_in_one_line_how_to_install_them(self):
        python = "python" if os.name == "nt" else "python3"
        said = f'tools/pages needs Pillow and NumPy: {python} "{COMMAND}" setup\n'

        self.assertEqual(self.run_it("build", "7-report", python=(sys.executable, "-S")).stderr, said)

        # An install that failed halfway leaves a venv without them.
        self.make_venv()
        done = self.run_it("build", "7-report")
        self.assert_one_line(done)
        self.assertEqual(done.stderr, said)

    def test_packages_copied_halfway_are_as_none(self):
        for content in ("import PIL._gone", "raise ImportError('a part of it is missing')"):
            with self.subTest(content):
                self.make_venv("PIL/__init__.py", content)

                self.assert_one_line(self.run_it("build", "7-report"), "tools/pages needs Pillow and NumPy")

    def test_a_venv_whose_python_is_gone_is_as_none(self):
        python = self.make_venv()
        settings = self.venv / "pyvenv.cfg"
        lines = settings.read_text(encoding="utf-8").splitlines()
        gone = [f"home = {self.folder / 'gone'}" if it.startswith("home") else it for it in lines]
        settings.write_text("\n".join(gone), encoding="utf-8")
        if os.name != "nt":
            python.unlink()
            python.symlink_to(self.folder / "gone/python")

        done = self.run_it("new", "report", "7")

        self.assertEqual((done.returncode, done.stderr), (0, ""))

    def test_a_file_open_in_another_program_is_named(self):
        self.run_it("new", "report", "7")
        write_page(self.folder / "pages/7-report")
        for command in ("build", "published"):
            self.assertEqual(self.run_it(command, "7-report").stderr, "")
        file = self.folder / "pages/7-report/published.json"

        with file.open("rb"):
            done = self.run_it("published", "7-report")

        # Only Windows keeps an open file from being replaced.
        if os.name == "nt":
            self.assert_one_line(done, "published.json", "open in another program")
        else:
            self.assertEqual((done.returncode, done.stderr), (0, ""))
        self.assertIn("data.js", json.loads(file.read_text(encoding="utf-8")))

    def test_a_file_or_a_folder_that_cant_be_used_is_named(self):
        self.run_it("new", "report", "7")
        page = self.folder / "pages/7-report"
        write_page(page)
        # A file where a folder goes, which no system writes in, whoever runs the tests.
        (page / "page").write_text("", encoding="utf-8")

        done = self.run_it("build", "7-report")

        self.assertEqual((done.returncode, done.stderr.count("\n")), (1, 1), done.stderr)
        self.assertIn(str(page / "page"), done.stderr)

    @unittest.skipIf(os.name == "nt" or os.geteuid() == 0, "Windows has no such permissions, and root has them all")
    def test_a_file_that_cant_be_read_and_a_folder_that_cant_be_written_are_named(self):
        self.run_it("new", "report", "7")
        page = self.folder / "pages/7-report"
        self.addCleanup(page.chmod, 0o700)
        for path, mode in ((page / "page.json", 0o000), (page, 0o500)):
            with self.subTest(path):
                write_page(page)
                path.chmod(mode)
                done = self.run_it("build", "7-report")
                path.chmod(0o700)

                self.assertEqual((done.returncode, done.stderr.count("\n")), (1, 1), done.stderr)
                self.assertIn(str(path), done.stderr)

    def test_an_older_python_is_said_to_be_too_old(self):
        run = (
            "import runpy, sys; sys.version_info = (3, 11, 9); sys.argv = sys.argv[1:]; "
            "sys.path[0] = str(__import__('pathlib').Path(sys.argv[0]).parent); "
            "runpy.run_path(sys.argv[0], run_name='__main__')"
        )
        another = f'{"py -3.13" if os.name == "nt" else "python3.13"} "{COMMAND}" setup'
        for command in (["build", "7-report"], ["setup"]):
            with self.subTest(command):
                done = self.run_it(*command, python=(sys.executable, "-c", run))

                self.assert_one_line(done, "needs Python 3.12 or newer, and this one is 3.11", another)
        self.assertFalse(self.venv.exists())

    def test_setup_doesnt_run_in_the_venv_it_makes(self):
        python = self.make_venv()

        done = self.run_it("setup", python=(python,))

        self.assert_one_line(done, "setup makes this Python again")
        self.assertTrue(python.exists())

    @unittest.skipIf(os.name == "nt", "Windows has no way to send Ctrl+C to one program only")
    def test_ctrl_c_ends_it_with_nothing_to_say(self):
        # Stops while it loads its packages, in the Python of the venv.
        self.make_venv("PIL.py", "import time\nprint('ready', flush=True)\ntime.sleep(60)\n")
        with subprocess.Popen(
            [sys.executable, COMMAND, "build", "7-report"],
            env=self.env,
            start_new_session=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            encoding="utf-8",
        ) as running:
            self.assertEqual(running.stdout.readline(), "ready\n")
            os.killpg(running.pid, signal.SIGINT)
            _, said = running.communicate(timeout=30)

        self.assertEqual((running.returncode, said), (130, ""))


class SetUp(unittest.TestCase):
    """What setup runs, without running it: only CI installs the packages."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.venv = Path(tmp.name, "venv")
        self.python = self.venv / "python"
        for name, value in (("venv_folder", self.venv), ("venv_python", self.python)):
            patched = mock.patch.object(pages, name, lambda value=value: value)
            patched.start()
            self.addCleanup(patched.stop)

    def set_up(self, *codes):
        done = [mock.Mock(returncode=it) for it in codes]
        with mock.patch("pages.subprocess.run", side_effect=done) as run, mock.patch("builtins.print"):
            try:
                pages.main(["setup"])
                code = 0
            except SystemExit as end:
                code = end.code
        return code, [it.args[0] for it in run.call_args_list]

    def test_it_makes_the_venv_with_the_python_that_called_it_and_installs_the_pinned_packages(self):
        code, (make, install) = self.set_up(0, 0)

        self.assertEqual(code, 0)
        # Over what an install that failed halfway left there, too.
        self.assertEqual(make, [sys.executable, "-m", "venv", "--clear", str(self.venv)])
        self.assertEqual(install[:4], [str(self.python), "-m", "pip", "install"])
        self.assertEqual(install[-2:], ["-r", str(COMMAND.parent / "requirements.txt")])

    def test_it_stops_at_the_step_that_failed(self):
        self.assertEqual(self.set_up(3)[0], 3)
        self.assertEqual(self.set_up(0, 4)[0], 4)


if __name__ == "__main__":
    unittest.main()
