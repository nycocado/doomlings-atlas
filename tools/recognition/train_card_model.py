"""Trains the image model of the app: whole cards, bad photos and the strips of covered cards (#464).

Two stages. The first is the training of trained_recognition.py for the small model, with half of the photos spoiled
(bad_photos.py). The second goes on from it with whole cards and strips together (covered_cards.py), each compared with
the same part of the card images. Both run with every set and then without each group of sets (recognition_photos.py). A
run that was stopped goes on where it was, and what is finished is skipped. bad_and_covered.py measures the result.
"""

import argparse
import functools
import hashlib
import os
import time

import numpy as np
import torch
from torch.utils.data import Dataset

import covered_cards as cc
import folders
import name_reading as nr
import recognition_photos as rp
import system
import train_recognition as tr
import trained_recognition as trec
import zero_shot as zs

SCRIPT = "train_card_model.py"
SETUP = "step1"
# The folders of the two stages. The weights of the second are the model.
FIRST, SECOND = "bad-photos", "with-strips"
# The share of the photos that is spoiled in each stage.
SPOILED = {FIRST: 0.5, SECOND: 0.4}
# What a photo of a trait teaches in the second stage: how often each end, and at each end, each height. The other cards
# never lie in a pile, so they always teach whole.
ENDS = {cc.WHOLE: 0.4, cc.BOTTOM: 0.34, cc.TOP: 0.26}
HOW_OFTEN = dict(zip(cc.HEIGHTS, (0.2, 0.3, 0.2, 0.17, 0.13)))
PARTS = {cc.WHOLE: ENDS[cc.WHOLE]} | {(end, height): ENDS[end] * HOW_OFTEN[height] for end, height in cc.STRIPS}
# The strips that show the least, reported by themselves.
SHORT = cc.HEIGHTS[-2:]
# How much a strip that teaches may differ from its height, as a share of the card's.
OFF = 0.02
# How often the edge of the next card shows in a strip, and up to how much of the strip it hides.
EDGE, HIDDEN = 0.6, 0.14
# The card images a part of a batch is compared with, besides its own: the most alike of each card, and some at random.
# The most alike go first, and all of them together are at most MOST, so that it fits in 8 GB.
ALIKE, RANDOM, MOST = 6, 24, 80


def strip_of(crop, part, rng):
    """A strip of a crop as a pile may leave it: a little taller or shorter, now and then with the edge of the next card
    over its hidden side."""
    end, height = part
    height += rng.uniform(-OFF, OFF)
    strip = zs.crop(crop, cc.box((end, height))).copy()
    if rng.random() < EDGE:
        rows = int(rng.uniform(0, HIDDEN) * len(strip))
        color = rng.integers(0, 256, 3)
        if end == cc.BOTTOM:
            strip[:rows] = color
        else:
            strip[len(strip) - rows :] = color
    return zs.to_size(strip, zs.input_size(cc.box(part)))


class Pieces(Dataset):
    """What each photo teaches in the second stage: its whole card or a strip of it, another one in each epoch. It
    depends only on the seed, the epoch and the photo. chosen: the photo and the part of each piece, or None to draw the
    part of each photo."""

    def __init__(self, photos, kinds, share, seed, epoch, chosen=None):
        self.photos, self.kinds, self.share, self.seed, self.epoch = photos, kinds, share, seed, epoch
        self.chosen = chosen

    def __len__(self):
        return len(self.photos if self.chosen is None else self.chosen)

    def __getitem__(self, n):
        # Never 0 at the end: numpy takes [1, 2, 3] and [1, 2, 3, 0] for the same seed.
        rng = np.random.default_rng([self.seed, self.epoch, n, 1])
        parts = list(PARTS)
        if self.chosen is not None:
            i, part = self.chosen[n]
        elif self.kinds[self.photos[n]["id"]] == "trait":
            i, part = n, parts[rng.choice(len(parts), p=list(PARTS.values()))]
        else:
            i, part = n, cc.WHOLE
        crop = tr.changed_crop(self.photos[i], self.share, rng)
        image = zs.to_tensor(crop) if part == cc.WHOLE else strip_of(crop, part, rng)
        return i, part, image.numpy()


def held_out_pieces(photos, kinds):
    """Each photo held out whole, and a strip of each end of the traits, one height after the other."""
    chosen = []
    for i, p in enumerate(photos):
        height = cc.HEIGHTS[i % len(cc.HEIGHTS)]
        strips = [(end, height) for end in (cc.BOTTOM, cc.TOP)] if kinds[p["id"]] == "trait" else []
        chosen += [(i, part) for part in (cc.WHOLE, *strips)]
    return chosen


def end_of(part):
    return part if part == cc.WHOLE else part[0]


def held_out_report(found):
    """found: per part, the loss of each piece and whether the right card was first. The loss that decides when to stop
    is the mean of whole cards, bottoms and tops, so that each counts the same."""

    def of(value, parts):
        return [x for part in parts if part in found for x in found[part][value]]

    groups = {end: [p for p in PARTS if end_of(p) == end] for end in ENDS}
    losses = [np.mean(x) for parts in groups.values() if (x := of("loss", parts))]
    groups["short strips"] = [(end, height) for end, height in cc.STRIPS if height in SHORT]
    right = {f"held out top-1, {k}": of("right", parts) for k, parts in groups.items()}
    return {
        "held out loss": round(float(np.mean(losses)), 5),
        **{k: round(float(np.mean(x)), 4) for k, x in right.items() if x},
    }


class CardsAndStrips:
    """The lesson of the second stage. The loss of #339 compares with remembered card images. With strips it falls while
    the model only moves away from what is remembered, without learning to tell the strips apart. So here every card
    image in the loss is embedded anew: the batch's own cards, the most alike of each and some at random.

    art: per part, each card image, ready for the model."""

    def __init__(self, run, fit, held_out, cards, art, boxes, settings, device):
        self.run, self.fit, self.art, self.settings, self.device = run, fit, art, settings, device
        self.pool = nr.IMAGE_SETUPS[settings["setup"]][1]
        self.ids = list(cards)
        self.kinds = {i: c["type"] for i, c in cards.items()}
        self.column = {i: c for c, i in enumerate(self.ids)}
        chosen = held_out_pieces(held_out, self.kinds)
        # Epoch 0 teaches nothing, so no piece that teaches has the same draw.
        pieces = Pieces(held_out, self.kinds, settings["spoiled"], settings["seed"], 0, chosen)
        self.held_out = self.by_part(held_out, (pieces[n] for n in range(len(pieces))))

    def by_part(self, photos, pieces):
        """Per part, the images of its pieces and the columns of their cards."""
        found = {}
        for i, part, x in pieces:
            images, true = found.setdefault(part, ([], []))
            images.append(torch.from_numpy(x))
            true.append(self.column[photos[i]["id"]])
        return found

    def summaries(self, images):
        with tr.precision(self.device):
            e = zs.embed(self.run, images, self.device, 64)
        return zs.summaries(e, [self.pool])[self.pool]

    def try_out(self):
        """The report on the photos held out. It also finds the most alike of each card, as the model sees them now."""
        self.alike, found = {}, {}
        for part, art in self.art.items():
            cards = self.summaries(art[i].float() for i in self.ids)
            sims = (cards @ cards.T).fill_diagonal_(-torch.inf)
            self.alike[part] = sims.topk(min(ALIKE, len(self.ids) - 1)).indices.numpy()
            if part in self.held_out:
                images, true = self.held_out[part]
                sims, at = self.summaries(images) @ cards.T, torch.tensor(true)
                logs = (sims / self.settings["temperature"]).log_softmax(1)
                found[part] = {
                    "loss": (-logs[torch.arange(len(at)), at]).tolist(),
                    "right": (sims.argmax(1) == at).tolist(),
                }
        return held_out_report(found)

    def samples(self, epoch):
        self.draw = np.random.default_rng([self.settings["seed"], epoch, 1])
        return Pieces(self.fit, self.kinds, self.settings["spoiled"], self.settings["seed"], epoch)

    def compared(self, part, true):
        """The columns of the card images that these pieces are compared with, their own first."""
        own = list(dict.fromkeys(true))
        alike = self.alike[part][own].ravel().tolist()
        others = dict.fromkeys(alike + self.draw.permutation(len(self.ids))[:RANDOM].tolist())
        return own + [i for i in others if i not in own][:MOST]

    def cost(self, samples):
        pieces = self.by_part(self.fit, samples)
        cost = 0
        # In the order of PARTS, whatever the order of the batch.
        for part in (p for p in PARTS if p in pieces):
            images, true = pieces[part]
            columns = self.compared(part, true)
            shown = [self.art[part][self.ids[i]].float() for i in columns]
            with tr.precision(self.device):
                e = tr.embed(self.run, images + shown, self.pool, self.device)
            at = torch.tensor([columns.index(i) for i in true], device=self.device)
            mean = tr.cross_entropy(e[: len(images)], e[len(images) :], at, self.settings["temperature"])
            cost = cost + mean * len(images) / len(samples)
        return cost


def images_by_part(cards):
    """Every part of every card image, the strips in 16 bits to take half of the memory."""
    art = {part: {} for part in PARTS}
    for i, c in cards.items():
        image = zs.card_art(c)
        for part in PARTS:
            x = zs.to_tensor(image, cc.box(part))
            art[part][i] = x if part == cc.WHOLE else x.half()
    return art


def weights_of(out, left_out, stage=SECOND):
    return trec.training_folder(out, stage, left_out) / "best.pt"


def recipe(stage):
    """The settings that tell the weights of the two stages from the ones of #339."""
    return {"spoiled": SPOILED[stage], "strips": list(cc.HEIGHTS) if stage == SECOND else None}


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data",
        default=os.path.join(zs.ROOT, "tools", "synth", "out"),
        help="tools/synth's output folder, with the photos that measure: none of them teaches",
    )
    ap.add_argument("--extra", nargs="+", required=True, help="folders like it, whose photos are only for training")
    ap.add_argument("--out", help="where the weights and the logs go")
    ap.add_argument("--seed", type=int, default=339)
    ap.add_argument("--epochs", type=int, default=30, help="of the first stage")
    ap.add_argument("--strip-epochs", type=int, default=24, help="of the second stage")
    ap.add_argument("--patience", type=int, default=6, help="stop after this many epochs without a better one")
    ap.add_argument("--batch", type=int, default=32, help="photos per step")
    ap.add_argument("--lr", type=float, default=5e-5, help="the highest learning rate")
    ap.add_argument("--held-out", type=float, default=0.1, help="share of the photos that decides when to stop")
    ap.add_argument("--workers", type=int, default=3, help="processes that load photos")
    ap.add_argument("--photos", type=int, help="take only this many photos to train on, for a quick try")
    a = ap.parse_args()
    a.out = folders.of_training("train_card_model", a.out)
    return a


def main():
    a = arguments()
    # The matrix products of CUDA repeat only with this set before the first one.
    os.environ.setdefault("CUBLAS_WORKSPACE_CONFIG", ":4096:8")
    torch.use_deterministic_algorithms(True)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    started = time.perf_counter()

    def step(what):
        print(f"[{(time.perf_counter() - started) / 60:.1f} min] {what}", flush=True)

    cards = zs.load_cards()
    fit, held_out = rp.load(a.data, a.extra, a.held_out, a.seed)
    if a.photos:
        fit, held_out = trec.some_photos(fit, held_out, a.photos, a.seed)
    step(f"{len(fit)} photos to train on, {len(held_out)} held out, none of the measured ones, on {device}")
    trec.refuse_damaged([*fit, *held_out], cards, a.workers)
    rp.refuse_same_drawing(cards, lambda i: zs.card_art(cards[i]))
    step("every photo and card image can be read")

    hashes, art = trec.image_hashes(cards), images_by_part(cards)
    untrained = functools.partial(zs.load_dinov2, nr.IMAGE_SETUPS[SETUP][0], device)
    settings = {k: getattr(a, k) for k in ("seed", "patience", "batch", "lr")}
    settings |= {"blocks": trec.BLOCKS, "temperature": trec.TEMPERATURE, "noise": rp.NOISE}

    def train(stage, left_out, make, images, lesson, **more):
        out = trec.training_folder(a.out, stage, left_out)
        print(f"training {out.name}", flush=True)
        which = {**settings, **trec.which_training(SETUP, left_out), **recipe(stage), **more}
        tr.train(
            make,
            fit,
            held_out,
            cards,
            images,
            hashes,
            None,
            which,
            out,
            device,
            a.workers,
            lesson=lesson,
            script=SCRIPT,
        )
        torch.cuda.empty_cache()
        step(f"{out.name} is trained")

    for left_out in (None, *rp.GROUPS):
        train(FIRST, left_out, untrained, art[cc.WHOLE], tr.WholeCards, epochs=a.epochs)
        start = weights_of(a.out, left_out, FIRST)
        came_from = hashlib.sha256(start.read_bytes()).hexdigest()
        make = functools.partial(tr.load, start, untrained, SCRIPT)
        train(SECOND, left_out, make, art, CardsAndStrips, epochs=a.strip_epochs, **{"goes on from": came_from})
    step("done")


if __name__ == "__main__":
    system.say_in_utf8()
    main()
