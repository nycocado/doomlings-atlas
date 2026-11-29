#!/usr/bin/env python3
"""Fetch every downloaded asset the generator needs into the ignored folders dl/ and blender_user/.

python3 download.py [--skip-mpfb]

Files already present are skipped, so it can be run again after a failure. Each source URL and licence is
written to dl/SOURCES.json. The MPFB extension is installed into the isolated Blender profile with scripts/bl.sh.
"""
import argparse, hashlib, json, os, subprocess, sys, urllib.request, zipfile

T = os.path.dirname(os.path.abspath(__file__))
DL = f"{T}/dl"
MPFB_DATA = f"{T}/blender_user/extensions/.user/user_default/mpfb/data"
API = "https://api.polyhaven.com/files/"
CC0 = "CC0-1.0"

HDRIS = ["comfy_cafe", "combination_room", "cloudy_vondelpark", "aft_lounge"]
# Poly Haven map name of each texture's diffuse map: fabric_pattern_07 has two colourways, the generator uses col_1.
TEXTURES = {"wood_table_worn": "Diffuse", "wood_table_001": "Diffuse", "laminate_floor_02": "Diffuse",
            "fabric_pattern_07": "col_1"}
MODELS = ["tea_set_01", "wine_bottles_01", "wooden_bowl_01", "stationery_supplies", "office_notepads",
          "binder_notebook", "food_apple_01", "lemon", "food_lime_01", "croissant", "carved_wooden_plate", "jug_01",
          "plastic_thermos", "round_spectacles", "digital_wrist_watch"]

MPFB_URL = ("https://extensions.blender.org/download/"
            "sha256:c075b3e9b94b8e5556a5f03f4653602d02ea306de08126e8f55ed6dee28a2dad/add-on-mpfb-v2.0.18.zip")
MPFB_SHA256 = "c075b3e9b94b8e5556a5f03f4653602d02ea306de08126e8f55ed6dee28a2dad"
PACKS = ["makehuman_system_assets", "skins01", "skins02"]

sources = []


def fetch(url, dest, md5=None, sha256=None):
    if os.path.exists(dest):
        return
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    print(f"  {url}", flush=True)
    tmp = dest + ".part"
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "doomlings-synth"})) as r, \
            open(tmp, "wb") as f:
        while chunk := r.read(1 << 20):
            f.write(chunk)
    for algo, want in (("md5", md5), ("sha256", sha256)):
        if want:
            with open(tmp, "rb") as f:
                got = hashlib.file_digest(f, algo).hexdigest()
            if got != want:
                os.remove(tmp)
                sys.exit(f"{dest}: {algo} {got}, expected {want}")
    os.replace(tmp, dest)


def files(asset):
    with urllib.request.urlopen(urllib.request.Request(API + asset, headers={"User-Agent": "doomlings-synth"})) as r:
        return json.load(r)


def record(path, url, licence, page):
    sources.append({"path": os.path.relpath(path, T), "url": url, "licence": licence, "page": page})


def polyhaven():
    print("Poly Haven HDRIs (2k)")
    for a in HDRIS:
        f = files(a)["hdri"]["2k"]["hdr"]
        fetch(f["url"], f"{DL}/hdri/{a}.hdr", md5=f["md5"])
        record(f"{DL}/hdri/{a}.hdr", f["url"], CC0, f"https://polyhaven.com/a/{a}")
    print("Poly Haven textures (2k: diffuse, roughness, normal GL)")
    for a, diffuse in TEXTURES.items():
        d = files(a)
        for key, suffix in ((diffuse, "diff"), ("Rough", "rough"), ("nor_gl", "nor")):
            f = d[key]["2k"]["jpg"]
            fetch(f["url"], f"{DL}/tex/{a}_{suffix}.jpg", md5=f["md5"])
            record(f"{DL}/tex/{a}_{suffix}.jpg", f["url"], CC0, f"https://polyhaven.com/a/{a}")
    print("Poly Haven models (glTF, 1k textures)")
    for a in MODELS:
        g = files(a)["gltf"]["1k"]["gltf"]
        fetch(g["url"], f"{DL}/models/{a}/{a}_1k.gltf", md5=g["md5"])
        for rel, f in g.get("include", {}).items():
            fetch(f["url"], f"{DL}/models/{a}/{rel}", md5=f["md5"])
        record(f"{DL}/models/{a}", g["url"], CC0, f"https://polyhaven.com/a/{a}")


def mpfb():
    print("MPFB 2.0.18 extension")
    z = f"{DL}/mpfb/mpfb.zip"
    fetch(MPFB_URL, z, sha256=MPFB_SHA256)
    record(z, MPFB_URL, "GPL-3.0 (code); its output is CC0", "https://extensions.blender.org/add-ons/mpfb/")
    if not os.path.isdir(os.path.dirname(MPFB_DATA)):
        subprocess.run([f"{T}/scripts/bl.sh", "--command", "extension", "install-file", "-r", "user_default", "-e", z],
                       check=True)
    print("MakeHuman asset packs")
    for p in PACKS:
        url = f"https://files.makehumancommunity.org/asset_packs/{p}/{p}_cc0.zip"
        z = f"{DL}/mpfb/{p}.zip"
        fetch(url, z)
        record(z, url, CC0, "https://static.makehumancommunity.org/assets/assetpacks.html")
        if not os.path.exists(f"{MPFB_DATA}/packs/{p}.json"):
            with zipfile.ZipFile(z) as zf:
                zf.extractall(MPFB_DATA)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-mpfb", action="store_true", help="only the Poly Haven assets (no Blender needed)")
    a = ap.parse_args()
    polyhaven()
    if not a.skip_mpfb:
        mpfb()
    os.makedirs(DL, exist_ok=True)
    with open(f"{DL}/SOURCES.json", "w") as f:
        json.dump(sources, f, indent=1)
    print(f"done, sources in {os.path.relpath(DL, T)}/SOURCES.json")


main()
