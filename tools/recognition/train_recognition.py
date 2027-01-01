"""Trains DINOv2 to place a photo of a card close to that card's image, with or without a group of sets.

recognition_photos.py picks what may teach. Only the last blocks learn. After each epoch the model is tried on the
photos held out, and the epoch that does best there is kept. What one epoch teaches is a lesson: here, whole cards.
trained_recognition.py runs the trainings of #339 and measures them, and train_card_model.py the ones of the app's model.
"""

import json
import sys
import time

import numpy as np
import torch
from torch.utils.data import DataLoader, Dataset

import bad_photos as bp
import name_reading as nr
import photo_set as ps
import recognition_photos as rp
import system
import train_corners as tc
import trained_corners
import zero_shot as zs

# The command that runs the trainings.
SCRIPT = "trained_recognition.py"


def changed_crop(photo, share, rng):
    """The straightened main card of a photo that teaches, with its corners moved a little and other colors, and
    spoiled in this share of the draws."""
    crop = rp.teaching_crop(ps.load_photo(photo["data"], photo), photo["corners"], rng)
    # Without a share, no number is drawn, or the trainings of #339 would come out different.
    if share and rng.random() < share:
        crop = bp.spoiled(crop, rng)
    torch.manual_seed(int(rng.integers(2**62)))
    return tc.COLORS(torch.from_numpy(crop).permute(2, 0, 1)).permute(1, 2, 0).numpy()


class Crops(Dataset):
    """The straightened main card of each photo, another way in each epoch. A crop depends only on the seed, the epoch
    and the photo, so neither the workers nor an interruption change it."""

    def __init__(self, photos, boxes, share, seed, epoch):
        self.photos, self.boxes, self.share, self.seed, self.epoch = photos, boxes, share, seed, epoch

    def __len__(self):
        return len(self.photos)

    def __getitem__(self, i):
        crop = changed_crop(self.photos[i], self.share, np.random.default_rng([self.seed, self.epoch, i]))
        # As an array: each tensor a worker sends keeps a file open.
        return i, zs.to_tensor(crop, self.boxes[self.photos[i]["id"]]).numpy()


def held_out_crops(photos, share, seed):
    """The photos held out, the same in every epoch. If the training spoils photos, every other one is spoiled."""
    crops = [rp.teaching_crop(ps.load_photo(p["data"], p), p["corners"]) for p in photos]
    if share:
        # Epoch 0 teaches nothing, so no crop that teaches has the same draw.
        crops[1::2] = [bp.spoiled(c, np.random.default_rng([seed, 0, i])) for i, c in enumerate(crops[1::2])]
    return crops


def cross_entropy(crops, images, true, temperature):
    logs = (crops @ images.T / temperature).log_softmax(1)
    # Not torch's cross_entropy, whose NLLLoss is listed as an operation that doesn't repeat on the GPU.
    return -(torch.nn.functional.one_hot(true, len(images)) * logs).sum(1).mean()


def loss(crops, fresh, at, remembered, true, temperature):
    """Cross-entropy of each crop over every card image that teaches, by cosine similarity. The images of the batch's
    own cards are embedded anew (fresh, in the columns at) and learn too. The rest are remembered from the last time
    they were embedded, so every other card pushes, the most alike the most, whatever the size of the batch."""
    return cross_entropy(crops, remembered.index_copy(0, at, fresh), true, temperature)


def embed(run, images, pool, device):
    """The chosen summary of images of several sizes, in their order."""
    by_size = {}
    for i, x in enumerate(images):
        by_size.setdefault(x.shape, []).append(i)
    found = [zs.summaries(run(torch.stack([images[i] for i in some]).to(device)), [pool]) for some in by_size.values()]
    order = torch.tensor([i for some in by_size.values() for i in some]).argsort()
    return torch.cat([f[pool].float() for f in found]).index_select(0, order.to(device))


def only_last_blocks_learn(model, blocks):
    model.requires_grad_(False)
    for part in (*model.encoder.layer[-blocks:], model.layernorm):
        part.requires_grad_(True)
    return {k: p for k, p in model.named_parameters() if p.requires_grad}


def read_weights(path, script=SCRIPT):
    return trained_corners.read_saved(path, script)


def load(path, make, script=SCRIPT):
    """The trained model of a weights file, which has only what learned: make gives the untrained one."""
    saved = read_weights(path, script)
    model = make()
    put(only_last_blocks_learn(model, saved["settings"]["blocks"]), saved["net"])
    return model.requires_grad_(False)


def put(parameters, values):
    if parameters.keys() != values.keys():
        sys.exit(f"not the weights of this model: {sorted(parameters.keys() ^ values.keys())}")
    with torch.no_grad():
        for k, p in parameters.items():
            p.copy_(values[k])


def gallery(run, art, ids, kinds, boxes, pool, device, batch):
    """The card images that teach, in the groups of zero_shot.gallery_embeddings."""
    groups = []
    for card_type, box in (boxes or {None: None}).items():
        if cols := [i for i, k in enumerate(ids) if card_type in (None, kinds[k])]:
            e = zs.embed(run, (art[ids[i]] for i in cols), device, batch)
            groups.append((cols, box, zs.summaries(e, [pool])))
    return groups


def held_out_report(run, crops, true, groups, pool, device, batch, temperature):
    """How the model does on the photos held out, matched as the measurement does. The loss decides when to stop."""
    sims = torch.cat([zs.crop_similarities(run, c, groups, device, batch, [pool])[pool] for c in zs.batched(crops, 64)])
    order = sims.argsort(dim=1, descending=True)
    hits = order == true[:, None]
    logs = (sims / temperature).log_softmax(1)
    return {
        "held out loss": round(-logs[torch.arange(len(true)), true].mean().item(), 5),
        "held out top-1": round(hits[:, 0].float().mean().item(), 4),
        "held out top-5": round(hits[:, :5].any(1).float().mean().item(), 4),
    }


def best(history):
    """The best epoch, 0 being the untrained model, which doesn't count."""
    return min(history[1:], key=lambda h: h["held out loss"])["epoch"] if len(history) > 1 else 0


def finished(history, settings):
    epoch = history[-1]["epoch"]
    return epoch >= settings["epochs"] or epoch - best(history) >= settings["patience"]


def what_teaches(fit, held_out, cards, hashes, left_out):
    """Both sides and the card images without the group left out, and the same as the weights file lists it."""
    banned = rp.left_out_cards(cards, left_out)
    sides = {"training": rp.without(fit, banned), "held out": rp.without(held_out, banned)}
    if empty := [side for side, photos in sides.items() if not photos]:
        sys.exit(f"without {left_out} no {empty[0]} photo is left")
    seen = {s: {p["image"]: {k: p[k] for k in ("sha256", "cards")} for p in photos} for s, photos in sides.items()}
    seen["card images"] = {i: hashes[i] for i in cards if i not in banned}
    # The same check the measurement makes, before hours of training.
    rp.refuse_left_out(seen, left_out, cards, "this training")
    return *sides.values(), seen


def precision(device):
    return torch.autocast(device, dtype=torch.bfloat16, enabled=device == "cuda")


class WholeCards:
    """The lesson of #339: each photo teaches its whole card, or its art area, against every card image. art: each card
    image, ready for the model."""

    def __init__(self, run, fit, held_out, cards, art, boxes, settings, device):
        self.run, self.fit, self.art, self.boxes, self.settings = run, fit, art, boxes, settings
        self.device, self.ids = device, list(cards)
        self.pool = nr.IMAGE_SETUPS[settings["setup"]][1]
        self.kinds = {i: c["type"] for i, c in cards.items()}
        self.column = {i: c for c, i in enumerate(self.ids)}
        self.held_out = held_out_crops(held_out, settings.get("spoiled"), settings["seed"])
        self.held_out_true = torch.tensor([self.column[p["id"]] for p in held_out])

    def try_out(self):
        """The report on the photos held out. It also embeds every card image, to be remembered as the model sees it
        now."""
        s, batch = self.settings, self.settings["batch"]
        with precision(self.device):
            groups = gallery(self.run, self.art, self.ids, self.kinds, self.boxes, self.pool, self.device, batch)
            report = held_out_report(
                self.run, self.held_out, self.held_out_true, groups, self.pool, self.device, batch, s["temperature"]
            )
        now = torch.empty(len(self.ids), groups[0][2][self.pool].shape[1])
        for cols, _, e in groups:
            now[cols] = e[self.pool]
        self.remembered = now.to(self.device)
        return report

    def samples(self, epoch):
        card_boxes = {i: self.boxes[self.kinds[i]] if self.boxes else None for i in self.ids}
        return Crops(self.fit, card_boxes, self.settings.get("spoiled"), self.settings["seed"], epoch)

    def cost(self, samples):
        taken = [self.fit[i]["id"] for i, _ in samples]
        in_batch = list(dict.fromkeys(taken))
        at = torch.tensor([self.column[i] for i in in_batch], device=self.device)
        images = [torch.from_numpy(x) for _, x in samples] + [self.art[i] for i in in_batch]
        with precision(self.device):
            e = embed(self.run, images, self.pool, self.device)
        crops, fresh = e[: len(samples)], e[len(samples) :]
        true = torch.tensor([self.column[i] for i in taken], device=self.device)
        cost = loss(crops, fresh, at, self.remembered, true, self.settings["temperature"])
        self.remembered = self.remembered.index_copy(0, at, fresh.detach())
        return cost


def train(
    make,
    fit,
    held_out,
    cards,
    art,
    hashes,
    boxes,
    settings,
    out,
    device,
    workers,
    stop_after=None,
    lesson=WholeCards,
    script=SCRIPT,
):
    """Trains until the last epoch, or until the held out photos have got no better for a number of epochs
    (patience), going on from what out has. Returns one row per epoch, the first for the untrained model.

    make: gives the model to start from. art: the card images, as the lesson takes them. hashes: the SHA-256 of each.
    stop_after ends the run after that epoch, as an interruption would. script: the command that trains."""
    out.mkdir(parents=True, exist_ok=True)
    fit, held_out, seen = what_teaches(fit, held_out, cards, hashes, settings["left out"])
    labels = {p["image"]: tc.digest([p["id"], p["corners"]]) for p in fit + held_out}
    state = tc.start(out, settings, seen, labels, resume=True, script=script)
    if state and finished(state["history"], settings):
        print(f"{out} is finished: best epoch {best(state['history'])}")
        return state["history"]
    seed, batch = settings["seed"], settings["batch"]
    torch.manual_seed(seed)
    model = make()
    run = zs.both_summaries(model)
    learned = only_last_blocks_learn(model, settings["blocks"])
    optimizer = torch.optim.AdamW(learned.values(), lr=settings["lr"])
    history = []
    if state:
        put(learned, state["net"])
        optimizer.load_state_dict(state["optimizer"])
        history = state["history"]
    options = system.loading(workers)
    taught = {i: cards[i] for i in seen["card images"]}
    teaching = lesson(run, fit, held_out, taught, art, boxes, settings, device)

    def log(row):
        history.append(row)
        print(row, flush=True)

    report = teaching.try_out()
    if not history:
        log({"epoch": 0, **report})
    per_epoch = -(-len(fit) // batch)
    steps = per_epoch * settings["epochs"]
    while not finished(history, settings):
        epoch = history[-1]["epoch"] + 1
        if stop_after and epoch > stop_after:
            break
        t0 = time.perf_counter()
        order = np.random.default_rng([seed, epoch]).permutation(len(fit)).tolist()
        batches = DataLoader(teaching.samples(epoch), batch_size=batch, sampler=order, collate_fn=tc.as_is, **options)
        total = 0.0
        for step, samples in enumerate(batches, (epoch - 1) * per_epoch):
            for group in optimizer.param_groups:
                group["lr"] = tc.learning_rate(step, steps, per_epoch, settings["lr"])
            cost = teaching.cost(samples)
            if not torch.isfinite(cost):
                sys.exit(f"the loss is {cost.item()} in epoch {epoch}: {out} still has the epoch before")
            optimizer.zero_grad()
            cost.backward()
            optimizer.step()
            total += cost.item() * len(samples)
        trained = time.perf_counter() - t0
        report = teaching.try_out()
        seconds = {"seconds training": round(trained, 1), "seconds": round(time.perf_counter() - t0, 1)}
        log({"epoch": epoch, "loss": round(total / len(fit), 5), **report, **seconds})
        weights = {
            "net": {k: p.detach().clone() for k, p in learned.items()},
            "epoch": epoch,
            "settings": settings,
            "photos": seen,
            "labels": labels,
        }
        if best(history) == epoch:
            tc.save(f"{out}/best.pt", weights)
        tc.save(f"{out}/last.pt", {**weights, "optimizer": optimizer.state_dict(), "history": history})
        system.write_text(f"{out}/log.jsonl", "".join(json.dumps(h) + "\n" for h in history))
    print(f"best epoch: {best(history)} of {history[-1]['epoch']}, in {out}/best.pt")
    return history
