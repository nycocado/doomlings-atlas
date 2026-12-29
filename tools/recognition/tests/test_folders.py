import contextlib
import importlib
import io
import json
import os
import platform
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

TOOL = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(TOOL))

import folders  # noqa: E402

# What each command needs to be given, and the folder it writes to.
COMMANDS = {
    ("zero_shot",): "image",
    ("name_reading",): "name",
    ("points_color",): "points-color",
    ("combined_signals",): "combined",
    ("corner_detection", "tolerance"): "corners",
    ("photo_to_card",): "photo-to-card",
    ("train_corners",): "training/corners",
    ("trained_recognition", "--extra", "more"): "training/cards",
    ("train_card_model", "--extra", "more"): "training/card-model",
    ("bad_and_covered",): "bad-and-covered",
    ("convert_models",): "litert",
    ("converted_models",): "litert/measured",
    ("phone_check", "--phone", "123"): "litert/phone",
    ("phone_check", "--here"): "litert/here",
}
TRAININGS = (
    ("train_corners",),
    ("trained_recognition", "--extra", "more"),
    ("train_card_model", "--extra", "more"),
)
CARDS = "training/card-model/with-strips-every-set/best.pt"
# While its folder is there, a finished training isn't done again.
AGAIN = "after deleting or moving that folder if its training is finished"


class Folders(unittest.TestCase):
    """Without the variable, in a checkout that is no worktree, whatever this one is."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.tmp = Path(tmp.name).resolve()
        self.checkout = self.tmp / "checkout"
        (self.checkout / ".git").mkdir(parents=True)
        for patch in (mock.patch.dict(os.environ), mock.patch.object(folders, "CHECKOUT", self.checkout)):
            patch.start()
            self.addCleanup(patch.stop)
        os.environ.pop("ATLAS_RECOGNITION", None)

    def git_file(self, folder):
        (self.checkout / ".git").rmdir()
        (self.checkout / ".git").write_text(f"gitdir: {folder}\n", encoding="utf-8")

    def options(self, script, *given):
        with mock.patch.object(sys, "argv", [f"{script}.py", *given]):
            return importlib.import_module(script).arguments()

    def stopped(self, script, *given, run="main"):
        """What the script says when it stops."""
        with (
            mock.patch.object(sys, "argv", [f"{script}.py", *given]),
            contextlib.redirect_stdout(io.StringIO()),
            self.assertRaises(SystemExit) as end,
        ):
            getattr(importlib.import_module(script), run)()
        return str(end.exception)


class Defaults(Folders):
    def outputs(self):
        return {command: Path(self.options(*command).out) for command in COMMANDS}

    def test_every_script_writes_to_a_folder_of_its_own_in_the_project(self):
        outputs = self.outputs()
        self.assertEqual(outputs, {command: TOOL / "out" / name for command, name in COMMANDS.items()})
        self.assertEqual(len(set(outputs.values())), len(COMMANDS))

    def test_the_variable_replaces_the_folder_of_all_of_them(self):
        os.environ["ATLAS_RECOGNITION"] = str(self.tmp / "mine")
        self.assertEqual(self.outputs(), {command: self.tmp / "mine" / name for command, name in COMMANDS.items()})

    def test_what_another_script_wrote_is_read_from_where_it_wrote_it(self):
        os.environ["ATLAS_RECOGNITION"] = str(self.tmp)
        corners = self.tmp / "training/corners/best.pt"
        self.assertEqual(self.options("photo_to_card").weights, corners)
        for command in (("convert_models",), ("converted_models",), ("phone_check", "--here")):
            with self.subTest(command):
                a = self.options(*command)
                self.assertEqual((a.corners, a.cards), (corners, self.tmp / CARDS))
        for command in (("converted_models",), ("phone_check", "--here")):
            self.assertEqual(self.options(*command).models, self.tmp / "litert")
        a = self.options("phone_check", "--here")
        self.assertEqual((a.measured, a.build), (self.tmp / "litert/measured", self.tmp / "litert/phone-build"))

    def test_an_option_wins_over_the_variable(self):
        os.environ["ATLAS_RECOGNITION"] = str(self.tmp)
        for command in COMMANDS:
            with self.subTest(command):
                self.assertEqual(Path(self.options(*command, "--out", "there").out), Path("there"))
        self.assertEqual(self.options("photo_to_card", "--weights", "w.pt").weights, Path("w.pt"))

    def test_the_options_two_reports_keep_can_be_saved(self):
        for command in (("combined_signals",), ("trained_recognition", "--extra", "more")):
            self.assertEqual(json.loads(json.dumps(vars(self.options(*command))))["out"], self.options(*command).out)


class TheVariable(Folders):
    def test_empty_is_not_set(self):
        os.environ["ATLAS_RECOGNITION"] = ""
        self.assertEqual(Path(folders.of("name_reading")), TOOL / "out" / "name")

    def test_a_home_folder_is_found(self):
        os.environ.update(HOME=str(self.tmp), USERPROFILE=str(self.tmp), ATLAS_RECOGNITION="~/mine")
        self.assertEqual(Path(folders.of("name_reading")), self.tmp / "mine" / "name")

    def test_a_relative_one_is_said_whole(self):
        with contextlib.chdir(self.tmp):
            os.environ["ATLAS_RECOGNITION"] = "mine"
            self.assertEqual(Path(folders.of("name_reading")), self.tmp / "mine" / "name")


class TrainingInAWorktree(Folders):
    def setUp(self):
        super().setUp()
        self.git_file("/repo/.git/worktrees/some-ticket")

    def test_stops_before_any_photo_is_opened(self):
        import photo_set

        with mock.patch.object(photo_set, "read_json", side_effect=AssertionError("a label was opened")):
            for script, *given in TRAININGS:
                for more in ([], ["--photos", "8"], *([["--resume"]] if script == "train_corners" else [])):
                    with self.subTest(script, more=more):
                        said = self.stopped(script, *given, *more)
                        for word in ("worktree", "ATLAS_RECOGNITION", "--out", str(TOOL / "out" / "training")):
                            self.assertIn(word, said)

    def test_an_empty_variable_does_not_let_it_go_on(self):
        os.environ["ATLAS_RECOGNITION"] = ""
        for command in TRAININGS:
            self.assertIn("worktree", self.stopped(*command, run="arguments"))

    def test_goes_on_with_the_variable(self):
        os.environ["ATLAS_RECOGNITION"] = str(self.tmp)
        for command in TRAININGS:
            self.assertEqual(Path(self.options(*command).out), self.tmp / COMMANDS[command])

    def test_goes_on_with_out_even_inside_the_worktree(self):
        for command in TRAININGS:
            for out in (str(self.tmp), str(TOOL / "out" / COMMANDS[command])):
                self.assertEqual(self.options(*command, "--out", out).out, out)

    def test_only_a_training_stops(self):
        for command in COMMANDS.keys() - TRAININGS:
            with self.subTest(command):
                self.assertEqual(Path(self.options(*command).out), TOOL / "out" / COMMANDS[command])


class TrainingElsewhere(Folders):
    def trains(self):
        for command in TRAININGS:
            self.assertEqual(Path(self.options(*command).out), TOOL / "out" / COMMANDS[command])

    def test_goes_on_in_a_submodule_or_with_the_git_folder_elsewhere(self):
        self.git_file("../.git/modules/atlas")
        self.trains()

    def test_goes_on_in_a_copy_without_git(self):
        (self.checkout / ".git").rmdir()
        self.trains()

    def test_a_worktree_with_a_relative_path_is_one_too(self):
        self.git_file("../repo/.git/worktrees/some-ticket")
        self.assertIn("worktree", self.stopped("train_corners", run="arguments"))

    def test_a_worktree_with_a_path_that_is_not_utf_8_is_one_too(self):
        (self.checkout / ".git").rmdir()
        (self.checkout / ".git").write_bytes(b"gitdir: /caf\xe9/.git/worktrees/some-ticket\n")
        self.assertIn("worktree", self.stopped("train_corners", run="arguments"))


class Missing(Folders):
    """A script that reads what another one writes, when it isn't there."""

    def setUp(self):
        super().setUp()
        os.environ["ATLAS_RECOGNITION"] = str(self.tmp / "mine")
        # Where every script runs: elsewhere some stop before they look for a file.
        for name, here in (("system", "Linux"), ("machine", "x86_64")):
            patch = mock.patch.object(platform, name, return_value=here)
            patch.start()
            self.addCleanup(patch.stop)

    def made(self, *names):
        for name in names:
            path = self.tmp / "mine" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text("{}", encoding="utf-8")

    def says(self, path, by, option, script, *given, more=()):
        said = self.stopped(script, *given)
        path = self.tmp / "mine" / path
        for word in (path.name, str(path.parent), by, option, "ATLAS_RECOGNITION", *more):
            self.assertIn(word, said)

    def test_the_weights_of_the_detector_from_photo_to_card(self):
        self.says(
            "training/corners/best.pt",
            "train_corners.py",
            "--weights",
            "photo_to_card",
            more=[AGAIN, "leave trained out"],
        )

    def test_the_data_of_tesseract(self):
        os.environ["TESSDATA_PREFIX"] = str(self.tmp)
        said = self.stopped("name_reading", "--readers", "tesseract")
        for word in ("eng.traineddata", str(self.tmp), "TESSDATA_PREFIX"):
            self.assertIn(word, said)
        os.environ["TESSDATA_PREFIX"] = ""
        with mock.patch.object(Path, "exists", return_value=False):
            self.assertIn("/usr/share/tesseract/tessdata", self.stopped("name_reading", "--readers", "tesseract"))

    def test_the_weights_of_both_trainings(self):
        for command in (("convert_models",), ("converted_models",), ("phone_check", "--here")):
            with self.subTest(command):
                self.says("training/corners/best.pt", "train_corners.py", "--corners", *command, more=[AGAIN])
        self.made("training/corners/best.pt")
        for command in (("convert_models",), ("converted_models",), ("phone_check", "--here")):
            with self.subTest(command):
                self.says(CARDS, "train_card_model.py", "--cards", *command, more=[AGAIN])
        self.assertFalse((self.tmp / "mine" / "litert").exists())

    def test_the_converted_models(self):
        self.made("training/corners/best.pt", CARDS)
        for name in ("models.json", "corners.tflite", "cards.tflite"):
            for command in (("converted_models",), ("phone_check", "--here")):
                with self.subTest(name, command=command):
                    self.says(f"litert/{name}", "convert_models.py", "--models", *command)
            self.made(f"litert/{name}")

    def test_the_measurements_of_the_converted_models(self):
        self.made("training/corners/best.pt", CARDS)
        self.made(*(f"litert/{name}" for name in ("models.json", "corners.tflite", "cards.tflite")))
        import litert_run

        with mock.patch.object(litert_run, "sources", return_value={}):
            for name in ("corners-litert-cpu.json", "images-litert-cpu.npz"):
                self.says(f"litert/measured/{name}", "converted_models.py", "--measured", "phone_check", "--here")
                self.made(f"litert/measured/{name}")

    @unittest.skipIf(os.name == "nt", "Windows itself takes link/.. as the folder the link is in")
    def test_a_file_behind_a_link_is_not_missing(self):
        self.made("far/deep/other", "far/best.pt")
        (self.tmp / "link").symlink_to(self.tmp / "mine/far/deep", target_is_directory=True)
        folders.refuse_missing(self.tmp / "link/../best.pt", "train_corners.py", "--weights")

    def test_only_building_the_program_needs_none_of_them(self):
        import phone_check

        with mock.patch.object(phone_check, "download", side_effect=SystemExit("downloading")):
            self.assertEqual(self.stopped("phone_check", "--prepare"), "downloading")


if __name__ == "__main__":
    unittest.main()
