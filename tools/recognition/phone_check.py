"""Runs the converted models on a phone, on its GPU and on its processor alone, and compares them with the computer.

Installs nothing: it copies a small program (phone/run_model.cc), LiteRT's libraries, the two models and the images to
a temporary folder of the phone, runs it there, and deletes the folder at the end, also after an error or when it is
stopped. The rest of the way, from the photo to the card, happens here. Give the phone's number with --phone, or --here
to try the script on this computer, or --prepare to stop before any phone is needed.
"""

import argparse
import json
import os
import platform
import re
import secrets
import shutil
import signal
import statistics
import subprocess
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

import numpy as np
import torch

import convert_models as cm
import converted_models as conv
import corner_detection as cd
import folders
import litert_run as lr
import name_reading as nr
import photo_set as ps
import photo_to_card as pp
import system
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
# Each run adds a name of its own, so it can delete its folder without ever deleting another one.
FOLDER = "/data/local/tmp/atlas-recognition-check-"
# Windows has no SIGHUP, and has to get as far as refuse_other_systems.
STOPS = tuple(getattr(signal, s) for s in ("SIGINT", "SIGTERM", "SIGHUP") if hasattr(signal, s))
COMPUTER = "LiteRT, cpu"
# How many images each run of the program takes. The first phone measured dropped its USB connection twice, about 12 s
# after one long run started.
PART = 50
# How many seconds a phone that went away has to come back, before its folder is left there.
WAIT = 30
# What the GPU computes in, as litert/c/litert_common.h numbers it. LiteRT's own default is 16 bits, which gave other
# cards on the first phone measured.
PRECISION = {16: 1, 32: 2}


def refuse_other_systems():
    if (here := platform.system()) != "Linux":
        sys.exit(f"phone_check.py runs only on Linux, and this is {'macOS' if here == 'Darwin' else here}")


def download(folder):
    """LiteRT for Android in the folder. A file that is there counts only if it is the right one."""
    for name, (url, sha) in DOWNLOADS.items():
        path = folder / name
        if path.exists() and cm.sha256(path) == sha:
            continue
        part = folder / f"{name}.part"
        with urllib.request.urlopen(url) as answer:
            part.write_bytes(answer.read())
        if cm.sha256(part) != sha:
            sys.exit(f"{url} isn't the file this script was written with")
        part.replace(path)


def build(folder, here):
    """The folder with the program and the libraries it needs, for the phone or for this computer."""
    out = folder / ("here" if here else "phone")
    include = folder / "include"
    config = include / "litert_cc_sdk" / "litert" / "build_common" / "build_config.h"
    # Made anew each time, so nothing of another version stays.
    for old in (include, out):
        shutil.rmtree(old, ignore_errors=True)
    with zipfile.ZipFile(folder / "sdk.zip") as z:
        z.extractall(include)
    # CMake would write it from a template, to leave the GPU or the NPU out. Nothing is left out.
    system.write_text(config, "")
    out.mkdir()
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
        self.folder = FOLDER + secrets.token_hex(4)

    def adb(self, *command):
        # In a session of its own, so Ctrl-C reaches this script and not the adb that is cleaning up.
        done = subprocess.run(
            [SDK / "platform-tools" / "adb", "-s", self.number, *command],
            capture_output=True,
            encoding="utf-8",
            errors="replace",
            start_new_session=True,
        )
        if done.returncode:
            raise RuntimeError(f"adb {command[0]} failed with {done.returncode}: {done.stdout}{done.stderr}")
        return done.stdout

    def __enter__(self):
        try:
            self.adb("shell", "mkdir", self.folder)
            for f in self.files:
                self.adb("push", f, f"{self.folder}/{Path(f).name}")
            self.adb("shell", "chmod", "755", f"{self.folder}/{PROGRAM}")
        except BaseException:
            self.__exit__()
            raise
        return self

    def __exit__(self, *_):
        # A second Ctrl-C would leave the folder there.
        before = {s: signal.signal(s, signal.SIG_IGN) for s in STOPS}
        try:
            until = time.monotonic() + WAIT
            while True:
                try:
                    self.clean()
                    break
                except RuntimeError:
                    if time.monotonic() >= until:
                        raise
                    print(f"Can't delete the phone's folder yet, trying for {WAIT} s", file=sys.stderr)
                    time.sleep(5)
        except (RuntimeError, OSError) as e:
            print(
                f"{e}\nThe folder may still be on the phone. To delete it:\n"
                f"adb -s {self.number} shell rm -r {self.folder}",
                file=sys.stderr,
            )
        finally:
            for s, handler in before.items():
                signal.signal(s, handler)

    def clean(self):
        # The program outlives an adb that was stopped. Its number may already be another program's: it is ours only if
        # it works in our folder.
        self.adb(
            "shell",
            f"p=$(cat {self.folder}/pid 2>/dev/null); "
            f'if [ -n "$p" ] && [ "$(readlink /proc/$p/cwd)" = {self.folder} ]; then kill -9 $p; fi; '
            f"rm -rf {self.folder}",
        )

    def about(self):
        names = {"phone": "ro.product.model", "chip": "ro.soc.model", "Android": "ro.build.version.release"}
        return {k: self.adb("shell", "getprop", v).strip() for k, v in names.items()}

    def state(self):
        """What may slow a run down: a warm phone, or one whose screen is off."""
        said = self.adb("shell", "dumpsys battery; dumpsys power")
        battery = re.search(r"^ *temperature: (\d+)", said, re.M)
        screen = re.search(r"mWakefulness=(\w+)", said)
        return {"battery, C": battery and int(battery[1]) / 10, "screen": screen and screen[1]}

    def run(self, model, place, threads, images, work, options=()):
        """What the program says, its log, and its answers."""
        given, answers = work / "images.bin", work / "answers.bin"
        images.tofile(given)
        self.adb("push", given, f"{self.folder}/images.bin")
        try:
            said = self.adb(
                "shell",
                # The shell becomes the program, so its number is the program's.
                f"cd {self.folder} && echo $$ > pid && "
                f"exec ./{PROGRAM} {model} {place} {threads} images.bin answers.bin {' '.join(options)} 2>errors.txt",
            )
        except RuntimeError as e:
            try:
                log = self.adb("shell", "cat", f"{self.folder}/errors.txt")
            except RuntimeError as gone:
                log = f"No log: {gone}"
            raise RuntimeError(f"{e}{log}") from e
        log = self.adb("shell", "cat", f"{self.folder}/errors.txt")
        self.adb("pull", f"{self.folder}/answers.bin", answers)
        return said, log, np.fromfile(answers, np.float32)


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

    def state(self):
        return {}

    def run(self, model, place, threads, images, work, options=()):
        given, answers = work / "images.bin", work / "answers.bin"
        images.tofile(given)
        command = [self.files[PROGRAM], self.files[model], place, str(threads), given, answers, *options]
        done = subprocess.run(command, capture_output=True, encoding="utf-8")
        if done.returncode:
            raise RuntimeError(f"{PROGRAM} failed with {done.returncode}: {done.stdout}{done.stderr}")
        return done.stdout, done.stderr, np.fromfile(answers, np.float32)


def read_said(parts):
    """What the program says of a run, in one text for each part: the times, the operations and what ran them, and the
    memory in MB. Each part loads the model again. The loads and first images are given by their median."""
    said = "\n".join(parts)

    def values(name, text=said):
        return [float(x) for x in re.findall(rf"^{name} ([\d.]+)", text, re.M)]

    runs = [values("run_ms", part) for part in parts]
    first, rest = [r[0] for r in runs], [x for r in runs for x in r[1:]]
    total = int(values("operations")[0])
    ran_on = {name: int(n) for n, name in re.findall(r"^ran_on (\d+) (.+)$", said, re.M)}
    r = {
        "images": len(first) + len(rest),
        "load, ms": round(statistics.median(values("load_ms")), 1),
        "first image, ms": round(statistics.median(first), 1),
        "each image, ms": round(statistics.median(rest or first), 1),
        "operations": total,
        "ran on": ran_on,
        "highest resident memory (VmHWM), MB": round(max(values("peak_kb")) / 1024),
        "memory at the end (PSS), MB": "dumpsys gave no total",
    }
    if pss := re.search(r"^meminfo\s+TOTAL PSS:\s+(\d+)", said, re.M) or re.search(
        r"^meminfo\s+TOTAL\s+(\d+)", said, re.M
    ):
        r["memory at the end (PSS), MB"] = round(int(pss[1]) / 1024)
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


def whole_photo(looks, images):
    """The time of a photo: each look of the detector and the image model both ways up, by the median of each run."""
    return round(sum(r["each image, ms"] for r in looks) + 2 * images["each image, ms"], 1)


def try_place(phone, place, a, photos, queries, cards, computer, size, r, save):
    """The whole way with the models on one place of the phone. Each model has a result of its own in r, saved as soon as
    it is there. computer: the corners and first cards found there, and the embeddings of the card images."""
    # The processor computes in 32 bits whatever it is asked.
    bits = a.bits if place == "gpu" else 32
    options = [f"precision={PRECISION[bits]}"] if place == "gpu" else []
    r["computes in"] = f"{bits} bits"

    def state():
        # Not worth losing the answers of a run that finished.
        try:
            return phone.state()
        except RuntimeError:
            return "unknown"

    def run(model, images, into):
        before = state()
        parts, answers, look = [], [], len(into) + 1
        try:
            for i in range(0, len(images), PART):
                said, log, got = phone.run(model, place, a.threads, images[i : i + PART], a.out, options)
                parts.append(said)
                answers.append(got)
                # Whole, as the phone may not be at hand again. The log says how LiteRT reached the GPU.
                name = f"{place}-{model}-{look}-{len(parts)}"
                system.write_text(a.out / f"said-{name}.txt", said)
                system.write_text(a.out / f"log-{name}.txt", log)
                got.tofile(a.out / f"answers-{name}.bin")
        finally:
            # What the parts before a failure gave stays in the report.
            if parts:
                into.append(read_said(parts) | {"before": before})
        into[-1]["after"] = state()
        answers = np.concatenate(answers).reshape(len(images), -1)
        if bad := int((~np.isfinite(answers)).any(1).sum()):
            raise RuntimeError(f"{bad} of {len(images)} answers aren't numbers")
        return answers

    def maps(views):
        cells = size // tc.STRIDE
        return run("corners.tflite", views, looks).reshape(len(views), 4, cells, cells)

    looks, embedded = [], []
    corners = r["corners.tflite"] = {"runs": looks}
    found = None
    try:
        found = corners_of(photos, size, maps)
        corners |= {
            "photos with a card found": sum(f is not None for f in found),
            "on the computer": sum(f is not None for f in computer["corners"]),
            "apart, share of the card's width": conv.corners_apart(computer["corners"], found),
        }
    except RuntimeError as e:
        corners["failed"] = str(e)
    save()
    images = r["cards.tflite"] = {"runs": embedded, "corners from": "the phone"}
    if found is None or not any(found):
        found, images["corners from"] = computer["corners"], "the computer, as the phone gave none"
    try:
        crops = [
            zs.to_tensor(zs.straighten(p, c)) for p, f in zip(photos, found) if f is not None for c in pp.upright(f)
        ]
        e = torch.from_numpy(run("cards.tflite", lr.pixels(torch.stack(crops)), embedded))
        sims = torch.nn.functional.normalize(e, dim=1) @ torch.from_numpy(computer["cards"]).T
        side = conv.judge(queries, cards, found, sims.numpy())
        images |= {
            "photos with another first card": [
                q["image"] for q, x, y in zip(queries, side["first"], computer["first"]) if x != y
            ],
            "right": int(side["top1"].sum()),
            "right on the computer": int(computer["top1"].sum()),
        }
    except RuntimeError as e:
        images["failed"] = str(e)
    # A whole photo has both looks, which a detector that found no card never got to.
    if len(looks) == 2 and images["corners from"] == "the phone" and "failed" not in images:
        r["each photo, ms"] = whole_photo(looks, embedded[0])
    save()


def stop(number, _):
    sys.exit(128 + number)


def arguments():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    where = ap.add_mutually_exclusive_group(required=True)
    where.add_argument("--phone", help="the number adb devices gives the phone; its owner has to agree first")
    where.add_argument("--here", action="store_true", help="try the script on this computer")
    where.add_argument("--prepare", action="store_true", help="only download and build")
    conv.add_models(ap)
    ap.add_argument(
        "--measured", type=Path, default=folders.of("converted_models"), help="converted_models.py's output"
    )
    ap.add_argument("--build", type=Path, default=folders.of("phone_check --prepare"), help="downloads and the program")
    ap.add_argument("--out", type=Path, help="a new folder for each measurement (default: phone or here)")
    ap.add_argument("--photos", type=int, default=100, help="how many photos of the check half")
    ap.add_argument("--place", choices=lr.PLACES, help="only the GPU or only the processor (default: both)")
    ap.add_argument("--bits", type=int, choices=PRECISION, default=32, help="what the GPU computes in")
    ap.add_argument("--threads", type=int, default=4, help="processor threads")
    a = ap.parse_args()
    a.out = a.out or Path(folders.of("phone_check --here" if a.here else "phone_check"))
    return a


def main():
    refuse_other_systems()
    a = arguments()
    report = a.out / "report.json"
    if not a.prepare and report.exists() and "chip" in ps.read_json(report)["where"]:
        sys.exit(f"{report} is what a phone gave: give another --out")
    if a.phone and any(a.out.glob("answers*")):
        sys.exit(f"{a.out} has the answers of another run: give another --out")
    if not a.prepare:
        models = conv.models_of(a)
        for path in (conv.corners_file(a.measured, COMPUTER), conv.images_file(a.measured, COMPUTER)):
            folders.refuse_missing(path, "converted_models.py", "--measured")
    a.build.mkdir(parents=True, exist_ok=True)
    download(a.build)
    program = build(a.build, a.here)
    if a.prepare:
        print(f"ready in {program}")
        return
    a.out.mkdir(parents=True, exist_ok=True)
    cards = zs.load_cards()
    queries, _ = ps.load_queries(a.data, tp.MIN_VISIBLE)
    conv.refuse_seen(a.corners, a.cards, a.data, queries, cards)
    found = conv.saved_corners(a.measured, COMPUTER, a.data, queries, models["corners.tflite"]["sha256"])
    hashes = ps.photo_hashes(a.data, queries)
    source = conv.images_source(hashes, found, models["cards.tflite"]["sha256"], conv.OWN, cards)
    signals = pp.load_signals(conv.images_file(a.measured, COMPUTER), source)
    judged = conv.judge(queries, cards, found, signals["images"])
    check = np.flatnonzero(~nr.tuning_half(queries))
    some = check[np.linspace(0, len(check) - 1, min(a.photos, len(check))).round().astype(int)]
    computer = {"corners": [found[i] for i in some], "cards": signals["cards"]}
    computer |= {k: judged[k][some] for k in ("first", "top1")}
    picked = [queries[i] for i in some]
    photos = list(cd.photos(a.data, picked))
    size = models["corners.tflite"]["settings"]["size"]
    files = [*program.iterdir(), *(a.models / name for name in models)]
    # Both would end the script without deleting the phone's folder. nohup ignores SIGHUP, and that stays.
    for s in (signal.SIGTERM, signal.SIGHUP):
        if signal.getsignal(s) != signal.SIG_IGN:
            signal.signal(s, stop)
    with Here(files) if a.here else Phone(a.phone, files) as phone:
        result = {"where": phone.about(), "photos": len(some), "threads": a.threads, "places": {}}

        def save():
            part = a.out / "report.json.part"
            system.write_text(part, json.dumps(result, indent=1))
            part.replace(report)

        # The GPU first, while the phone is cool.
        for place in [a.place] if a.place else reversed(lr.PLACES):
            r = result["places"][place] = {}
            try_place(phone, place, a, photos, picked, cards, computer, size, r, save)
    print(report.read_text(encoding="utf-8"))


if __name__ == "__main__":
    system.say_in_utf8()
    main()
