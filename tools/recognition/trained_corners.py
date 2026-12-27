"""A small network that finds the 4 corners of the main card: the network, what it sees and how its answer is read.

It is a MobileNetV3-Large with starting weights trained on ImageNet, with a feature pyramid that ends in one map
per corner. It looks twice: at the whole photo, then at a close-up of the card it found there. train_corners.py trains
it and photo_to_card.py measures it.
"""

import io
import sys
from functools import partial
from pathlib import Path

import cv2
import numpy as np
import torch
from torch import nn
from torchvision.models import mobilenet_v3_large
from torchvision.ops import Conv2dNormActivation, FeaturePyramidNetwork, SqueezeExcitation

import zero_shot as zs

# The starting weights: a MobileNetV3-Large trained by timm, whose license (Apache-2.0) is stated, unlike that of
# torchvision's own weights. How many blocks each stage of it has, as timm names them.
WEIGHTS = ("timm/mobilenetv3_large_100.ra_in1k", "96f46a1c52932f27492dff66c72378eb99b443a7")
STAGES = (1, 2, 3, 4, 2, 3)
EPS = 1e-5
# Saved with the settings of a training: a network with another eps takes the same values and computes something else.
NETWORK = {"starting weights": "@".join(WEIGHTS), "batch norm eps": EPS}
# The command that makes the weights files.
SCRIPT = "train_corners.py"
# The side of the square view the network gets, in pixels, and how many of them one cell of its maps covers.
SIZE, STRIDE = 512, 4
# How far the target of a corner spreads, in cells, and how many cells around the highest one its place is read from.
SPREAD, AROUND = 1.5, 4
# The side of a close-up, in diameters of the card (twice the distance from its center to its farthest corner). A
# circle that size holds the card at any angle, with room for a first look that was a little off.
CLOSE_UP = 1.4
# What fills a view beyond the photo's edges: the mean color of ImageNet.
BEYOND = tuple(255 * zs.MEAN)


def view_matrix(center, side, angle, size):
    """The affine transform from the photo to a square view of size pixels: side pixels of the photo around center,
    turned by angle degrees."""
    m = cv2.getRotationMatrix2D((float(center[0]), float(center[1])), angle, size / side)
    m[:, 2] += (size - 1) / 2 - np.asarray(center, float)
    return m


def move(points, matrix):
    return np.asarray(points, float) @ matrix[:, :2].T + matrix[:, 2]


def back(matrix):
    return cv2.invertAffineTransform(matrix)


def look(photo, center, side, angle, size):
    """A square view of the photo, and its matrix (view_matrix)."""
    m = view_matrix(center, side, angle, size)
    # warpAffine reads 4 pixels per point, so on its own it would skip most of a photo that shrinks a lot.
    shrink = max(1, int(side / size))
    h, w = photo.shape[:2]
    small = cv2.resize(photo, (round(w / shrink), round(h / shrink)), interpolation=cv2.INTER_AREA)
    sx, sy = w / small.shape[1], h / small.shape[0]
    to_photo = np.array([[sx, 0, (sx - 1) / 2], [0, sy, (sy - 1) / 2], [0, 0, 1]])
    view = cv2.warpAffine(small, m @ to_photo, (size, size), flags=cv2.INTER_LINEAR, borderValue=BEYOND)
    return view, m


def close_up(corners):
    """The center and side of the second look at a card."""
    c = np.asarray(corners, float)
    center = c.mean(0)
    return center, CLOSE_UP * 2 * np.linalg.norm(c - center, axis=1).max()


def target_maps(corners, cells):
    """What the maps should be for corners in view pixels (cards x 4 x 2): a round spot on each corner that adds up
    to 1."""
    at = (corners.float() + 0.5) / STRIDE - 0.5
    line = torch.arange(cells, device=corners.device, dtype=torch.float32)
    x, y = (torch.exp(-((line - at[..., i, None]) ** 2) / (2 * SPREAD**2)) for i in (0, 1))
    maps = y[..., :, None] * x[..., None, :]
    return maps / maps.sum((2, 3), keepdim=True).clamp_min(1e-12)


def loss(scores, corners):
    """Cross-entropy between each map and its corner. The back half of a card can look like its top (a hand or another
    card may cover what tells them apart) and the order of the corners is chosen later, so a card upside down is as
    right as the labelled one."""
    logs = scores.float().flatten(2).log_softmax(2)
    maps = target_maps(corners, scores.shape[-1]).flatten(2)
    each = [-(m * logs).sum(2).mean(1) for m in (maps, maps.roll(2, 1))]
    return torch.minimum(*each).mean()


def read_maps(scores):
    """The corners in view pixels: around the highest cell of each map, the mean place weighted by probability."""
    corners = []
    for s in scores:
        y, x = np.unravel_index(s.argmax(), s.shape)
        y0, x0 = max(0, y - AROUND), max(0, x - AROUND)
        part = s[y0 : y + AROUND + 1, x0 : x + AROUND + 1].astype(float)
        p = np.exp(part - part.max())
        p /= p.sum()
        corners.append((x0 + p.sum(0) @ np.arange(p.shape[1]), y0 + p.sum(1) @ np.arange(p.shape[0])))
    return (np.array(corners) + 0.5) * STRIDE - 0.5


def looks(photo, size):
    """The way to the corners of the main card: a generator that gives a view of the photo, takes its maps and goes on,
    and returns what find does. So whoever runs the network may do it for many photos at once."""
    h, w = photo.shape[:2]
    center, side = ((w - 1) / 2, (h - 1) / 2), max(h, w)
    found = None
    for _ in range(2):
        view, m = look(photo, center, side, 0, size)
        corners = move(read_maps((yield view)), back(m))
        q = np.float32(corners)
        if not cv2.isContourConvex(q) or cv2.contourArea(q, oriented=True) <= 0:
            break
        found = corners
        center, side = close_up(corners)
    return found


def find(scores_of, photo, size):
    """The corners of the main card, clockwise, or None when they make no card. scores_of gives the maps of a view."""
    way = looks(photo, size)
    view = next(way)
    while True:
        try:
            view = way.send(scores_of(view))
        except StopIteration as end:
            return end.value


def mobilenet():
    """torchvision's MobileNetV3-Large as timm's weights expect it: only the eps of the batch norms differs."""
    return mobilenet_v3_large(weights=None, norm_layer=partial(nn.BatchNorm2d, eps=EPS, momentum=0.01))


def timm_names(net):
    """The name timm gives to each value of mobilenet(), whose layers come in the same order."""
    layers = {
        "features.0.0": "conv_stem",
        "features.0.1": "bn1",
        "features.16.0": "blocks.6.0.conv",
        "features.16.1": "blocks.6.0.bn1",
        "classifier.0": "conv_head",
        "classifier.3": "classifier",
    }
    places = [f"blocks.{stage}.{i}" for stage, blocks in enumerate(STAGES) for i in range(blocks)]
    for i, theirs in enumerate(places, 1):
        # The first block has no layer that widens it.
        convs = iter(enumerate(("conv_dw", "conv_pw") if i == 1 else ("conv_pw", "conv_dw", "conv_pwl"), 1))
        for j, part in enumerate(net.features[i].block):
            ours = f"features.{i}.block.{j}"
            if isinstance(part, SqueezeExcitation):
                layers |= {f"{ours}.fc1": f"{theirs}.se.conv_reduce", f"{ours}.fc2": f"{theirs}.se.conv_expand"}
            else:
                n, conv = next(convs)
                layers |= {f"{ours}.0": f"{theirs}.{conv}", f"{ours}.1": f"{theirs}.bn{n}"}
    split = {k: k.rpartition(".") for k in net.state_dict()}
    return {f"{layers[layer]}.{value}": k for k, (layer, _, value) in split.items()}


def fill(net, file):
    """Puts timm's weights into mobilenet(). Stops unless both have exactly the same values."""
    names = timm_names(net)
    if names.keys() != file.keys():
        raise KeyError(f"not the weights of this network: {sorted(names.keys() ^ file.keys())}")
    state = {ours: file[theirs] for theirs, ours in names.items()}
    # timm has this layer as a 1 x 1 convolution.
    state["classifier.0.weight"] = state["classifier.0.weight"].flatten(1)
    net.load_state_dict(state)


def starting_network():
    # Both come with transformers; CI, which downloads no weights, has neither.
    from huggingface_hub import hf_hub_download
    from safetensors.torch import load_file

    net = mobilenet()
    fill(net, load_file(hf_hub_download(WEIGHTS[0], "model.safetensors", revision=WEIGHTS[1])))
    return net


class CornerNet(nn.Module):
    def __init__(self, pretrained=False):
        super().__init__()
        # Its blocks up to each halving of the picture, from 1/4 to 1/32. The last layer only serves the classifier.
        f = (starting_network() if pretrained else mobilenet()).features
        self.levels = nn.ModuleList([f[:4], f[4:7], f[7:13], f[13:16]])
        self.pyramid = FeaturePyramidNetwork([24, 40, 112, 160], 64)
        self.head = nn.Sequential(
            Conv2dNormActivation(64, 64), Conv2dNormActivation(64, 64), nn.Conv2d(64, 4, kernel_size=1)
        )
        self.register_buffer("mean", torch.tensor(255 * zs.MEAN, dtype=torch.float32)[:, None, None])
        self.register_buffer("std", torch.tensor(255 * zs.STD, dtype=torch.float32)[:, None, None])

    def forward(self, views):
        """views: RGB as bytes, cards x 3 x size x size."""
        x = (views - self.mean) / self.std
        features = {}
        for i, level in enumerate(self.levels):
            features[str(i)] = x = level(x)
        return self.head(self.pyramid(features)["0"])


def to_views(views):
    return torch.from_numpy(np.ascontiguousarray(views)).permute(0, 3, 1, 2)


def detector(net, size, device):
    """A function from a photo to the corners of its main card, or None."""

    @torch.inference_mode()
    def scores_of(view):
        return net(to_views(view[None]).to(device))[0].float().cpu().numpy()

    def detect(photo):
        return find(scores_of, photo, size)

    detect.parameters = sum(p.numel() for p in net.parameters())
    return detect


def refuse_saved(path, why, script):
    """Stops the script and says how to train again: while the folder is there, a training goes on from it or refuses."""
    path = Path(path)
    folder = path.parent
    sys.exit(
        f"{path} {why}. If {folder} is the folder of a training, delete or move it and run {script} again: "
        "that training starts over"
    )


def read_saved(path, script, more=()):
    """The content of a file that a training saved, with these keys more than the weights have. Stops the script if it
    can't be read, is damaged or was made by something else. script: the command that trains."""
    try:
        content = Path(path).read_bytes()
    except FileNotFoundError:
        refuse_saved(path, "is missing", script)
    except OSError as e:
        sys.exit(f"{path} can't be read: {e}")
    try:
        saved = torch.load(io.BytesIO(content), map_location="cpu", weights_only=True)
    except Exception as e:  # A damaged file can raise almost anything, from KeyError to UnpicklingError.
        refuse_saved(
            path, f"is damaged or isn't a weights file ({type(e).__name__}: {str(e).split(chr(10))[0]})", script
        )
    parts = ("net", "settings", "photos")
    if (
        not isinstance(saved, dict)
        or not {*parts, *more} <= saved.keys()
        or not all(isinstance(saved[k], dict) for k in parts)
    ):
        refuse_saved(path, "isn't a file of this training", script)
    return saved


def read_weights(path):
    """The content of a weights file of train_corners.py. Stops the script if the file is damaged, was made by
    something else or is of a network that computes something else."""
    saved = read_saved(path, SCRIPT)
    if other := [k for k in NETWORK if saved["settings"].get(k) != NETWORK[k]]:
        refuse_saved(path, f"doesn't have the {' and '.join(other)} of this network", SCRIPT)
    return saved


def load(path, device):
    """The detector of a weights file of train_corners.py, and the file's content."""
    saved = read_weights(path)
    net = CornerNet().to(device).eval()
    net.load_state_dict(saved["net"])
    return detector(net, saved["settings"]["size"], device), saved
