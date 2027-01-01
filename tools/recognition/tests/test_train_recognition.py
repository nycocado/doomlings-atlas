import contextlib
import io
import json
import shutil
import sys
import tempfile
import types
import unittest
from pathlib import Path
from unittest import mock

import cv2
import numpy as np
import torch
from torch import nn

sys.path.insert(0, str(Path(__file__).parent.parent))

import recognition_photos as rp  # noqa: E402
import train_recognition as tr  # noqa: E402
import zero_shot as zs  # noqa: E402

SETTINGS = {
    "setup": "step1",
    "left out": None,
    "seed": 1,
    "epochs": 3,
    "patience": 3,
    "batch": 4,
    "lr": 1e-2,
    "blocks": 1,
    "temperature": 0.05,
}
SETS = ("classic", "classic", "overlush", "overlush", "imaginary-ends", "imaginary-ends")


class Tiny(nn.Module):
    """Shaped like a DINOv2: patches, blocks and a last norm."""

    def __init__(self):
        super().__init__()
        self.embeddings = nn.Conv2d(3, 32, 28, 28)
        self.places = nn.Parameter(torch.randn(88, 32))
        self.encoder = nn.Module()
        self.encoder.layer = nn.ModuleList([nn.Sequential(nn.Linear(32, 32), nn.GELU()) for _ in range(2)])
        self.layernorm = nn.LayerNorm(32)

    def forward(self, pixel_values):
        x = self.embeddings(pixel_values).flatten(2).transpose(1, 2)
        x = x * self.places[: x.shape[1]]
        for layer in self.encoder.layer:
            x = x + layer(x)
        x = self.layernorm(torch.cat([x.mean(1, keepdim=True), x], 1))
        return types.SimpleNamespace(last_hidden_state=x, pooler_output=x[:, 0])


def tiny():
    torch.manual_seed(0)
    return Tiny().eval()


class Loss(unittest.TestCase):
    def test_a_worked_case(self):
        # The crop is at cosine 1 of its card and 0 of the other: -log(e / (e + 1)) at temperature 1.
        crops, cards = torch.tensor([[1.0, 0.0]]), torch.tensor([[1.0, 0.0], [0.0, 1.0]])
        found = tr.loss(crops, cards[:1], torch.tensor([0]), cards, torch.tensor([0]), 1.0)
        self.assertAlmostEqual(found.item(), 0.31326, places=4)

    def test_the_fresh_card_images_replace_the_remembered_ones(self):
        crops = torch.tensor([[1.0, 0.0]])
        old = torch.tensor([[0.0, 1.0], [0.0, 1.0]])
        found = tr.loss(crops, torch.tensor([[1.0, 0.0]]), torch.tensor([1]), old, torch.tensor([1]), 1.0)
        self.assertAlmostEqual(found.item(), 0.31326, places=4)

    def test_every_other_card_pushes_and_both_sides_learn(self):
        crops = torch.tensor([[0.8, 0.6]], requires_grad=True)
        fresh = torch.tensor([[1.0, 0.0]], requires_grad=True)
        tr.loss(crops, fresh, torch.tensor([0]), torch.eye(2), torch.tensor([0]), 0.1).backward()
        self.assertGreater(crops.grad[0, 1].item(), 0)
        self.assertLess(fresh.grad[0, 0].item(), 0)


class Drawn(unittest.TestCase):
    """Photos of drawn cards, and a small model that learns them."""

    lesson, script = tr.WholeCards, tr.SCRIPT

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        (self.root / "final").mkdir()
        rng = np.random.default_rng(0)
        self.cards, self.images, self.art, photos = {}, {}, {}, []
        # Cards that look alike, so that there is something to learn.
        shared = rng.integers(0, 255, (4, 3, 3))
        for i, s in enumerate(SETS):
            card_id = f"{s}/traits/{i}"
            self.cards[card_id] = {"id": card_id, "set": s, "type": "trait", "name": str(i)}
            own = (0.75 * shared + 0.25 * rng.integers(0, 255, (4, 3, 3))).astype(np.uint8)
            image = self.images[card_id] = cv2.resize(own, (zs.ART_W, zs.ART_H))
            self.art[card_id] = zs.to_tensor(image)
            for k in range(2):
                photo = np.full((400, 300, 3), 90, np.uint8)
                x, y = rng.integers(20, 120, 2)
                photo[y : y + 210, x : x + 150] = cv2.resize(image, (150, 210))
                name = f"a_{1000 + 10 * k + i}.jpg"
                cv2.imwrite(str(self.root / "final" / name), photo[..., ::-1])
                corners = [[x, y], [x + 150, y], [x + 150, y + 210], [x, y + 210]]
                photos.append(
                    {
                        "image": name,
                        "scene": "A",
                        "data": str(self.root),
                        "sha256": name,
                        "id": card_id,
                        "corners": np.float32(corners).tolist(),
                        "cards": [card_id],
                    }
                )
        self.fit, self.held_out = photos[:10], photos[10:]
        self.made = 0

    def make(self):
        self.made += 1
        return tiny()

    def train(self, out, stop_after=None, workers=0, **changed):
        settings = {**SETTINGS, **{k.replace("_", " "): v for k, v in changed.items()}}
        with contextlib.redirect_stdout(io.StringIO()):
            return tr.train(
                self.make,
                self.fit,
                self.held_out,
                self.cards,
                self.art,
                {i: i for i in self.cards},
                None,
                settings,
                self.root / out,
                "cpu",
                workers,
                stop_after,
                self.lesson,
                self.script,
            )

    def saved(self, out, name="last.pt"):
        return torch.load(self.root / out / name, weights_only=True)

    def losses(self, history):
        return [h["loss"] for h in history[1:]]


class Training(Drawn):
    def test_the_loss_goes_down(self):
        # Without the random colors, too strong for such a small model.
        with mock.patch.object(tr.tc, "COLORS", lambda x: x):
            history = self.train("a", epochs=20, patience=20)
        self.assertLess(history[-1]["loss"], 0.5 * history[1]["loss"])
        self.assertLess(history[-1]["held out loss"], 0.8 * history[0]["held out loss"])

    def test_the_same_seed_gives_the_same_network(self):
        first = self.losses(self.train("a"))
        self.assertEqual(first, self.losses(self.train("b")))
        self.assertNotEqual(first, self.losses(self.train("c", seed=2)))

    def test_the_workers_change_nothing(self):
        self.assertEqual(self.losses(self.train("a", epochs=2)), self.losses(self.train("b", epochs=2, workers=2)))

    def test_an_interrupted_training_ends_like_a_whole_one(self):
        self.train("whole")
        self.train("cut", stop_after=1)
        self.train("cut")
        whole, cut = self.saved("whole")["net"], self.saved("cut")["net"]
        self.assertEqual(whole.keys(), cut.keys())
        for k, a in whole.items():
            self.assertTrue(torch.equal(a, cut[k]), k)

    def test_a_finished_training_is_skipped(self):
        first = self.train("a")
        made = self.made
        self.assertEqual(self.train("a"), first)
        self.assertEqual(self.made, made)

    def test_other_settings_are_refused(self):
        self.train("a", stop_after=1)
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", lr=1e-3)
        self.assertIn("lr", str(stopped.exception))

    def test_other_labels_of_the_same_photos_are_refused(self):
        self.train("a", stop_after=1)
        photo = self.fit[0]
        moved = np.add(photo["corners"], 1).tolist()
        for key, value in (("corners", moved), ("id", self.fit[2]["id"])):
            self.fit[0] = {**photo, key: value}
            with self.subTest(key), self.assertRaises(SystemExit) as stopped:
                self.train("a")
            self.assertIn("labelled corners", str(stopped.exception))
        self.fit[0] = photo
        self.train("a")

    def test_stops_when_the_held_out_photos_get_no_better(self):
        self.assertEqual([h["epoch"] for h in self.train("a", lr=0.0, epochs=9, patience=2)], [0, 1, 2, 3])

    def test_only_the_last_blocks_and_the_norm_learn(self):
        self.train("a", epochs=1)
        self.assertEqual({k.rpartition(".")[0] for k in self.saved("a")["net"]}, {"encoder.layer.1.0", "layernorm"})

    def test_the_saved_weights_give_the_trained_model(self):
        self.train("a", epochs=1)
        model = tr.load(self.root / "a" / "best.pt", tiny)
        self.assertTrue(torch.equal(model.layernorm.weight, self.saved("a", "best.pt")["net"]["layernorm.weight"]))

    def test_a_damaged_or_foreign_weights_file_is_named(self):
        self.train("a", epochs=1)
        path = self.root / "a" / "best.pt"
        whole = path.read_bytes()
        cut = [whole[:kept] for kept in (len(whole) // 2, 100, 0)]
        torch.save({"only": "values"}, path)
        for content in (*cut, b"no weights at all", path.read_bytes()):
            path.write_bytes(content)
            with self.subTest(content[:20]), self.assertRaises(SystemExit) as stopped:
                tr.load(path, tiny)
            self.assertIn(str(path), str(stopped.exception))
            self.assertIn("delete or move it and run trained_recognition.py again", str(stopped.exception))

    def test_a_damaged_file_starts_over_as_the_message_says(self):
        whole = self.losses(self.train("a"))
        folder = self.root / "a"
        for name in ("best.pt", "last.pt"):
            with self.subTest(name):
                (folder / name).write_bytes(b"text")
                with self.assertRaises(SystemExit) as stopped:
                    self.train("a")
                    tr.load(folder / "best.pt", tiny)
                self.assertIn(str(folder / name), str(stopped.exception))
                self.assertIn(f"If {folder} is the folder of a training, delete or move it", str(stopped.exception))
                shutil.rmtree(folder)
                self.assertEqual(self.losses(self.train("a")), whole)
                tr.load(folder / "best.pt", tiny)

    def test_a_group_left_out_teaches_nothing(self):
        self.train("a", epochs=1, left_out="group 2")
        photos = self.saved("a", "best.pt")["photos"]
        shown = {i for side in ("training", "held out") for p in photos[side].values() for i in p["cards"]}
        self.assertEqual(shown, {i for i in self.cards if "overlush" not in i})
        self.assertEqual(set(photos["card images"]), shown)
        self.assertEqual(rp.left_out_cards(self.cards, "group 2") & shown, set())
        log = [json.loads(x) for x in (self.root / "a" / "log.jsonl").read_text(encoding="utf-8").splitlines()]
        self.assertEqual([x["epoch"] for x in log], [0, 1])

    def test_spoiled_photos_teach_something_else(self):
        plain, spoiled = self.losses(self.train("a", epochs=1)), self.losses(self.train("b", epochs=1, spoiled=1.0))
        self.assertNotEqual(plain, spoiled)
        self.assertEqual(plain, self.losses(self.train("c", epochs=1, spoiled=None)))

    def test_every_other_photo_held_out_is_spoiled_with_the_ones_that_teach(self):
        plain, spoiled = (tr.held_out_crops(self.held_out + self.fit[:1], share, 1) for share in (None, 0.5))
        self.assertEqual([(a == b).all() for a, b in zip(plain, spoiled)], [True, False, True])

    def test_leaving_no_photo_is_refused(self):
        self.held_out = [p for p in self.held_out if "imaginary" in p["id"]]
        with self.assertRaises(SystemExit) as stopped:
            self.train("a", left_out="group 3")
        self.assertIn("held out", str(stopped.exception))


if __name__ == "__main__":
    unittest.main()
