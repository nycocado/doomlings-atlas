#!/usr/bin/env python3
"""Fetch every downloaded asset the generator needs into the ignored folders dl/ and blender_user/.

python3 download.py [--skip-mpfb]

Files already present are skipped, so it can be run again after a failure. Each source URL and license is
written to dl/SOURCES.json. The MPFB extension is installed into the isolated Blender profile with scripts/bl.py.
"""

import argparse
import hashlib
import json
import os
import subprocess
import sys
import urllib.request
import zipfile

T = os.path.dirname(os.path.abspath(__file__))
DL = f"{T}/dl"
MPFB_VERSION = "2.0.18"
MPFB_EXT = f"{T}/blender_user/extensions/user_default/mpfb"
# Written once Blender has installed it, so a cut-off install is done again. Outside the extension's folder, which
# Blender replaces.
MPFB_DONE = f"{T}/blender_user/.mpfb-{MPFB_VERSION}.done"
MPFB_DATA = f"{T}/blender_user/extensions/.user/user_default/mpfb/data"
API = "https://api.polyhaven.com/files/"
CC0 = "CC0-1.0"

HDRIS = ["comfy_cafe", "combination_room", "cloudy_vondelpark", "aft_lounge"]
# Poly Haven map name of each texture's diffuse map: fabric_pattern_07 has two colorways, the generator uses col_1.
TEXTURES = {
    "wood_table_worn": "Diffuse",
    "wood_table_001": "Diffuse",
    "laminate_floor_02": "Diffuse",
    "fabric_pattern_07": "col_1",
}
MODELS = [
    "tea_set_01",
    "wine_bottles_01",
    "wooden_bowl_01",
    "stationery_supplies",
    "office_notepads",
    "binder_notebook",
    "food_apple_01",
    "lemon",
    "food_lime_01",
    "croissant",
    "carved_wooden_plate",
    "jug_01",
    "plastic_thermos",
    "round_spectacles",
    "digital_wrist_watch",
]

MPFB_URL = (
    "https://extensions.blender.org/download/"
    "sha256:c075b3e9b94b8e5556a5f03f4653602d02ea306de08126e8f55ed6dee28a2dad/add-on-mpfb-v2.0.18.zip"
)
MPFB_SHA256 = "c075b3e9b94b8e5556a5f03f4653602d02ea306de08126e8f55ed6dee28a2dad"
PACKS = {
    "makehuman_system_assets": "b542127a8e25547c7c29c19f2d1d2adb9a664c80396ecd694095dbc8028a0107",
    "skins01": "7495ab99287053bd19ff1636114e64b608994d9f7437fea6cc75ea387f96dba9",
    "skins02": "1613f1ef3afca53094511d26620ed7cf1d2dedc29ed3d384d60bdebe250698ae",
}
PACKS_PAGE = "https://static.makehumancommunity.org/assets/assetpacks.html"

sources = {}


class Failure(Exception):
    pass


def open_url(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "doomlings-synth"}))


def fetch(url, dest, md5=None, sha256=None):
    if os.path.exists(dest):
        return
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    print(f"  {url}", flush=True)
    tmp = dest + ".part"
    try:
        with open_url(url) as r, open(tmp, "wb") as f:
            while chunk := r.read(1 << 20):
                f.write(chunk)
    except OSError as e:
        raise Failure(f"{url}: {e}")
    for algo, want in (("md5", md5), ("sha256", sha256)):
        if want:
            with open(tmp, "rb") as f:
                got = hashlib.file_digest(f, algo).hexdigest()
            if got != want:
                os.remove(tmp)
                raise Failure(f"{algo} {got}, expected {want}")
    os.replace(tmp, dest)


def files(asset):
    try:
        with open_url(API + asset) as r:
            return json.load(r)
    except (OSError, ValueError) as e:
        raise Failure(f"Poly Haven API: {e}")


def record(path, url, license, page):
    rel = os.path.relpath(path, T)
    sources[rel] = {"path": rel, "url": url, "license": license, "page": page}


def hdri(a):
    f = files(a)["hdri"]["2k"]["hdr"]
    fetch(f["url"], f"{DL}/hdri/{a}.hdr", md5=f["md5"])
    record(f"{DL}/hdri/{a}.hdr", f["url"], CC0, f"https://polyhaven.com/a/{a}")


def texture(a, diffuse):
    d = files(a)
    for key, suffix in ((diffuse, "diff"), ("Rough", "rough"), ("nor_gl", "nor")):
        f = d[key]["2k"]["jpg"]
        fetch(f["url"], f"{DL}/tex/{a}_{suffix}.jpg", md5=f["md5"])
        record(f"{DL}/tex/{a}_{suffix}.jpg", f["url"], CC0, f"https://polyhaven.com/a/{a}")


def model(a):
    g = files(a)["gltf"]["1k"]["gltf"]
    root = os.path.realpath(f"{DL}/models/{a}")
    fetch(g["url"], f"{root}/{a}_1k.gltf", md5=g["md5"])
    for rel, f in g.get("include", {}).items():
        dest = os.path.realpath(os.path.join(root, rel))
        if os.path.commonpath([root, dest]) != root:
            raise Failure(f"include {rel!r} resolves outside {root}")
        fetch(f["url"], dest, md5=f["md5"])
    record(root, g["url"], CC0, f"https://polyhaven.com/a/{a}")


def pack_url(p):
    return f"https://files.makehumancommunity.org/asset_packs/{p}/{p}_cc0.zip"


def mpfb():
    z = f"{DL}/mpfb/mpfb.zip"
    fetch(MPFB_URL, z, sha256=MPFB_SHA256)
    if not (os.path.exists(MPFB_DONE) and os.path.isdir(MPFB_EXT)):
        subprocess.run(
            [
                sys.executable,
                f"{T}/scripts/bl.py",
                "--command",
                "extension",
                "install-file",
                "-r",
                "user_default",
                "-e",
                z,
            ],
            check=True,
        )
        open(MPFB_DONE, "w").close()


def pack(p):
    z = f"{DL}/mpfb/{p}.zip"
    fetch(pack_url(p), z, sha256=PACKS[p])
    done = f"{MPFB_DATA}/packs/.{p}.done"  # written once the whole zip is out, so a cut-off run unpacks it again
    if not os.path.exists(done):
        with zipfile.ZipFile(z) as zf:
            zf.extractall(MPFB_DATA)
        open(done, "w").close()


def step(asset, fn, *args):
    try:
        fn(*args)
    except Failure as e:
        sys.exit(f"{asset}: {e}")
    except (KeyError, TypeError) as e:
        sys.exit(f"{asset}: unexpected API response ({e!r})")
    except (OSError, zipfile.BadZipFile, subprocess.CalledProcessError) as e:
        sys.exit(f"{asset}: {e}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-mpfb", action="store_true", help="only the Poly Haven assets (no Blender needed)")
    a = ap.parse_args()
    # The MPFB entries are constants, so SOURCES.json lists them even with --skip-mpfb.
    record(
        f"{DL}/mpfb/mpfb.zip",
        MPFB_URL,
        "GPL-3.0 (code); its output is CC0",
        "https://extensions.blender.org/add-ons/mpfb/",
    )
    for p in PACKS:
        record(f"{DL}/mpfb/{p}.zip", pack_url(p), CC0, PACKS_PAGE)
    print("Poly Haven HDRIs (2k)")
    for x in HDRIS:
        step(x, hdri, x)
    print("Poly Haven textures (2k: diffuse, roughness, normal GL)")
    for x, diffuse in TEXTURES.items():
        step(x, texture, x, diffuse)
    print("Poly Haven models (glTF, 1k textures)")
    for x in MODELS:
        step(x, model, x)
    if not a.skip_mpfb:
        print(f"MPFB {MPFB_VERSION} extension")
        step("mpfb", mpfb)
        print("MakeHuman asset packs")
        for p in PACKS:
            step(p, pack, p)
    os.makedirs(DL, exist_ok=True)
    with open(f"{DL}/SOURCES.json", "w") as f:
        json.dump(list(sources.values()), f, indent=1)
    print(f"done, sources in {os.path.relpath(DL, T)}/SOURCES.json")


main()
