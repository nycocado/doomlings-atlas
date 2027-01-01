"""The cards and photos that may teach an image model to recognize cards, and the checks that nothing else does.

The sets are split into fixed groups, and a training may leave one out. Then no card of that group teaches, by its card
image or in the crop of any photo. Only the photos of the extra folders teach: both halves of the measured folder are
kept for measuring, the tuning half for the weights of the combined score.
"""

import sys

import cv2
import numpy as np

import corner_detection as cd
import covered_cards as cc
import photo_set as ps
import training_photos as tp
import zero_shot as zs

# Balanced by cards (295, 320, 287) and by photos of the check half (282, 330, 265). Nightflower Island and Mokoko Village
# stay together because they print the same drawings, one of them under another name.
GROUPS = {
    "group 1": ("classic", "upgrade", "special"),
    "group 2": ("overlush", "mokoko-village", "nightflower-island", "castle-glass"),
    "group 3": ("imaginary-ends", "legends-of-enderas", "shadow-puppets"),
}
# How alike the gray art of two cards is, from -1 to 1. The same drawing in two sets gives 0.98 (Silence) or more. Of the
# cards in different sets that aren't one drawing, Tetrachromatic and Selfish are the most alike, with 0.92. Within a set
# Saliva and Fangs reach 0.96, but a set is never split.
SAME_DRAWING = 0.95
# Each corner of a training crop is off by up to this share of the card's width, about what identification tolerates.
NOISE = 0.02
# The rounded corners of a card, in millimeters of its 63 x 88 (tools/synth/LABELS.md).
ROUND, WIDTH_MM = 3, 63
GRAY = (128, 128, 128)


def groups_of(cards):
    """The group of each card."""
    by_set = {s: g for g, sets in GROUPS.items() for s in sets}
    if unknown := sorted({c["set"] for c in cards.values()} - by_set.keys()):
        sys.exit(f"no group has the set {', '.join(unknown)}: add it to GROUPS")
    return {i: by_set[c["set"]] for i, c in cards.items()}


def next_group(group):
    groups = list(GROUPS)
    return groups[(groups.index(group) + 1) % len(groups)]


def left_out_cards(cards, group):
    """The cards of a group, and the ones of other groups with the same name: Kidney and Swarm are in several sets,
    with nearly the same drawing."""
    groups = groups_of(cards)
    names = {zs.name_of(c) for i, c in cards.items() if groups[i] == group}
    return {i for i, c in cards.items() if zs.name_of(c) in names}


def refuse_same_drawing(cards, image_of):
    """Stops the script if two groups share a drawing under different names: one would teach the other's card."""
    ids, groups = list(cards), groups_of(cards)
    x0, y0, x1, y1 = 0.1, 0.2, 0.9, 0.65
    rows = []
    for i in ids:
        art = zs.crop(cv2.cvtColor(image_of(i), cv2.COLOR_RGB2GRAY), (x0, y0, x1, y1))
        row = cv2.resize(art, (48, 40), interpolation=cv2.INTER_AREA).astype(np.float32).ravel()
        rows.append((row - row.mean()) / max(np.linalg.norm(row - row.mean()), 1e-6))
    alike = np.array(rows) @ np.array(rows).T
    for a, b in np.argwhere(np.triu(alike, 1) >= SAME_DRAWING):
        a, b = ids[a], ids[b]
        if groups[a] != groups[b] and zs.name_of(cards[a]) != zs.name_of(cards[b]):
            sys.exit(f"{a} and {b} have the same drawing, in two groups: put their sets in one")


def cards_in_crop(data, query):
    """The cards whose print shows in the crop of a photo's main card: itself, and the ones on top of it. A held card
    of scene A is in front of all others. What is around or behind the card is painted over (teaching_crop)."""
    lab = ps.read_json(f"{data}/labels/{query['image'].removesuffix('.jpg')}.json")
    main, *others = lab["cards"]
    seen = [main["id"]]
    if lab["scene"] == "A":
        return seen
    for c in others:
        if c["face_up"] and c["height_mm"] >= main["height_mm"]:
            area, _ = cv2.intersectConvexConvex(np.float32(main["corners"]), np.float32(c["corners"]))
            if area > 0:
                seen.append(c["id"])
    return seen


def measured_photos(data):
    """Every photo of the measured folder that measures: both halves of scenes A and B, and the table photos."""
    return tp.identified(data, ps.load_queries(data, tp.MIN_VISIBLE)[0] + cc.table_photos(data))


def load(data, extra, share, seed):
    """The photos that teach and the ones held out, which decide when to stop."""
    if not extra:
        sys.exit("only extra photos teach: give their folders with --extra")
    measured = measured_photos(data)
    photos = []
    for folder in extra:
        found = [
            {**{k: q[k] for k in ("image", "scene", "id", "corners")}, "cards": cards_in_crop(folder, q)}
            for q in ps.load_queries(folder, tp.MIN_VISIBLE)[0]
        ]
        found = tp.hashed(folder, found)
        tp.refuse_shared(found, measured, folder, "the measured photos")
        tp.refuse_shared(found, photos, folder, "another folder")
        photos += found
    fit, held_out = tp.hold_out(photos, share, seed)
    tp.refuse_shared(held_out, fit, "the photos held out", "the photos to train on")
    return fit, held_out


def without(photos, cards):
    """The photos with none of these cards in their crop."""
    return [p for p in photos if not cards & set(p["cards"])]


def noisy(corners, rng):
    """The corners, each moved in a direction of its own by up to NOISE of the card's width."""
    angle = rng.uniform(0, 2 * np.pi, 4)
    far = rng.uniform(0, NOISE, 4) * cd.card_width(corners)
    return np.asarray(corners, float) + far[:, None] * np.stack([np.cos(angle), np.sin(angle)], 1)


def card_outline():
    """The outline of a card with its rounded corners, in pixels of a straightened one."""
    r = ROUND / WIDTH_MM * zs.ART_W
    w, h = zs.ART_W, zs.ART_H
    centers = [(r, r, 180), (w - r, r, 270), (w - r, h - r, 0), (r, h - r, 90)]
    turns = [(x, y, np.radians(start + np.linspace(0, 90, 10))) for x, y, start in centers]
    return np.concatenate([np.stack([x + r * np.cos(t), y + r * np.sin(t)], 1) for x, y, t in turns])


def teaching_crop(photo, corners, rng=None):
    """The straightened main card with everything around it painted over, as another card may lie there: with a random
    color after moving the corners a little, or in gray and exact without rng."""
    taken = corners if rng is None else noisy(corners, rng)
    color = GRAY if rng is None else rng.integers(0, 256, 3).tolist()
    crop = zs.straighten(photo, taken)
    flat = np.float32([[0, 0], [zs.ART_W, 0], [zs.ART_W, zs.ART_H], [0, zs.ART_H]])
    to_photo = cv2.getPerspectiveTransform(flat, np.float32(corners))
    to_crop = cv2.getPerspectiveTransform(np.float32(taken), flat)
    outline = cv2.perspectiveTransform(card_outline()[None], to_crop @ to_photo)[0]
    card = cv2.fillPoly(np.zeros(crop.shape[:2], np.uint8), [np.int32(outline.round())], 1)
    crop[card == 0] = color
    return crop


def refuse_left_out(photos, left_out, cards, path):
    """Stops the script if any of the photos or card images has a card left out. photos: what the weights file of
    train_recognition.py lists, by side."""
    banned = left_out_cards(cards, left_out)
    for side, seen in photos.items():
        shown = set(seen) if side == "card images" else {i for p in seen.values() for i in p["cards"]}
        if found := sorted(shown & banned):
            sys.exit(f"the {side} of {path} show {found[0]}, which {left_out} leaves out")


def refuse_what_it_saw(path, saved, training, cards, measured):
    """Stops the script if a weights file isn't of this training, or saw a card left out or a photo that measures it.
    training: the settings that say which one it is."""
    for name, value in training.items():
        if (other := saved["settings"].get(name)) != value:
            sys.exit(f"{path} was trained with another {name}: {other}, not {value}")
    left_out = training["left out"]
    photos = saved["photos"]
    refuse_left_out(photos, left_out, cards, path)
    for side in ("training", "held out"):
        seen = [{"image": i, "sha256": p["sha256"]} for i, p in photos[side].items()]
        tp.refuse_shared(seen, measured, f"the {side} photos of {path}", "the measured photos")
    taught = cards.keys() - left_out_cards(cards, left_out)
    if missing := sorted(taught - photos["card images"].keys()):
        sys.exit(f"the card images of {path} lack {len(missing)} cards, such as {missing[0]}")
