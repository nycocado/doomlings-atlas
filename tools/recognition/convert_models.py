"""Converts the trained corner detector and the image model of the app to LiteRT files in 16 bits.

Writes to the output folder corners.tflite, cards.tflite and models.json, the text file that says which training they
come from. Before it writes that one, it checks that the converted models still answer as the trained ones on card
images. converted_models.py measures them.
"""

import argparse
import functools
import hashlib
import importlib.metadata
import json
import platform
import sys
from pathlib import Path

import numpy as np
import torch

import folders
import litert_run as lr
import name_reading as nr
import phone_models as pm
import system
import train_card_model as tcm
import train_corners as tco
import train_recognition as tr
import trained_corners as tc
import trained_recognition as trec
import zero_shot as zs

# The image setup ADR 0017 chose, trained with every set.
SETUP = "step1"
# What trains the image model again, for the message about a damaged file, which doesn't say who made it.
TRAINS = f"{tcm.SCRIPT} (or {tr.SCRIPT}, for the weights of that training)"
LIBRARIES = ("litert-torch", "litert-converter", "litert-quantizer", "ai-edge-litert", "torch", "transformers")
# How alike the answers of a trained and a converted model have to be on every image tried, as a cosine from -1 to 1.
SAME = 0.999
NOTICE = (
    "Trained on images of the Doomlings cards, (c) Doomlings LLC, used with permission by Doomlings Atlas only. Under "
    "the notice of the Doomlings assets (assets/doomlings/NOTICE.md), not GPL-3.0."
)


# What litert-converter 0.7.0 has a build for.
RUNS_ON = (("Linux", "x86_64"), ("Darwin", "arm64"))


def refuse_other_systems():
    here = (platform.system(), platform.machine())
    if here not in RUNS_ON:
        sys.exit(
            "convert_models.py runs only on Linux with an x86_64 processor and on a Mac with an Apple processor, and "
            f"this is {' '.join(here)}: litert-converter has no build for it. On Windows, run it in WSL"
        )


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def source(weights, saved, script):
    """Where a model comes from, as models.json gives it. The photos are the weights file's list, in one hash."""
    photos = {side: tco.digest(seen) for side, seen in saved["photos"].items()}
    return {
        "weights": {"sha256": sha256(weights), "made by": f"tools/recognition/{script}", "epoch": saved["epoch"]},
        "settings": saved["settings"],
        "saw": {side: {"count": len(seen), "sha256": photos[side]} for side, seen in saved["photos"].items()},
    }


def to_16_bits(path):
    """Keeps the weights of a LiteRT file in 16 bits instead of 32."""
    from litert_quantizer import qtyping, quantizer, recipe_manager
    from litert_quantizer.algorithm_manager import AlgorithmName

    recipe = recipe_manager.RecipeManager()
    recipe.add_weight_only_config(
        ".*", qtyping.TFLOperationName.ALL_SUPPORTED, 16, algorithm_key=AlgorithmName.FLOAT_CASTING
    )
    q = quantizer.Quantizer(str(path))
    q.load_quantization_recipe(recipe.get_quantization_recipe())
    q.quantize().export_model(str(path), overwrite=True)


def convert(model, shape, path):
    import litert_torch

    litert_torch.convert(model, (torch.zeros(shape),)).export(str(path))
    to_16_bits(path)


def alike(a, b):
    a, b = (np.asarray(x, np.float64).ravel() for x in (a, b))
    return float(a @ b / (np.linalg.norm(a) * np.linalg.norm(b)))


def refuse_changed(name, trained, converted):
    """Stops the script if a converted model doesn't answer as the trained one. Both have one answer per image."""
    # Not the min of Python, which can pass over an answer that isn't a number.
    least = float(np.min([alike(a, b) for a, b in zip(trained, converted, strict=True)]))
    if not least >= SAME:
        sys.exit(f"{name} doesn't answer as the trained model: {least:.5f} alike at worst, less than {SAME}")
    return round(least, 6)


def script_of(saved):
    """The command that made these image weights: the ones of #339 can still be converted, with --cards."""
    return tcm.SCRIPT if saved["settings"].get("spoiled") else tr.SCRIPT


def refuse_first_stage(path, saved):
    """Stops the script if these are the weights that the second stage starts from, which never saw a strip."""
    if saved["settings"].get("spoiled") and not saved["settings"].get("strips"):
        sys.exit(f"{path} has the weights of the first stage of {tcm.SCRIPT}: give the ones of {tcm.SECOND}")


def add_weights(ap):
    """The options of every script that reads the weights of both trainings."""
    corners = Path(folders.of("train_corners"), "best.pt")
    cards = tcm.weights_of(folders.of("train_card_model"), None)
    ap.add_argument("--corners", type=Path, default=corners, help="the weights of train_corners.py")
    ap.add_argument("--cards", type=Path, default=cards, help="the image weights of train_card_model.py")


def refuse_missing_weights(a):
    folders.refuse_missing_weights(a.corners, tc.SCRIPT, "--corners")
    folders.refuse_missing_weights(a.cards, tcm.SCRIPT, "--cards")


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    add_weights(ap)
    ap.add_argument(
        "--out",
        type=Path,
        default=folders.of("convert_models"),
        help="where the converted models go, never into Git",
    )
    return ap.parse_args()


def main():
    refuse_other_systems()
    a = arguments()
    refuse_missing_weights(a)
    a.out.mkdir(parents=True, exist_ok=True)
    some = list(zs.load_cards().values())[::60]
    art = [zs.card_art(c) for c in some]
    models = {}

    corner_weights = tc.read_weights(a.corners)
    size = corner_weights["settings"]["size"]
    views = np.stack([tc.look(rgb, (zs.ART_W / 2, zs.ART_H / 2), 2 * zs.ART_H, 20, size)[0] for rgb in art])
    net = tc.CornerNet().requires_grad_(False).eval()
    net.load_state_dict(corner_weights["net"])
    image_weights = tr.read_weights(a.cards, TRAINS)
    refuse_first_stage(a.cards, image_weights)
    for name, value in trec.which_training(SETUP, None).items():
        if (other := image_weights["settings"].get(name)) != value:
            sys.exit(f"{a.cards} was trained with another {name}: {other}, not {value}")
    dino = tr.load(a.cards, functools.partial(zs.load_dinov2, nr.IMAGE_SETUPS[SETUP][0], "cpu"), TRAINS)
    crops = torch.stack([zs.to_tensor(rgb) for rgb in art])

    with torch.no_grad():
        answers = {
            "corners": torch.cat([net(tc.to_views(v[None])) for v in views]).numpy(),
            "cards": dino(pixel_values=crops).pooler_output.numpy(),
        }
    jobs = {
        "corners": (lambda: pm.CornerModel(net), views, source(a.corners, corner_weights, tc.SCRIPT)),
        "cards": (
            lambda: pm.ImageModel(dino),
            lr.pixels(crops),
            source(a.cards, image_weights, script_of(image_weights)),
        ),
    }
    for name, (make, images, comes_from) in jobs.items():
        path = a.out / f"{name}.tflite"
        convert(make().eval(), (1, *images.shape[1:]), path)
        run = lr.Model(path, "cpu")
        least = refuse_changed(path.name, answers[name], [run(i) for i in images])
        models[path.name] = {
            "sha256": sha256(path),
            "bytes": path.stat().st_size,
            "input": f"RGB from 0 to 255, {' x '.join(map(str, (1, *images.shape[1:])))}",
            f"alike at worst, {len(images)} card images": least,
            **comes_from,
        }
    versions = {n: importlib.metadata.version(n) for n in LIBRARIES}
    content = {"notice": NOTICE, "models": models, "converted with": versions}
    system.write_text(a.out / lr.SOURCE, json.dumps(content, indent=1) + "\n")
    print(json.dumps(content, indent=1))


if __name__ == "__main__":
    system.say_in_utf8()
    main()
