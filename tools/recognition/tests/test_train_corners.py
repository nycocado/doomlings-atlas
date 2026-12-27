import contextlib
import io
import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import cv2
import numpy as np
import torch

sys.path.insert(0, str(Path(__file__).parent.parent))

import train_corners as tr  # noqa: E402
import trained_corners as tc  # noqa: E402
import training_photos as tp  # noqa: E402

SETTINGS = {"seed": 1, "epochs": 3, "patience": 3, "batch": 4, "lr": 1e-3, "size": 64}


def drawn_photo(path, rng):
    """A white card on a dark table, and its corners."""
    angle = rng.uniform(0, 2 * np.pi)
    turn = np.array([[np.cos(angle), -np.sin(angle)], [np.sin(angle), np.cos(angle)]])
    corners = np.array([[-32, -45], [32, -45], [32, 45], [-32, 45]]) @ turn.T + (200, 150) + rng.uniform(-10, 10, 2)
    photo = np.full((300, 400, 3), 40, np.uint8)
    cv2.fillConvexPoly(photo, np.int32(corners.round()), (240, 240, 240))
    cv2.imwrite(str(path), photo)
    return corners.tolist()


class TrainingLook(unittest.TestCase):
    def test_every_corner_of_the_card_stays_in_the_view(self):
        rng = np.random.default_rng(0)
        for _ in range(500):
            card = np.array([[0, 0], [63, 0], [63, 88], [0, 88]]) * rng.uniform(1, 6)
            card = card + rng.uniform(-0.1, 0.1, (4, 2)) * card[2, 0] + 1000
            seen = tc.move(card, tc.view_matrix(*tr.training_look(card, rng), 100))
            self.assertTrue(((seen > 0) & (seen < 99)).all(), seen)


class Training(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        (self.root / "final").mkdir()
        rng = np.random.default_rng(0)
        photos = []
        for i in range(10):
            name = f"{'ac'[i % 2]}_{1000 + i}.jpg"
            corners = drawn_photo(self.root / "final" / name, rng)
            photos.append(
                {"image": name, "scene": name[0].upper(), "data": str(self.root), "sha256": name, "cards": [corners]}
            )
        self.fit, self.held_out = photos[:8], photos[8:]

    def train(self, out, resume=False, stop_after=None, workers=0, **changed):
        with contextlib.redirect_stdout(io.StringIO()):
            return tr.train(
                self.fit,
                self.held_out,
                {**SETTINGS, **changed},
                self.root / out,
                "cpu",
                workers=workers,
                resume=resume,
                pretrained=False,
                stop_after=stop_after,
            )

    def net(self, out, name="last.pt"):
        return torch.load(self.root / out / name, weights_only=True)["net"]

    def test_the_loss_goes_down(self):
        history = self.train("a", epochs=8, patience=8)
        self.assertLess(history[-1]["loss"], 0.9 * history[0]["loss"])

    def test_the_same_seed_gives_the_same_network(self):
        self.assertEqual([h["loss"] for h in self.train("a", epochs=2)], [h["loss"] for h in self.train("b", epochs=2)])
        self.assertNotEqual(self.train("c", epochs=2, seed=2)[-1]["loss"], self.train("d", epochs=2)[-1]["loss"])

    def test_the_workers_change_nothing(self):
        # Large photos, so that OpenCV uses threads if it may: a worker that then changed their number used to hang.
        for p in self.fit + self.held_out:
            path = self.root / "final" / p["image"]
            cv2.imwrite(str(path), cv2.resize(cv2.imread(str(path)), (2000, 1500)))
            p["cards"] = [(np.array(p["cards"][0]) * 5).tolist()]
        alone, helped = self.train("a", epochs=2), self.train("b", epochs=2, workers=2)
        self.assertEqual([h["loss"] for h in alone], [h["loss"] for h in helped])

    def test_an_interrupted_training_ends_like_a_whole_one(self):
        self.train("whole")
        self.train("cut", stop_after=1)
        self.train("cut", resume=True)
        for (k, a), b in zip(self.net("whole").items(), self.net("cut").values(), strict=True):
            self.assertTrue(torch.equal(a, b), k)

    def test_a_finished_training_is_not_overwritten(self):
        self.train("a", epochs=1)
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", epochs=1)
        self.assertIn("--resume", str(stopped.exception))

    def test_going_on_with_other_settings_or_photos_is_refused(self):
        self.train("a", stop_after=1)
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", resume=True, lr=1e-2)
        self.assertIn("lr", str(stopped.exception))
        self.fit.pop()
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", resume=True)
        self.assertIn("photos", str(stopped.exception))

    def test_going_on_after_the_labelled_corners_changed_is_refused(self):
        for photo in (self.fit[3], self.held_out[1]):
            with self.subTest(photo["image"]):
                self.train(photo["image"], stop_after=1)
                before = photo["cards"]
                photo["cards"] = [(np.array(before[0]) + [0.5, 0]).tolist()]
                with self.assertRaises(SystemExit) as stopped:
                    self.train(photo["image"], resume=True)
                self.assertIn("labelled corners", str(stopped.exception))
                self.assertIn(photo["image"], str(stopped.exception))
                photo["cards"] = before
                self.assertEqual(len(self.train(photo["image"], resume=True)), SETTINGS["epochs"])

    def test_going_on_without_knowing_the_labelled_corners_is_refused(self):
        self.train("a", stop_after=1)
        saved = torch.load(self.root / "a" / "last.pt", weights_only=True)
        saved.pop("labels")
        torch.save(saved, self.root / "a" / "last.pt")
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", resume=True)
        self.assertIn("labelled corners", str(stopped.exception))

    def test_a_damaged_file_starts_over_as_the_message_says(self):
        whole = [h["loss"] for h in self.train("a")]
        folder = self.root / "a"
        best = (folder / "best.pt").read_bytes()
        for name in ("best.pt", "last.pt"):
            # A best.pt in the place of last.pt has nothing to go on with.
            for content in (b"text", *([best] if name == "last.pt" else [])):
                with self.subTest(name, content=content[:4]):
                    (folder / name).write_bytes(content)
                    with self.assertRaises(SystemExit) as stopped:
                        self.train("a", resume=True)
                        tc.load(folder / "best.pt", "cpu")
                    self.assertIn(str(folder / name), str(stopped.exception))
                    self.assertIn(f"If {folder} is the folder of a training, delete or move it", str(stopped.exception))
                    shutil.rmtree(folder)
                    self.assertEqual([h["loss"] for h in self.train("a", resume=True)], whole)
                    tc.load(folder / "best.pt", "cpu")

    def test_weights_of_another_network_are_refused(self):
        def forget(key):
            return lambda settings: settings.pop(key)

        def change(key):
            return lambda settings: settings.update({key: "another"})

        for key in ("starting weights", "batch norm eps"):
            for name, spoil in ((f"no {key}", forget(key)), (f"another {key}", change(key))):
                with self.subTest(name):
                    self.train(name, stop_after=1)
                    for file in ("best.pt", "last.pt"):
                        saved = torch.load(self.root / name / file, weights_only=True)
                        spoil(saved["settings"])
                        torch.save(saved, self.root / name / file)
                    with self.assertRaises(SystemExit) as stopped:
                        tc.load(self.root / name / "best.pt", "cpu")
                    self.assertIn(key, str(stopped.exception))
                    self.assertIn("best.pt", str(stopped.exception))
                    with self.assertRaises(SystemExit) as stopped:
                        self.train(name, resume=True)
                    self.assertIn(key, str(stopped.exception))

    def test_stops_when_the_held_out_photos_get_no_better(self):
        # Without learning, no epoch beats the first.
        self.assertEqual(len(self.train("a", lr=0.0, epochs=9, patience=2)), 3)

    def test_a_damaged_photo_is_named_before_the_first_epoch(self):
        for workers, broken in ((0, self.fit[3]), (2, self.held_out[1])):
            path = self.root / "final" / broken["image"]
            whole = path.read_bytes()
            path.write_bytes(whole[: len(whole) // 2])
            with self.subTest(workers=workers), self.assertRaises(SystemExit) as stopped:
                self.train("a", workers=workers)
            self.assertIn(broken["image"], str(stopped.exception))
            self.assertIn("damaged", str(stopped.exception))
            self.assertFalse((self.root / "a" / "last.pt").exists())
            path.write_bytes(whole)

    def test_the_weights_say_which_photos_they_saw(self):
        self.train("a", epochs=1)
        _, saved = tc.load(self.root / "a" / "best.pt", "cpu")
        self.assertEqual(set(saved["photos"]["training"]), {p["image"] for p in self.fit})
        self.assertEqual(set(saved["photos"]["held out"]), {p["image"] for p in self.held_out})
        log = [json.loads(x) for x in (self.root / "a" / "log.jsonl").read_text(encoding="utf-8").splitlines()]
        self.assertEqual([x["epoch"] for x in log], [1])


class TheScript(unittest.TestCase):
    def test_trains_with_workers(self):
        """As it is run: a worker that isn't forked imports the script again, which it doesn't as a module of a test."""
        with tempfile.TemporaryDirectory() as folder:
            data, out = Path(folder, "data"), Path(folder, "Å ☃")
            for name in ("final", "labels"):
                (data / name).mkdir(parents=True)
            rng = np.random.default_rng(0)
            for i in range(12):
                name = f"{'ac'[i % 2]}_{1000 + i}"
                corners = drawn_photo(data / "final" / f"{name}.jpg", rng)
                card = {"id": "classic/traits/x", "face_up": True, "visible_fraction": 1.0, "corners": corners}
                label = {"image": f"{name}.jpg", "scene": name[0].upper(), "flash": False, "cards": [card]}
                label |= {"width": 400, "height": 300}
                (data / "labels" / f"{name}.json").write_text(json.dumps(label), encoding="utf-8")
            fit, held_out = tp.load(str(data), [], 0.1, SETTINGS["seed"])
            # The first epoch is trained here, since a new training of the script downloads its starting weights.
            with contextlib.redirect_stdout(io.StringIO()):
                tr.train(fit, held_out, SETTINGS, out, "cpu", 0, pretrained=False, stop_after=1)
            options = [f"--{k}={v}" for k, v in SETTINGS.items()]
            done = subprocess.run(
                [sys.executable, tr.__file__, "--data", data, "--out", out, "--resume", "--workers", "2", *options],
                env={**os.environ, "CUDA_VISIBLE_DEVICES": "", "PYTHONIOENCODING": "cp1252"},
                capture_output=True,
                encoding="utf-8",
            )
            self.assertEqual(done.returncode, 0, done.stderr)
            self.assertIn(f"in {out}", done.stdout)
            log = (out / "log.jsonl").read_text(encoding="utf-8").splitlines()
            self.assertEqual([json.loads(x)["epoch"] for x in log], [1, 2, 3])


if __name__ == "__main__":
    unittest.main()
