"""Runs the converted models on a phone, on its GPU and on its processor alone, and compares them with the computer.

Installs nothing: it copies a small program (phone/run_model.cc), LiteRT's libraries, the two models and the images to
a temporary folder of the phone, runs it there, and deletes the folder at the end, also after an error. The rest of the
way, from the photo to the card, happens here. Give the phone's number with --phone, or --here to try the script on
this computer, or --prepare to stop before any phone is needed.
"""

import argparse
import hashlib
import json
import os
import re
import shutil
import statistics
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

import numpy as np
import torch

import convert_models as cm
import converted_models as conv
import corner_detection as cd
import litert_run as lr
import name_reading as nr
import photo_set as ps
import photo_to_card as pp
import trained_corners as tc
import training_photos as tp
import zero_shot as zs

VERSION = "2.5.0"
MAVEN = "https://dl.google.com/dl/android/maven2/com/google/ai/edge/litert"
# LiteRT for Android (Apache-2.0): its headers, its library and its GPU library, the ones an app would ship.
DOWNLOADS = {
    "sdk.zip": (
        f"https://github.com/google-ai-edge/LiteRT/releases/download/v{VERSION}/litert_cc_sdk.zip",
        "c91e11c3da8a6c70f462db0d5dcb8a9e4dc845f6d09806d2ba218a261c6bd20f",
    ),
    "litert.aar": (
        f"{MAVEN}/litert/{VERSION}/litert-{VERSION}.aar",
        "c78466c9da615542e4cc81e785f3f89392f464bd9093e94f8e2d66f6be8a96a8",
    ),
    "gpu.aar": (
        f"{MAVEN}/litert-gpu/{VERSION}/litert-gpu-{VERSION}.aar",
        "9556fb717c5b250be58ec49ddfc7f8e50b987ebc085ccaa11ee0a05b57a77cd6",
    ),
}
LIBRARIES = {"litert.aar": "libLiteRt.so", "gpu.aar": "libLiteRtClGlAccelerator.so"}
SDK = Path(os.environ.get("ANDROID_HOME", Path.home() / "Android" / "Sdk"))
NDK = SDK / "ndk" / "27.1.12297006"
SOURCE = Path(__file__).parent / "phone" / "run_model.cc"
PROGRAM = "run_model"
FOLDER = "/data/local/tmp/atlas-recognition-check"
COMPUTER = "LiteRT, cpu"


def download(folder):
    for name, (url, sha) in DOWNLOADS.items():
        path = folder / name
        if not path.exists():
            with urllib.request.urlopen(url) as answer:
                content = answer.read()
            if hashlib.sha256(content).hexdigest() != sha:
                sys.exit(f"{url} isn't the file this script was written with")
            path.write_bytes(content)


def build(folder, here):
    """The folder with the program and the libraries it needs, for the phone or for this computer."""
    out = folder / ("here" if here else "phone")
    include = folder / "include"
    config = include / "litert_cc_sdk" / "litert" / "build_common" / "build_config.h"
    if not config.exists():
        with zipfile.ZipFile(folder / "sdk.zip") as z:
            z.extractall(include)
        # CMake would write it from a template, to leave the GPU or the NPU out. Nothing is left out.
        config.write_text("")
    out.mkdir(exist_ok=True)
    if here:
        import ai_edge_litert

        compiler, options = "g++", []
        for name in ("libLiteRt.so", "libLiteRtWebGpuAccelerator.so"):
            shutil.copy(Path(ai_edge_litert.__file__).parent / name, out)
    else:
        compiler = NDK / "toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang++"
        options = ["-static-libstdc++"]
        for archive, name in LIBRARIES.items():
            with zipfile.ZipFile(folder / archive) as z:
                (out / name).write_bytes(z.read(f"jni/arm64-v8a/{name}"))
    subprocess.run(
        [compiler, "-std=c++17", "-O2", *options, f"-I{include / 'litert_cc_sdk'}", SOURCE, "-o", out / PROGRAM]
        + [f"-L{out}", "-lLiteRt", "-Wl,-rpath,$ORIGIN"],
        check=True,
    )
    return out


class Phone:
    """A phone behind adb, always named by its number, with a folder of ours that goes away at the end."""

    def __init__(self, number, files):
        self.number, self.files = number, files

    def adb(self, *command):
        done = subprocess.run(
            [SDK / "platform-tools" / "adb", "-s", self.number, *command], capture_output=True, text=True
        )
        if done.returncode:
            raise RuntimeError(f"adb {command[0]} failed: {done.stdout[-2000:]}{done.stderr[-2000:]}")
        return done.stdout

    def __enter__(self):
        # Fails if the folder is there, so what is deleted at the end is only what this run made.
        self.adb("shell", "mkdir", FOLDER)
        try:
            for f in self.files:
                self.adb("push", f, f"{FOLDER}/{Path(f).name}")
            self.adb("shell", "chmod", "755", f"{FOLDER}/{PROGRAM}")
        except BaseException:
            self.__exit__()
            raise
        return self

    def __exit__(self, *_):
        self.adb("shell", "rm", "-r", FOLDER)

    def about(self):
        names = {"phone": "ro.product.model", "chip": "ro.soc.model", "Android": "ro.build.version.release"}
        return {k: self.adb("shell", "getprop", v).strip() for k, v in names.items()}

    def run(self, model, place, threads, images, work):
        given, answers = work / "images.bin", work / "answers.bin"
        images.tofile(given)
        self.adb("push", given, f"{FOLDER}/images.bin")
        said = self.adb(
            "shell",
            f"cd {FOLDER} && ./{PROGRAM} {model} {place} {threads} images.bin answers.bin 2>errors.txt"
            " || { cat errors.txt; exit 1; }",
        )
        self.adb("pull", f"{FOLDER}/answers.bin", answers)
        return said, np.fromfile(answers, np.float32)


class Here:
    """This computer in the place of a phone, to try the script."""

    def __init__(self, files):
        self.files = {Path(f).name: Path(f) for f in files}

    def __enter__(self):
        return self

    def __exit__(self, *_):
        pass

    def about(self):
        return {"phone": "none, this computer"}

    def run(self, model, place, threads, images, work):
        given, answers = work / "images.bin", work / "answers.bin"
        images.tofile(given)
        command = [self.files[PROGRAM], self.files[model], place, str(threads), given, answers]
        done = subprocess.run(command, capture_output=True, text=True)
        if done.returncode:
            raise RuntimeError(done.stderr[-2000:])
        return done.stdout, np.fromfile(answers, np.float32)


def read_said(said):
    """What the program says of a run: the times, the operations and what ran them, and the memory in MB."""

    def values(name):
        return [float(x) for x in re.findall(rf"^{name} ([\d.]+)", said, re.M)]

    runs = values("run_ms")
    total = int(values("operations")[0])
    ran_on = {name: int(n) for n, name in re.findall(r"^ran_on (\d+) (.+)$", said, re.M)}
    r = {
        "load, ms": values("load_ms")[0],
        "first image, ms": runs[0],
        "each image, ms": round(statistics.median(runs[1:] or runs), 1),
        "operations": total,
        "ran on": ran_on,
        "highest memory of the process, MB": round(values("peak_kb")[0] / 1024),
    }
    if pss := re.search(r"^meminfo\s+TOTAL PSS:\s+(\d+)", said, re.M) or re.search(
        r"^meminfo\s+TOTAL\s+(\d+)", said, re.M
    ):
        r["memory with the GPU's, MB"] = round(int(pss[1]) / 1024)
    return r


def corners_of(photos, size, run_many):
    """The corners of the main card of each photo, with every first look in one run and every second look in another."""
    ways = [tc.looks(p, size) for p in photos]
    views = {i: next(way) for i, way in enumerate(ways)}
    found = [None] * len(ways)
    while views:
        maps = run_many(np.stack(list(views.values())))
        asked, views = list(views), {}
        for i, m in zip(asked, maps):
            try:
                views[i] = ways[i].send(m)
            except StopIteration as end:
                found[i] = None if end.value is None else cd.clockwise(end.value).tolist()
    return found


def try_place(phone, place, threads, photos, queries, cards, card_images, size, work):
    """The whole way with the models on one place of the phone, and what they took."""
    took = {"corners.tflite": [], "cards.tflite": []}

    def run(model, images):
        said, answers = phone.run(model, place, threads, images, work)
        # Whole, as the phone may not be at hand again.
        (work / f"said-{place}-{model}-{len(took[model]) + 1}.txt").write_text(said)
        took[model].append(read_said(said))
        return answers.reshape(len(images), -1)

    def maps(views):
        cells = size // tc.STRIDE
        return run("corners.tflite", views).reshape(len(views), 4, cells, cells)

    found = corners_of(photos, size, maps)
    crops = [zs.to_tensor(zs.straighten(p, c)) for p, f in zip(photos, found) if f is not None for c in pp.upright(f)]
    e = torch.from_numpy(run("cards.tflite", lr.pixels(torch.stack(crops))))
    sims = torch.nn.functional.normalize(e, dim=1) @ torch.from_numpy(card_images).T
    return found, conv.judge(queries, cards, found, sims.numpy()), took


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    where = ap.add_mutually_exclusive_group(required=True)
    where.add_argument("--phone", help="the number adb devices gives the phone; its owner has to agree first")
    where.add_argument("--here", action="store_true", help="try the script on this computer")
    where.add_argument("--prepare", action="store_true", help="only download and build")
    conv.add_weights(ap)
    ap.add_argument("--measured", type=Path, default=Path(cm.OUT, "measured"), help="converted_models.py's output")
    ap.add_argument("--build", type=Path, default=Path(cm.OUT, "phone-build"), help="downloads and the program")
    ap.add_argument("--out", type=Path, default=Path(cm.OUT, "phone"))
    ap.add_argument("--photos", type=int, default=100, help="how many photos of the check half")
    ap.add_argument("--threads", type=int, default=4, help="processor threads")
    a = ap.parse_args()
    a.build.mkdir(parents=True, exist_ok=True)
    download(a.build)
    program = build(a.build, a.here)
    if a.prepare:
        print(f"ready in {program}")
        return
    a.out.mkdir(parents=True, exist_ok=True)
    cards = zs.load_cards()
    queries, _ = ps.load_queries(a.data, tp.MIN_VISIBLE)
    models = lr.sources(a.models, {"corners.tflite": a.corners, "cards.tflite": a.cards})
    conv.refuse_seen(a.corners, a.cards, a.data, queries, cards)
    computer_found = ps.load_results(conv.corners_file(a.measured, COMPUTER), a.data, queries)[0]
    source = conv.images_source(
        ps.photo_hashes(a.data, queries), computer_found, models["cards.tflite"]["sha256"], conv.OWN, cards
    )
    signals = pp.load_signals(conv.images_file(a.measured, COMPUTER), source)
    computer = conv.judge(queries, cards, computer_found, signals["images"])
    check = np.flatnonzero(~nr.tuning_half(queries))
    some = check[np.linspace(0, len(check) - 1, min(a.photos, len(check))).round().astype(int)]
    picked = [queries[i] for i in some]
    photos = list(cd.photos(a.data, picked))
    size = models["corners.tflite"]["settings"]["size"]
    files = [*program.iterdir(), *(a.models / name for name in models)]
    result = {}
    with Here(files) if a.here else Phone(a.phone, files) as phone:
        result |= {"where": phone.about(), "photos": len(some), "threads": a.threads, "places": {}}
        # The GPU first, while the phone is cool.
        for place in reversed(lr.PLACES):
            try:
                found, side, took = try_place(
                    phone, place, a.threads, photos, picked, cards, signals["cards"], size, a.out
                )
            except RuntimeError as e:
                result["places"][place] = {"failed": str(e)}
                continue
            on_computer = [computer_found[i] for i in some]
            result["places"][place] = {
                "photos with a card found": sum(f is not None for f in found),
                "on the computer": sum(f is not None for f in on_computer),
                "corners apart, share of the card's width": conv.corners_apart(on_computer, found),
                "photos with another first card": [
                    q["image"] for q, x, y in zip(picked, side["first"], computer["first"][some]) if x != y
                ],
                "right": int(side["top1"].sum()),
                "right on the computer": int(computer["top1"][some].sum()),
                "models": took,
            }
        # Before the phone's folder is deleted, which fails if the phone was unplugged.
        text = json.dumps(result, indent=1)
        print(text)
        (a.out / "report.json").write_text(text)


if __name__ == "__main__":
    main()
