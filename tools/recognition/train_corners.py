"""Trains the corner detector of trained_corners.py on the synthetic photos, and never on the half that measures it.

training_photos.py picks the photos. After each epoch the detector is tried on the photos held out, and the epoch that
does best there is kept. Weights and log go to the output folder, which holds nothing for git.
"""

import argparse
import hashlib
import json
import math
import os
import sys
import time

import cv2
import numpy as np
import torch
from torch.utils.data import DataLoader, Dataset
from torchvision.transforms import v2

import corner_detection as cd
import folders
import photo_set as ps
import trained_corners as tc
import training_photos as tp
import zero_shot as zs

# How wide the card is in the first look, as a share of the view: 0.10 to 0.24 in scenes A and B, and a little beyond.
FIRST_WIDTH = (0.09, 0.26)
# How far the card may be from the middle of the first look, as a share of the view. In scenes A and B it is 0.06. It
# may not leave more than this share of its width either: then another card could be the one in the middle.
FIRST_OFF, FIRST_OFF_WIDTH = 0.06, 0.35
# How much a training close-up differs from tc.close_up, for first looks that are a little off: its side, and how far
# the card is from its middle, as a share of the view.
CLOSE_SIDE, CLOSE_OFF = (0.9, 1.2), 0.06
# A scene C photo has no main card. The held out ones are cut around one card, to a photo this many pixels wide.
HELD_OUT_SIDE = 1024
# The worst corner of a held out card counts at most this, as a share of its width, and so does a card not found.
WORST = 0.1
# How long to wait for a worker to load photos, in seconds.
WAIT = 300
COLORS = v2.ColorJitter(brightness=0.3, contrast=0.3, saturation=0.3, hue=0.05)


def first_look(corners, rng):
    """The center and side of a view that frames a card as scenes A and B frame their main card."""
    width = cd.card_width(corners)
    side = width / np.exp(rng.uniform(*np.log(FIRST_WIDTH)))
    off = min(FIRST_OFF * side, FIRST_OFF_WIDTH * width)
    return np.mean(corners, axis=0) + rng.uniform(-off, off, 2), side


def training_look(corners, rng):
    """A random first look or close-up, turned by any angle."""
    if rng.random() < 0.5:
        center, side = first_look(corners, rng)
    else:
        center, side = tc.close_up(corners)
        side *= rng.uniform(*CLOSE_SIDE)
        center = center + rng.uniform(-CLOSE_OFF, CLOSE_OFF, 2) * side
    return center, side, rng.uniform(0, 360)


class Views(Dataset):
    """One view of one card per photo, another one in each epoch. A view depends only on the seed, the epoch and the
    photo, so neither the workers nor an interruption change it."""

    def __init__(self, photos, size, seed, epoch):
        self.photos, self.size, self.seed, self.epoch = photos, size, seed, epoch

    def __len__(self):
        return len(self.photos)

    def __getitem__(self, i):
        rng = np.random.default_rng([self.seed, self.epoch, i])
        p = self.photos[i]
        corners = p["cards"][rng.integers(len(p["cards"]))]
        view, m = tc.look(ps.load_photo(p["data"], p), *training_look(corners, rng), self.size)
        torch.manual_seed(int(rng.integers(2**62)))
        return COLORS(tc.to_views(view[None])[0]), torch.from_numpy(tc.move(corners, m)).float()


class HeldOut(Dataset):
    """Whole photos with the corners of one card, the same in every epoch."""

    def __init__(self, photos, seed):
        self.photos, self.seed = photos, seed

    def __len__(self):
        return len(self.photos)

    def __getitem__(self, i):
        p = self.photos[i]
        photo = ps.load_photo(p["data"], p)
        if p["scene"] != "C":
            return photo, np.array(p["cards"][0])
        rng = np.random.default_rng([self.seed, i])
        corners = p["cards"][rng.integers(len(p["cards"]))]
        photo, m = tc.look(photo, *first_look(corners, rng), 0, HELD_OUT_SIDE)
        return photo, tc.move(corners, m)


class Damage(Dataset):
    """What is wrong with each photo, or None."""

    def __init__(self, photos):
        self.photos = photos

    def __len__(self):
        return len(self.photos)

    def __getitem__(self, i):
        try:
            ps.load_photo(self.photos[i]["data"], self.photos[i])
        except SystemExit as e:
            return str(e)


def as_is(sample):
    return sample


def held_out_report(net, loader, size, device):
    """How the detector does on the photos held out. The error is what decides when to stop: the mean of each card's
    worst corner, as a share of its width."""
    find = tc.detector(net.eval(), size, device)
    found, worst = [], []
    for photo, corners in loader:
        quad = find(photo)
        found.append(quad is not None and cd.iou(quad, corners) >= cd.FOUND_IOU)
        worst.append(cd.corner_errors(quad, corners).max() if found[-1] else np.inf)
    return {
        "error": round(float(np.minimum(worst, WORST).mean()), 5),
        "found": round(float(np.mean(found)), 4),
        "all corners within 2%, of all cards": round(float(np.mean(np.array(worst) <= 0.02)), 4),
    }


def learning_rate(step, steps, warm_up, highest):
    """Rises over the first steps, then falls to 0 along a cosine."""
    if step < warm_up:
        return highest * (step + 1) / warm_up
    return highest * (1 + math.cos(math.pi * (step - warm_up) / max(1, steps - warm_up))) / 2


def save(path, content):
    # A run stopped while saving leaves the previous file whole.
    torch.save(content, f"{path}.part")
    os.replace(f"{path}.part", path)


def digest(label):
    return hashlib.sha256(json.dumps(label).encode()).hexdigest()


def start(out, settings, photos, labels, resume, script=tc.SCRIPT):
    """The state saved in the output folder, or None for a new training. Refuses to mix two trainings. script: the
    command that trains."""
    last = f"{out}/last.pt"
    if not os.path.exists(last):
        return None
    if not resume:
        sys.exit(f"{out} has a training already: go on with it with --resume, or give another --out")
    state = tc.read_saved(last, script, ("optimizer", "history"))
    if other := [k for k in settings if state["settings"].get(k) != settings[k]]:
        sys.exit(f"{out} was trained without the same {', '.join(other)}: {state['settings']}")
    if state["photos"] != photos:
        sys.exit(f"{out} was trained on other photos")
    if "labels" not in state:
        tc.refuse_saved(last, "doesn't say which labelled corners it was trained on", script)
    if other := [i for i, digest in labels.items() if state["labels"].get(i) != digest]:
        sys.exit(f"{out} was trained on other labelled corners in {len(other)} photos, such as {other[0]}")
    return state


def train(fit, held_out, settings, out, device, workers, resume=False, pretrained=True, stop_after=None):
    """Trains until the last epoch, or until the held out photos have got no better for a number of epochs
    (patience). Returns one row per epoch. stop_after ends the run after that epoch, as an interruption would."""
    os.makedirs(out, exist_ok=True)
    settings = {**settings, **tc.NETWORK}
    sides = {"training": fit, "held out": held_out}
    photos = {side: {p["image"]: p["sha256"] for p in side_photos} for side, side_photos in sides.items()}
    labels = {p["image"]: digest(p["cards"]) for p in fit + held_out}
    state = start(out, settings, photos, labels, resume)
    seed, size, batch = settings["seed"], settings["size"], settings["batch"]
    torch.manual_seed(seed)
    net = tc.CornerNet(pretrained and state is None).to(device)
    optimizer = torch.optim.AdamW(net.parameters(), lr=settings["lr"])
    history = []
    if state:
        net.load_state_dict(state["net"])
        optimizer.load_state_dict(state["optimizer"])
        history = state["history"]
    # One thread per worker. Set here, since a worker that sets it hangs forever if OpenCV used threads before the fork.
    # The time limit ends a run whose workers hang for another reason.
    cv2.setNumThreads(0)
    options = {"num_workers": workers, "timeout": WAIT if workers else 0}
    # In the middle of the training, a photo that can't be read would end it with the error of a worker.
    if bad := [d for d in DataLoader(Damage(fit + held_out), batch_size=None, collate_fn=as_is, **options) if d]:
        sys.exit("\n".join(bad))
    held_out_photos = DataLoader(HeldOut(held_out, seed), batch_size=None, collate_fn=as_is, **options)
    per_epoch = -(-len(fit) // batch)
    steps = per_epoch * settings["epochs"]

    def best():
        return min(history, key=lambda h: h["error"])["epoch"] if history else 0

    for epoch in range(len(history) + 1, settings["epochs"] + 1):
        if len(history) - best() >= settings["patience"] or (stop_after and epoch > stop_after):
            break
        t0 = time.perf_counter()
        order = np.random.default_rng([seed, epoch]).permutation(len(fit)).tolist()
        views = DataLoader(
            Views(fit, size, seed, epoch), batch_size=batch, sampler=order, pin_memory=device == "cuda", **options
        )
        net.train()
        total = 0.0
        for i, (x, corners) in enumerate(views):
            step = (epoch - 1) * per_epoch + i
            for group in optimizer.param_groups:
                group["lr"] = learning_rate(step, steps, per_epoch, settings["lr"])
            with torch.autocast(device, dtype=torch.bfloat16, enabled=device == "cuda"):
                scores = net(x.to(device, non_blocking=True))
            loss = tc.loss(scores, corners.to(device))
            if not torch.isfinite(loss):
                sys.exit(f"the loss is {loss.item()} in epoch {epoch}: {out}/last.pt still has the epoch before")
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
            total += loss.item() * len(x)
        trained = time.perf_counter() - t0
        row = {"epoch": epoch, "loss": round(total / len(fit), 5)}
        row |= held_out_report(net, held_out_photos, size, device)
        row |= {"seconds training": round(trained, 1), "seconds": round(time.perf_counter() - t0, 1)}
        history.append(row)
        print(row, flush=True)
        weights = {"net": net.state_dict(), "epoch": epoch, "settings": settings, "photos": photos, "labels": labels}
        if best() == epoch:
            save(f"{out}/best.pt", weights)
        save(f"{out}/last.pt", {**weights, "optimizer": optimizer.state_dict(), "history": history})
        with open(f"{out}/log.jsonl", "w") as f:
            f.writelines(json.dumps(h) + "\n" for h in history)
    print(f"best epoch: {best()} of {len(history)}, in {out}/best.pt")
    return history


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument(
        "--data",
        default=os.path.join(zs.ROOT, "tools", "synth", "out"),
        help="tools/synth's output folder, with the photos that measure: only the tuning half and scene C are used",
    )
    ap.add_argument("--extra", nargs="*", default=[], help="more folders like it, whose photos are only for training")
    ap.add_argument("--out", help="where the weights and the log go")
    ap.add_argument("--resume", action="store_true", help="go on with the training in --out")
    ap.add_argument("--seed", type=int, default=338)
    ap.add_argument("--epochs", type=int, default=60)
    ap.add_argument("--patience", type=int, default=15, help="stop after this many epochs without a better one")
    ap.add_argument("--batch", type=int, default=16)
    ap.add_argument("--lr", type=float, default=1e-3, help="the highest learning rate")
    ap.add_argument("--size", type=int, default=tc.SIZE, help="side of the view, in pixels: a multiple of 32")
    ap.add_argument("--held-out", type=float, default=0.1, help="share of the photos that decides when to stop")
    ap.add_argument("--workers", type=int, default=6, help="processes that load photos")
    ap.add_argument("--photos", type=int, help="take only this many photos to train on, for a quick try")
    a = ap.parse_args()
    if a.size % 32:
        ap.error("--size must be a multiple of 32")
    a.out = folders.of_training("train_corners", a.out)
    return a


def main():
    a = arguments()
    # The matrix products of CUDA repeat only with this set before the first one.
    os.environ.setdefault("CUBLAS_WORKSPACE_CONFIG", ":4096:8")
    torch.use_deterministic_algorithms(True, warn_only=True)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    fit, held_out = tp.load(a.data, a.extra, a.held_out, a.seed)
    if a.photos:
        pick = np.random.default_rng(a.seed).permutation
        fit = [fit[i] for i in pick(len(fit))[: a.photos]]
        held_out = [held_out[i] for i in pick(len(held_out))[: max(1, a.photos // 5)]]
    print(f"{len(fit)} photos to train on, {len(held_out)} held out, none of the check half, on {device}")
    settings = {k: getattr(a, k) for k in ("seed", "epochs", "patience", "batch", "lr", "size")}
    train(fit, held_out, settings, a.out, device, a.workers, a.resume)


if __name__ == "__main__":
    main()
