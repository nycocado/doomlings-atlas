import contextlib
import hashlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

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
                path.write_text(path.name)
            entry = {"sha256": cm.sha256(model), "weights": {"sha256": hashlib.sha256(b"best.pt").hexdigest()}}
            Path(folder, lr.SOURCE).write_text(json.dumps({"models": {"a.tflite": entry}}))
            self.assertEqual(lr.sources(folder, {"a.tflite": weights}), {"a.tflite": entry})
            self.assertIn("doesn't come from", stopped(lr.sources, folder, {"a.tflite": others}))
            model.write_text("another")
            self.assertIn("isn't the file", stopped(lr.sources, folder, {"a.tflite": weights}))
            self.assertIn("is missing", stopped(lr.sources, folder, {"a.tflite": Path(folder, "none.pt")}))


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


class Program(unittest.TestCase):
    SAID = (
        "load_ms 812.5\noperations 205\nran_on 205 GPU CL\nran_on 0 CPU\nrun_ms 40.00\nrun_ms 10.00\nrun_ms 12.00\n"
        "run_ms 11.00\npeak_kb 204800\nmeminfo         TOTAL    310000   1  2\nmeminfo   TOTAL PSS:   307200    TOTAL RSS: 1\n"
    )

    def test_what_the_program_says_is_read(self):
        r = pc.read_said(self.SAID)
        self.assertEqual((r["load, ms"], r["first image, ms"], r["each image, ms"]), (812.5, 40, 11))
        self.assertEqual((r["operations"], r["ran on"]), (205, {"GPU CL": 205, "CPU": 0}))
        self.assertEqual((r["highest memory of the process, MB"], r["memory with the GPU's, MB"]), (200, 300))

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


class ThePhone(unittest.TestCase):
    def phone(self, fails=()):
        phone, self.asked = pc.Phone("123", ["/x/run_model"]), []

        def adb(*command):
            self.asked.append(command)
            if command[0] in fails or command[1] in fails:
                raise RuntimeError(command)
            return ""

        phone.adb = adb
        return phone

    def test_its_folder_goes_away_after_an_error(self):
        with self.assertRaises(ValueError), self.phone():
            raise ValueError
        self.assertEqual(self.asked[-1], ("shell", "rm", "-r", pc.FOLDER))
        with self.assertRaises(RuntimeError), self.phone(fails=("push",)):
            pass
        self.assertEqual(self.asked[-1], ("shell", "rm", "-r", pc.FOLDER))

    def test_a_folder_that_was_there_is_left_alone(self):
        with self.assertRaises(RuntimeError), self.phone(fails=("mkdir",)):
            pass
        self.assertEqual(self.asked, [("shell", "mkdir", pc.FOLDER)])


if __name__ == "__main__":
    unittest.main()
