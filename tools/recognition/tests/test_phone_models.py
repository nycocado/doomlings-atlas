import argparse
import contextlib
import hashlib
import io
import json
import os
import platform
import signal
import subprocess
import sys
import tempfile
import time
import unittest
from pathlib import Path
from unittest import mock

import numpy as np
import torch
from torch import nn

sys.path.insert(0, str(Path(__file__).parent.parent))

import convert_models as cm  # noqa: E402
import converted_models as conv  # noqa: E402
import litert_run as lr  # noqa: E402
import phone_check as pc  # noqa: E402
import phone_models as pm  # noqa: E402
import trained_corners as tc  # noqa: E402
import zero_shot as zs  # noqa: E402

on_linux = unittest.skipUnless(platform.system() == "Linux", "phone_check.py runs only on Linux")


def stopped(run, *args):
    """What the script says when it stops."""
    try:
        with contextlib.redirect_stdout(io.StringIO()):
            run(*args)
    except SystemExit as e:
        return str(e)
    return None


class Layer(nn.Module):
    def __init__(self, width):
        super().__init__()
        self.mlp = nn.Module()
        self.mlp.fc, self.mlp.activation_fn = nn.Linear(width, width), nn.GELU()

    def forward(self, x):
        return x + self.mlp.activation_fn(self.mlp.fc(x))


def small_dino(width=8):
    """The parts of a DINOv2 that ImageModel takes, with one layer. CI doesn't have transformers."""
    dino = nn.Module()
    e = dino.embeddings = nn.Module()
    e.patch_embeddings = nn.Module()
    e.patch_embeddings.projection = nn.Conv2d(3, width, 14, 14)
    e.patch_size, e.cls_token = 14, nn.Parameter(torch.randn(1, 1, width))
    places = torch.randn(1, 1 + 22 * 16, width)
    e.interpolate_pos_encoding = lambda x, h, w: places if x.shape == places.shape and (h, w) == (308, 224) else None
    dino.encoder = nn.Module()
    dino.encoder.layer = nn.ModuleList([Layer(width)])
    dino.layernorm = nn.LayerNorm(width)
    return dino, places


class Models(unittest.TestCase):
    def setUp(self):
        torch.manual_seed(0)

    def test_the_written_out_gelu_is_the_tanh_formula(self):
        x = torch.linspace(-20, 20, 401)
        torch.testing.assert_close(pm.TanhGelu()(x), nn.functional.gelu(x, approximate="tanh"), atol=1e-5, rtol=1e-5)

    def test_the_image_model_answers_as_the_dino_it_came_from(self):
        dino, places = small_dino()
        rgb = torch.randint(0, 256, (1, zs.IN_H, zs.IN_W, 3))
        normal = ((rgb / 255 - torch.tensor(zs.MEAN)) / torch.tensor(zs.STD)).float().permute(0, 3, 1, 2)
        with torch.no_grad():
            x = dino.embeddings.patch_embeddings.projection(normal).flatten(2).transpose(1, 2)
            x = torch.cat([dino.embeddings.cls_token, x], 1) + places
            expected = dino.layernorm(dino.encoder.layer[0](x))[:, 0]
            found = pm.ImageModel(dino)(rgb.float())
        # The tanh GELU is off by up to 0.0005 per value.
        torch.testing.assert_close(found, expected, atol=5e-3, rtol=5e-3)

    def test_the_corner_model_answers_as_the_network_it_came_from(self):
        net = tc.CornerNet().requires_grad_(False).eval()
        rgb = torch.randint(0, 256, (1, 64, 64, 3)).float()
        expected = net(rgb.permute(0, 3, 1, 2))
        model = pm.CornerModel(net)
        self.assertFalse(any(isinstance(part, nn.BatchNorm2d) for part in model.modules()))
        torch.testing.assert_close(model(rgb), expected, atol=1e-4, rtol=1e-4)

    def test_pixels_gives_back_what_to_tensor_was_given(self):
        rgb = np.random.default_rng(0).integers(0, 256, (zs.IN_H, zs.IN_W, 3), np.uint8)
        np.testing.assert_array_equal(lr.pixels(zs.to_tensor(rgb)[None])[0], rgb)


class Converting(unittest.TestCase):
    def test_a_model_that_answers_something_else_stops_it(self):
        a = np.array([[1.0, 2, 3], [4, 5, 6]])
        self.assertEqual(cm.refuse_changed("x", a, a * 2), 1)
        for other in ([a[0], [4, -5, 6]], [a[0], [np.nan] * 3]):
            self.assertIn("doesn't answer", stopped(cm.refuse_changed, "x", a, other))

    def test_the_text_file_ties_the_models_to_their_weights(self):
        with tempfile.TemporaryDirectory() as folder:
            model, weights, others = (Path(folder, n) for n in ("a.tflite", "best.pt", "others.pt"))
            for path in (model, weights, others):
                path.write_text(path.name, encoding="utf-8")
            entry = {"sha256": cm.sha256(model), "weights": {"sha256": hashlib.sha256(b"best.pt").hexdigest()}}
            Path(folder, lr.SOURCE).write_text(json.dumps({"models": {"a.tflite": entry}}), encoding="utf-8")
            self.assertEqual(lr.sources(folder, {"a.tflite": weights}), {"a.tflite": entry})
            self.assertIn("doesn't come from", stopped(lr.sources, folder, {"a.tflite": others}))
            model.write_text("another", encoding="utf-8")
            self.assertIn("isn't the file", stopped(lr.sources, folder, {"a.tflite": weights}))


class OtherSystems(unittest.TestCase):
    """What a script says where it can't run, before anything else, and that it goes on where it can."""

    def says(self, run, system, processor):
        with (
            mock.patch.object(platform, "system", return_value=system),
            mock.patch.object(platform, "machine", return_value=processor),
            mock.patch.object(
                sys, "argv", ["script.py", "--corners", "nowhere.pt", *(["--here"] if run is pc.main else [])]
            ),
        ):
            return stopped(run)

    def test_the_conversion_names_the_systems_it_runs_on(self):
        for system, processor in (("Windows", "AMD64"), ("Darwin", "x86_64"), ("Linux", "aarch64")):
            with self.subTest(system, processor=processor):
                said = self.says(cm.main, system, processor)
                for word in ("convert_models.py", "Linux", "x86_64", "Apple processor", "WSL", processor):
                    self.assertIn(word, said)
        for system, processor in (("Linux", "x86_64"), ("Darwin", "arm64")):
            with self.subTest(system, processor=processor):
                self.assertIn("nowhere.pt", self.says(cm.main, system, processor))

    def test_the_phone_script_says_it_is_for_linux(self):
        for system, name in (("Windows", "Windows"), ("Darwin", "macOS")):
            with self.subTest(system):
                said = self.says(pc.main, system, "arm64")
                for word in ("phone_check.py runs only on Linux", name):
                    self.assertIn(word, said)
        self.assertIn("nowhere.pt", self.says(pc.main, "Linux", "x86_64"))


class Measuring(unittest.TestCase):
    def test_only_a_sure_fall_is_a_no(self):
        for interval, answer in (([-0.01, 0.0], "yes"), ([0.0, 0.01], "yes"), ([-0.01, -0.001], "no")):
            self.assertEqual(conv.verdict({"95% interval": interval}), answer)

    def test_the_margin_comes_from_the_tuning_half_alone(self):
        tuning = np.array([True, True, True, False, False, False])
        side = {
            "sure": np.array([0.3, 0.2, 0.01, 0.25, 0.19, 0.05]),
            "opens right": np.array([True, True, False, True, False, False]),
        }
        again, adr = (row for _, row in conv.opening(side, tuning))
        self.assertEqual(
            again, {"margin": 0.2, "open, tuning": 2, "wrong, tuning": 0, "open, check": 1, "wrong, check": 0}
        )
        self.assertEqual((adr["open, check"], adr["wrong, check"]), (2, 1))


@on_linux
class Program(unittest.TestCase):
    SAID = (
        "load_ms 812.5\noperations 205\nran_on 205 GPU CL\nran_on 0 CPU\nrun_ms 40.00\nrun_ms 10.00\nrun_ms 12.00\n"
        "run_ms 11.00\npeak_kb 204800\nmeminfo         TOTAL    310000   1  2\nmeminfo   TOTAL PSS:   307200    TOTAL RSS: 1\n"
    )

    def test_what_the_program_says_is_read(self):
        r = pc.read_said([self.SAID])
        self.assertEqual((r["load, ms"], r["first image, ms"], r["each image, ms"]), (812.5, 40, 11))
        self.assertEqual((r["operations"], r["ran on"]), (205, {"GPU CL": 205, "CPU": 0}))
        self.assertEqual((r["highest resident memory (VmHWM), MB"], r["memory at the end (PSS), MB"]), (200, 300))

    def test_looking_at_many_photos_at_once_finds_what_one_at_a_time_does(self):
        rng = np.random.default_rng(0)
        photos = [rng.integers(0, 256, (90, 60, 3), np.uint8) for _ in range(3)]
        photos.append(np.zeros((90, 60, 3), np.uint8))

        def scores_of(view):
            # Corners that depend on the view, and make no card in the last photo, which is black.
            place = 3 + int(view[:, :, 0].mean()) % 4
            s = np.zeros((4, 32, 32), np.float32)
            for m, (x, y) in zip(s, [(place, place), (24, 5), (25, 26), (4, 27)]):
                m[y, x] = 40
            return s if view[64, 64].any() else s[::-1]

        one = [tc.find(scores_of, p, 128) for p in photos]
        many = pc.corners_of(photos, 128, lambda views: np.stack([scores_of(v) for v in views]))
        self.assertIsNone(one[3])
        for a, b in zip(one[:3], many):
            np.testing.assert_allclose(a, b)
        self.assertIsNone(many[3])


# As on a phone, what it started goes on if adb itself is killed.
FAKE_ADB = """#!/bin/sh
echo "$*" >> {root}/asked
shift 2
case $1 in
  shell) shift; case "$*" in *{fails}*) echo no phone; exit 1;; esac; setsid sh -c "$*" & wait $!;;
  *) cp "$2" "$3";;
esac
"""
# Enters the phone, starts a program that never ends, and waits to be stopped.
STOPPED = """
import signal, sys
from pathlib import Path
sys.path.insert(0, {scripts!r})
import numpy as np, phone_check as pc
pc.SDK, pc.FOLDER = Path({root!r}), {root!r} + "/phone-"
signal.signal(signal.SIGTERM, pc.stop)
signal.signal(signal.SIGHUP, pc.stop)
with pc.Phone("123", [{root!r} + "/run_model"]) as phone:
    phone.run("m", "gpu", 4, np.zeros(1, np.uint8), Path({root!r}))
"""


@on_linux
class ThePhone(unittest.TestCase):
    """With an adb that runs everything on this computer."""

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        (self.root / "platform-tools").mkdir()
        self.adb()
        for name, value in (("SDK", self.root), ("FOLDER", f"{self.root}/phone-"), ("WAIT", 0)):
            patch = mock.patch.object(pc, name, value)
            patch.start()
            self.addCleanup(patch.stop)

    def adb(self, fails="nothing"):
        adb = self.root / "platform-tools" / "adb"
        adb.write_text(FAKE_ADB.format(root=self.root, fails=fails), encoding="utf-8")
        adb.chmod(0o755)

    def phone(self, program="echo load_ms 1"):
        path = self.root / "run_model"
        path.write_text(f"#!/bin/sh\n{program}\n", encoding="utf-8")
        return pc.Phone("123", [path])

    def left(self):
        return list(self.root.glob("phone-*"))

    def test_its_folder_goes_away_after_an_error_and_every_command_names_the_phone(self):
        with self.assertRaises(ValueError), self.phone():
            self.assertEqual(len(self.left()), 1)
            raise ValueError
        self.assertEqual(self.left(), [])
        self.assertTrue(
            all(c.startswith("-s 123 ") for c in (self.root / "asked").read_text(encoding="utf-8").splitlines())
        )

    def test_another_folder_is_left_alone(self):
        (self.root / "phone-other").mkdir()
        with self.phone():
            pass
        self.assertEqual(self.left(), [self.root / "phone-other"])

    def test_a_folder_that_stays_is_said_with_the_command_that_deletes_it(self):
        for fails in ("mkdir*|*rm", "rm"):
            self.adb(fails=fails)
            said = io.StringIO()
            phone = self.phone()
            with self.subTest(fails), contextlib.redirect_stderr(said), contextlib.suppress(RuntimeError), phone:
                pass
            self.assertIn(f"adb -s 123 shell rm -r {phone.folder}", said.getvalue())

    def test_a_phone_that_comes_back_gets_its_folder_deleted(self):
        phone = self.phone()
        back = mock.patch.object(pc.time, "sleep", side_effect=lambda _: self.adb())
        with mock.patch.object(pc, "WAIT", 30), back, contextlib.redirect_stderr(io.StringIO()), phone:
            self.adb(fails="rm")
        self.assertEqual(self.left(), [])

    def test_a_phone_that_went_away_does_not_hide_the_first_reason(self):
        self.adb(fails="cat?/*errors.txt")
        with self.phone("echo run_ms 7; exit 3") as phone, self.assertRaises(RuntimeError) as failed:
            phone.run("m", "gpu", 4, np.zeros(1, np.uint8), self.root)
        for part in ("failed with 3", "run_ms 7", "no phone"):
            self.assertIn(part, str(failed.exception))

    def test_the_whole_reason_of_a_failure_is_kept(self):
        program = "for i in $(seq 2000); do echo line $i >&2; done; exit 3"
        with self.phone(program) as phone, self.assertRaises(RuntimeError) as failed:
            phone.run("m", "gpu", 4, np.zeros(1, np.uint8), self.root)
        self.assertIn("line 1\n", str(failed.exception))
        self.assertIn("line 2000\n", str(failed.exception))
        self.assertIn("failed with 3", str(failed.exception))

    def test_the_program_gets_the_options_of_the_gpu(self):
        with self.phone('echo "$@"; touch answers.bin') as phone:
            said, _, _ = phone.run("m", "gpu", 4, np.zeros(1, np.uint8), self.root, ["precision=2"])
        self.assertEqual(said, "m gpu 4 images.bin answers.bin precision=2\n")

    def test_the_state_of_the_phone(self):
        dumpsys = self.root / "dumpsys"
        dumpsys.write_text(
            "#!/bin/sh\n[ $1 = battery ] && echo '  temperature: 321' || echo '  mWakefulness=Asleep'\n",
            encoding="utf-8",
        )
        dumpsys.chmod(0o755)
        with mock.patch.dict(os.environ, {"PATH": f"{self.root}:{os.environ['PATH']}"}):
            self.assertEqual(self.phone().state(), {"battery, C": 32.1, "screen": "Asleep"})
            dumpsys.write_text("#!/bin/sh\necho nothing\n", encoding="utf-8")
            self.assertEqual(self.phone().state(), {"battery, C": None, "screen": None})

    def test_a_stopped_script_stops_its_program_and_deletes_the_folder(self):
        for number in (signal.SIGINT, signal.SIGTERM, signal.SIGHUP):
            self.phone(f"echo $$ > {self.root}/running; exec sleep 60")
            (self.root / "running").unlink(missing_ok=True)
            code = STOPPED.format(scripts=str(Path(pc.__file__).parent), root=str(self.root))
            script = subprocess.Popen([sys.executable, "-c", code], stderr=subprocess.DEVNULL)
            running = self.root / "running"
            for _ in range(600):
                if running.exists() and running.read_text(encoding="utf-8").strip():
                    break
                time.sleep(0.1)
            script.send_signal(number)
            self.assertNotEqual(script.wait(30), 0)
            with self.subTest(number):
                self.assertEqual(self.left(), [])
                stat = Path("/proc", running.read_text(encoding="utf-8").strip(), "stat")
                self.assertTrue(not stat.exists() or stat.read_text(encoding="utf-8").split()[2] == "Z")


@on_linux
class OnAPlace(unittest.TestCase):
    """The way with the models on one place, where one of them may fail."""

    CARD = [[20.0, 20.0], [83.0, 20.0], [83.0, 108.0], [20.0, 108.0]]

    def try_place(self, answers, place="gpu", bits=32, drops_at=None, state=None):
        """answers: what each model answers per image, or None if it fails."""

        self.asked = []

        class Phone:
            def state(_):
                return state() if state else {"screen": "Awake"}

            def run(_, model, place, threads, images, work, options):
                self.asked.append(options)
                if len(self.asked) == drops_at:
                    raise RuntimeError("the phone went away")
                if answers[model] is None:
                    raise RuntimeError(f"{model} is refused")
                said = "load_ms 1\noperations 1\npeak_kb 1024\n" + "run_ms 5\n" * len(images)
                return said, "the log", np.concatenate([np.ravel(answers[model])] * len(images)).astype(np.float32)

        computer = {"corners": [self.CARD], "cards": np.eye(2, dtype=np.float32)}
        computer |= {"first": np.array([1]), "top1": np.array([True])}
        query = {"image": "a_1.jpg", "id": "y", "corners": self.CARD}
        card_data = {i: {"id": i, "name": i} for i in "xy"}
        saves, r = [], {}
        with tempfile.TemporaryDirectory() as folder:
            a = argparse.Namespace(out=Path(folder), threads=4, bits=bits)
            photo = np.zeros((128, 128, 3), np.uint8)
            pc.try_place(
                Phone(), place, a, [photo], [query], card_data, computer, 128, r, lambda: saves.append(json.dumps(r))
            )
            logs = sorted(p.name for p in Path(folder).glob("log-*"))
        self.assertEqual(len(saves), 2)
        return r, logs

    def maps(self):
        s = np.zeros((4, 32, 32), np.float32)
        for m, (x, y) in zip(s, [(5, 5), (20, 5), (20, 26), (5, 26)]):
            m[y, x] = 40
        return s

    def test_both_models_and_the_time_of_a_photo(self):
        r, logs = self.try_place({"corners.tflite": self.maps(), "cards.tflite": [0, 2]})
        self.assertEqual(r["cards.tflite"]["right"], 1)
        self.assertEqual(r["cards.tflite"]["corners from"], "the phone")
        # Two looks and both ways up, 5 ms each.
        self.assertEqual(r["each photo, ms"], 20)
        self.assertEqual(len(logs), 3)
        self.assertIn("no total", r["cards.tflite"]["runs"][0]["memory at the end (PSS), MB"])
        self.assertEqual(r["cards.tflite"]["runs"][0]["before"], {"screen": "Awake"})

    def test_a_state_that_cannot_be_read_costs_no_answers(self):
        gone = mock.Mock(side_effect=RuntimeError("the phone went away"))
        r, _ = self.try_place({"corners.tflite": self.maps(), "cards.tflite": [0, 2]}, state=gone)
        self.assertEqual(r["cards.tflite"]["right"], 1)
        self.assertEqual(r["each photo, ms"], 20)
        run = r["corners.tflite"]["runs"][0]
        self.assertEqual((run["before"], run["after"]), ("unknown", "unknown"))

    def test_in_parts_it_is_the_same(self):
        answers = {"corners.tflite": self.maps(), "cards.tflite": [0, 2]}
        whole, _ = self.try_place(answers)
        with mock.patch.object(pc, "PART", 1):
            parts, logs = self.try_place(answers)
            self.assertEqual(len(logs), 4)
            cut, logs = self.try_place(answers, drops_at=4)
        self.assertEqual(parts["cards.tflite"]["right"], whole["cards.tflite"]["right"])
        self.assertEqual(parts["cards.tflite"]["runs"][0]["images"], 2)
        # Both ways up are two images, and the second one was lost.
        self.assertIn("went away", cut["cards.tflite"]["failed"])
        self.assertEqual(cut["cards.tflite"]["runs"][0]["images"], 1)
        self.assertNotIn("each photo, ms", cut)
        self.assertEqual(len(logs), 3)

    def test_the_times_of_parts_leave_out_the_first_image_of_each(self):
        said = "load_ms {}\noperations 1\nrun_ms 90\nrun_ms {}\npeak_kb {}\n"
        r = pc.read_said([said.format(10, 5, 1024), said.format(20, 7, 4096)])
        self.assertEqual((r["load, ms"], r["first image, ms"], r["each image, ms"]), (15, 90, 6))
        self.assertEqual((r["images"], r["highest resident memory (VmHWM), MB"]), (4, 4))

    def test_what_each_place_computes_in(self):
        for place, bits, computes, options in (
            ("gpu", 32, "32 bits", ["precision=2"]),
            ("gpu", 16, "16 bits", ["precision=1"]),
            ("cpu", 16, "32 bits", []),
        ):
            r, _ = self.try_place({"corners.tflite": self.maps(), "cards.tflite": [0, 2]}, place, bits)
            with self.subTest(place=place, bits=bits):
                self.assertEqual(r["computes in"], computes)
                self.assertEqual(self.asked, [options] * 3)

    def test_without_the_detector_the_image_model_takes_the_corners_of_the_computer(self):
        for corners in (None, self.maps() * np.nan, self.maps()[::-1]):
            r, _ = self.try_place({"corners.tflite": corners, "cards.tflite": [0, 2]})
            self.assertIn("the computer", r["cards.tflite"]["corners from"])
            self.assertEqual(r["cards.tflite"]["photos with another first card"], [])
            self.assertNotIn("each photo, ms", r)
        self.assertEqual(r["corners.tflite"]["photos with a card found"], 0)

    def test_without_the_image_model_the_detector_stays_in_the_report(self):
        for cards, why in ((None, "is refused"), ([np.nan, 1], "2 of 2 answers aren't numbers")):
            r, _ = self.try_place({"corners.tflite": self.maps(), "cards.tflite": cards})
            self.assertEqual(r["corners.tflite"]["photos with a card found"], 1)
            self.assertIn(why, r["cards.tflite"]["failed"])
            self.assertNotIn("each photo, ms", r)


@on_linux
class Output(unittest.TestCase):
    def test_a_folder_with_answers_of_another_run_is_refused(self):
        with tempfile.TemporaryDirectory() as folder:
            Path(folder, "answers-gpu-corners.tflite-1-1.bin").touch()
            asked = ["phone_check.py", "--phone", "123", "--out", folder, "--build", folder]
            with mock.patch.object(sys, "argv", asked), mock.patch.object(pc, "download", side_effect=AssertionError):
                self.assertIn("another run", stopped(pc.main))


@on_linux
class Downloads(unittest.TestCase):
    def test_a_file_that_is_there_counts_only_if_it_is_the_right_one(self):
        with tempfile.TemporaryDirectory() as folder:
            theirs, path = Path(folder, "theirs"), Path(folder, "sdk.zip")
            theirs.write_text("right", encoding="utf-8")
            path.write_text("junk", encoding="utf-8")
            with mock.patch.object(pc, "DOWNLOADS", {"sdk.zip": (theirs.as_uri(), cm.sha256(theirs))}):
                pc.download(Path(folder))
                self.assertEqual(path.read_text(encoding="utf-8"), "right")
                theirs.write_text("changed", encoding="utf-8")
                pc.download(Path(folder))
                path.unlink()
                self.assertIn("isn't the file", stopped(pc.download, Path(folder)))
                self.assertFalse(path.exists())


class SeenPhotos(unittest.TestCase):
    """Weights that saw a photo they would be measured on."""

    def refuse(self, corners_saw=None, cards_saw=None):
        photos = {"a_1.jpg": "one", "a_2.jpg": "two"}
        queries = [{"image": i, "id": "x"} for i in photos]
        training = conv.trec.which_training(conv.SETUP, None)
        cards_seen = {i: {"sha256": h, "cards": ["x"]} for i, h in (cards_saw or {}).items()}
        with tempfile.TemporaryDirectory() as folder:
            corners, cards = Path(folder, "corners.pt"), Path(folder, "cards.pt")
            torch.save({"net": {}, "settings": tc.NETWORK, "photos": {"training": corners_saw or {}}}, corners)
            seen = {"training": cards_seen, "held out": {}, "card images": {"x": "hash"}}
            torch.save({"net": {}, "settings": training, "photos": seen}, cards)
            with (
                mock.patch.object(conv.ps, "photo_hashes", return_value=photos),
                # a_2.jpg is the check half.
                mock.patch.object(conv.tp.nr, "tuning_half", return_value=np.array([True, False])),
            ):
                return stopped(conv.refuse_seen, corners, cards, folder, queries, {"x": {"set": "classic", "id": "x"}})

    def test_are_refused(self):
        self.assertIsNone(self.refuse())
        self.assertIsNone(self.refuse(corners_saw={"a_1.jpg": "one"}))
        self.assertIn("a_2.jpg of the training photos", self.refuse(corners_saw={"a_2.jpg": "two"}))
        # The image model learned from neither half.
        for seen in ({"a_1.jpg": "one"}, {"a_9.jpg": "two"}):
            self.assertIn("of the measured photos", self.refuse(cards_saw=seen))


class EarlierRuns(unittest.TestCase):
    def test_what_came_from_something_else_is_measured_again(self):
        with tempfile.TemporaryDirectory() as folder, contextlib.redirect_stdout(io.StringIO()) as said:
            path = Path(folder, "saved")
            self.assertIsNone(conv.from_earlier(path, lambda: 1))
            path.touch()
            self.assertEqual(conv.from_earlier(path, lambda: 1), 1)
            self.assertIsNone(conv.from_earlier(path, lambda: sys.exit("other photos")))
        self.assertIn("other photos", said.getvalue())


class FirstStage(unittest.TestCase):
    def test_its_weights_are_refused_and_the_others_pass(self):
        for settings in ({}, {"spoiled": 0.4, "strips": [0.45]}):
            cm.refuse_first_stage("best.pt", {"settings": settings})
        with self.assertRaisesRegex(SystemExit, "first stage"):
            cm.refuse_first_stage("best.pt", {"settings": {"spoiled": 0.5, "strips": None}})


if __name__ == "__main__":
    unittest.main()
