# Synthetic Photo Generator

Renders fake but physically plausible phone photos of Doomlings cards, each with exact labels, to train the card scanner (phase 5 of the [ROADMAP](../../ROADMAP.md)). Why it exists: [ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md).

The synthetic photos are for **training** the card scanner. How well the scanner works is **evaluated** on real photos only: measuring on synthetic images misleads, because the model learns the generator's habits. The maintainer's real photos are evaluation only, never training, and no real photo is ever committed ([ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md)).

## The Assets

The images it renders contain card art, © Doomlings LLC and used with permission by Doomlings Atlas only ([Doomlings Assets](../../CONTRIBUTING.md#doomlings-assets)). The output (`out/`) never goes into git or anywhere public. The card art is read in place from `assets/doomlings/`, never copied. The downloaded assets are CC0 or GPL and are fetched again by `download.py` instead of being committed.

## Layout

| Path                      | What it is                                                                                                                                      |
| ------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------- |
| `scripts/scene.py`        | The Blender scene: card, mat, table, light, camera, the three scenes and the labels.                                                            |
| `scripts/table.py`        | The game around the player, shared by the three scenes: table, chairs, the other players' mats, the central mat, stray cards, objects and arms. |
| `scripts/clutter.py`      | Everyday objects (drinks, phone, game box, score paper, snacks) and the 2D geometry that places them.                                           |
| `scripts/mh_hand.py`      | The hand holding the card (MakeHuman/MPFB), with the whole arm solved.                                                                          |
| `scripts/draws.py`        | The choices drawn on their own for each photo: light, surface, playmat, shot.                                                                   |
| `scripts/phone_cam.py`    | The phone-camera pass (host Python).                                                                                                            |
| `scripts/batch.py`        | A training batch for a fixed time, resumable.                                                                                                   |
| `scripts/overlay.py`      | Draws the labels on the photo, for checking.                                                                                                    |
| `scripts/check_labels.py` | Checks every label against the format and the photos (standard library only).                                                                   |
| `scripts/sheet.py`        | A contact sheet of many images, with optional real photos in the first row.                                                                     |
| `scripts/bl.py`           | Finds Blender and runs it headless with an isolated profile.                                                                                    |
| `download.py`             | Fetches every downloaded asset.                                                                                                                 |
| `tests/`                  | Tests of the label check, the draws and resuming a batch (standard library only).                                                               |
| `ruff.toml`               | The lint and format rules; `requirements-lint.txt` pins ruff.                                                                                   |
| `LABELS.md`               | Card geometry, the points circle position and the label format.                                                                                 |
| `dl/`                     | Downloaded assets, ignored by git; `dl/SOURCES.json` lists each one's URL and license.                                                          |
| `blender_user/`           | The isolated Blender profile with MPFB and its asset packs, ignored by git.                                                                     |
| `.venv/`                  | Host Python with numpy, OpenCV and Pillow, ignored by git.                                                                                      |
| `out/`                    | `raw`, `final`, `labels` and `overlay`: clean render, phone photo, JSON labels and the check overlay, ignored by git.                           |
| `real/`                   | Real photos of games, for evaluation and comparison only, ignored by git.                                                                       |

## Setup

The generator runs on Linux, Windows and macOS. CI renders a scene B photo on the CPU on all three (`.github/workflows/synth.yml`); the maintainer renders on Linux with an NVIDIA GPU. GPUs on Windows and macOS, and AMD, Intel and Apple GPUs, are supported through Blender's own APIs but untested.

- **Blender 5.3**, installed natively ([blender.org](https://www.blender.org/download/)) or as a Flatpak (`flatpak install flathub org.blender.Blender`). Install it first, before `download.py`, which installs MPFB through it.
- **Finding Blender:** `scripts/bl.py` runs the executable at `SYNTH_BLENDER` if it is set, else `blender` on the `PATH`, else a native install in the usual place (`Blender Foundation\Blender *` in `Program Files` or `%LOCALAPPDATA%` on Windows, `/Applications` or `~/Applications` on macOS, `/opt/blender*` or `~/blender*` on Linux), else the Flatpak. A native Blender on the `PATH` or in an install folder that isn't 5.3 is skipped, with a message; one given by `SYNTH_BLENDER` only gets a warning. It points `BLENDER_USER_RESOURCES` at `blender_user/`, so it never touches your own Blender; for the Flatpak it also grants this folder and the repo's `assets/` (read only).
- **Device:** Cycles takes the first device the machine has, in this order: OptiX, CUDA, HIP, oneAPI, Metal, then the CPU. `SYNTH_DEVICE` forces one (`OPTIX`, `CUDA`, `HIP`, `ONEAPI`, `METAL` or `CPU`); a device Blender can't find stops the render. The CPU renders the same images, only slower.
- **Denoiser:** OpenImageDenoise on every device. The OptiX denoiser fails inside the Flatpak ("Failed to create OptiX denoiser").
- **Host Python 3.11 or newer** for `download.py` (standard library only) and, in a venv, numpy, OpenCV and Pillow for the phone-camera pass. Blender's own Python has only numpy.

From `tools/synth`:

```sh
python3 download.py                      # about 1.2 GB into dl/ and blender_user/
python3 -m venv .venv                    # or: uv venv -p /usr/bin/python3
.venv/bin/pip install -r requirements.txt
```

`download.py` fetches the Poly Haven HDRIs, textures and models, the MPFB 2.0.18 extension (installed into `blender_user/` with `bl.py`) and the MakeHuman asset packs, which it unpacks into `blender_user/extensions/.user/user_default/mpfb/data`. MPFB looks for its packs there, not in `blender_user/mpfb/data`. Files already present are skipped and an install of MPFB cut off halfway is done again, so it can be run again after a failure; `--skip-mpfb` fetches only the Poly Haven assets.

## How to Run

From `tools/synth`. On Windows, run the commands with `python` and `.venv\Scripts\python`. Each render prints the Blender (`BLENDER ...`) and the device (`DEVICE ...`) it uses, and `batch.py` logs both.

First check, one image of each scene:

```sh
for s in A B C; do python3 scripts/bl.py -P scripts/scene.py -- --scene $s --start 0 --count 1 --samples 16; done
.venv/bin/python scripts/phone_cam.py --all
```

Each scene writes `out/final/<s>_000.jpg` and `out/labels/<s>_000.json` (`a_000`, `b_000`, `c_000`). A full run:

```sh
python3 scripts/bl.py -P scripts/scene.py -- --scene A --start 0 --count 12 --samples 128
.venv/bin/python scripts/phone_cam.py --all
.venv/bin/python scripts/overlay.py --all
.venv/bin/python scripts/sheet.py --out out/sheet.jpg --cols 4 --width 2400 -- "out/final/a_*.jpg"
```

- `--scene`: `A` (a card held in a hand), `B` (a card on the table) or `C` (trait piles on mats).
- `--start`/`--count`: the image indices. The same index always gives the same photo, and different batches don't repeat. The light, the surface, the playmat and the kind of shot are each drawn on their own from it (`draws.py`), so none follows another.
- `--seed`: changes the whole draw.
- `--samples`: 32 to 48 to iterate, 128 for the final version, 16 for a quick check.
- `--views` (refused without `--scene C`): the same table from several angles, below.
- `FLASH=1` in the environment forces the phone flash, for tests.

### A Training Batch

```sh
.venv/bin/python scripts/batch.py --hours 2
```

Each round renders a few images of every scene (8 of A, 6 of B, 4 of C and 1 table of C with `--views`), turns the raw renders into phone photos and deletes the raws, so a run stopped at any point loses only what it was rendering. To resume, run it again: leftover raws from a cut-off run are finished, what is left of a photo, a label or a `--views` table cut off halfway is deleted and rendered again (a finished photo that lost its label is kept, and the label check reports it), and each scene continues from its first missing number, from 1000 (5000 for `--views` tables), clear of the small sample batches below them. A Python error inside Blender stops the batch with its traceback. Any other crash of Blender stops it only if that round finished no photo of the scene; otherwise it is logged and the batch goes on from the photo that failed. The batch refuses to start when the photos are there without any label, or when a label can't be read. At the end it runs the label check and exits non-zero if it finds a problem.

### Checking the Labels

```sh
python3 scripts/check_labels.py
```

It reads every label in `out/labels` and prints one line per problem, then a summary, and exits non-zero on any problem: a card without exactly 4 corners, a visible points circle whose center is outside the image (a circle of a card partly out of frame is not visible, so it may be outside), an image size other than 1500 × 2000 or 2000 × 1500, a label without its photo in `out/final`, a photo without a label, a `--views` table with a view missing, and two loose cards of scene B that overlap at the same height (or without a `height_mm`, as in photos from before it existed). It also prints how often each light and playmat appears by kind of photo (scene and shot), and a kind with 30 photos or more and fewer than two lights or two playmats is a problem. Tables from before the `views` field are listed, since nothing tells whether all their views are there. `--root` points it at another folder holding an `out/`. CI runs it after the scene B render.

## Lint and Tests

`python3 -m unittest discover -s tests` runs the tests; CI runs them too. CI also checks the scripts with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. From `tools/synth`:

```sh
.venv/bin/pip install -r requirements-lint.txt
.venv/bin/ruff check . && .venv/bin/ruff format --check .   # ruff format . applies the format
```

## The Scenes

### Around Them: the Game (`table.py`)

All three scenes take place in the middle of a game, built from the patterns of real photos (without copying their table, objects or people):

- **Players:** 3 to 6. The player taking the photo (index 0) sits on the near long side; the others on the long sides and the ends, each mat facing its owner (those at the ends turned 90°), off by a few degrees and centimeters. Neighboring mats are pushed apart until they just touch.
- **Table:** sized to the arrangement, tight (4 in 10, mats touching) or roomy, with legs and a wood or laminate floor. The top uses the drawn surface, at the same scale as before.
- **Central mat** (56 × 28 cm, like the others), in the back row or, on wide tables, between the rows: the draw pile and the age deck face down in their spaces, the current Age sometimes face up on top, 0 to 3 Catastrophes in the eras and a messy discard pile.
- **The other players' trait piles:** the same rule as scene C, 2 to 5 colors of 1 to 8 cards (mode 3), sometimes past the edge, Gene Pool, dominants; sometimes reversed.
- **No mats** (12% of tables): the same arrangement straight on the table, the player's own cards included, in every scene.
- **Stray cards:** 0 to 3 per table next to a mat, face up or a small face-down stack (a hand put down on the table).
- **Chairs:** upholstered, in varied fabrics and legs, pulled out at different angles; none where the photographer is. Thin wooden or plastic chairs looked like loose planks and were removed.
- **Objects near the lens:** none closer than 35 cm to the camera (in plan), or it becomes a dark smudge over the photo.
- **Objects:** 3 to 10 in the free gaps of the table, never on cards or mats: those of `clutter.py`, phones with cases (clear, sometimes with a magnetic ring, or colored), an open laptop, tokens and coins (these may lie on a mat), small tubes (lip balm, glue) and sometimes a charger cable from the edge to a phone. Tall objects never stand between the camera and the target.
- **Other players' arms:** 0 to 2 per image, forearm and hand resting on the table, built with the same MPFB skeleton as scene A (fingers slightly bent, palm down, elbow solved), with drawn skin and body, long sleeves (sometimes rolled up), short or none. They are only added when the shoulder (where the arm is cut) is out of frame and the arm at least 50 cm from the camera.

### C: Trait Piles on a Mat

- **Mat:** one of the 6 player playmats, 56 × 28 cm, rubber with a matte fabric top.
- **Layout measured on the mat itself:** 5 columns one card wide, with 8 bands of about 3.1 cm, the Gene Pool area in the top right corner and the two dominant spaces at the bottom right.
- **Stacking** (`table.fill_mat`, the same as for the other players): one column per color. Each new card goes on top and further from the player, leaving the bottom band of the previous one visible, with its points circle. It is the rulebook's rule: "overlap cards of the same color with the point value revealed". Two-color traits go into the column of their first color.
- **Natural mess:** a step between cards of 0.85 to 1.25 bands, misaligned by ±4 mm and ±3°.
- **Variations:**
  - a column of 8 cards running past the edge of the mat (one image in 3);
  - a reversed pile, with the names showing (one in 4);
  - no mats (the tables without mats, above).
- **Camera**, drawn for each photo:
  - **whole table** (`overview`, 2 in 8): someone standing at one of the seats, the phone 0.8 to 1.5 m above the table (by its size), looking at the center;
  - **another player's mat** (`neighbour`, 2 in 8), from the next seat, 35 to 60 cm high;
  - **close-up of the columns** (`close`, 2 in 8);
  - **the player's own mat from their seat** (`seat`, 1 in 8);
  - **the player's own mat from above** (`above`, 1 in 8).

### C with `--views`: One Table from Several Angles

To compare the score read from a photo of the whole table with the one read mat by mat. Each index builds and arranges a table once (same arrangement, cards, objects and light) and photographs it from several cameras, all landscape:

- 1 or 2 photos of the **whole table**, as in scene C's overview;
- one photo **per mat**, of each player and of the central mat, from the owner's seat (`seat`) or just above it (`above`), with the owner's edge at the bottom and the mat filling most of the frame.

```sh
python3 scripts/bl.py -P scripts/scene.py -- --scene C --views --start 0 --count 3 --samples 128
```

- **Output:** `c_<index>_v<k>`, with `v0` (and sometimes `v1`) the whole table, then the mats.
- **Labels:** the same fields, plus `group` and `view_of` ([LABELS](LABELS.md)); `shot` is `overview`, `seat` or `above`.
- **No flash:** a flash belongs to one camera, and the table's light must be the same in every view.
- **For every camera:** no object closer than 35 cm to any lens nor tall in front of any target, no chair where there is a camera, arms only with the shoulder out of every frame. With a camera at every seat, few arms or chairs are left in this mode.

### B: a Card on the Table

- **Scene:** one card on the mat or the table, with another, different card nearby and the draw pile; the game around it. The mat is under them in about 44% of the photos: half of those on tables with mats, never on a table without them.
- **Overlaps:** the two cards may overlap, one lying on top of the other, either one; the draw pile lies on top of whatever it overlaps.
- **Camera:** 22 to 38 cm away, tilted 0 to 40°.

### A: a Card Held in a Hand

- **Background:** the player's own mat with their trait pile (labelled) and the game around it.
- **The person:** seated, the phone in front of the chest and the card 20 to 36 cm beyond it, within arm's reach, turned towards the phone by up to 25° and upright in the photo.
- **The card is at least 15 cm above the table**, and the phone 30 to 48 cm high, tilted 10 to 45°.
- **Two finger setups:**
  - `key`: the hand in a loose fist, the back of the card resting on the side of the index finger;
  - `support`: the index and middle fingers stretched behind the card, their knuckles bent 70 to 90°, and the ring and little fingers tucked into the palm.

  In both, the thumb lies on the face, slightly bent (about 14° and 22° in its last two joints).

- **Three placement styles:**
  - `edge`: the hand beside the long edge, the thumb pointing up and inwards;
  - `art`: the hand below the card, the thumb climbing the art, always `key`;
  - `points`: the left hand at the bottom left corner, the thumb 9 to 15 mm from the edges, over the points circle.

  `edge` and `points` draw `key` or `support` half and half.

- **Arm:** the solver penalizes a forearm that doesn't rise to the card from a lower elbow, so the arm always comes in from below or from the lower side.
- **Skin:** MPFB's skin material scattered light 10 cm under the surface, under a clear coat, which looked like wax. Now the scattering is 8 mm, without coat, with roughness 0.52 to 0.64 and stronger pores.
- **Recomposing:** the composition is redone (up to 10 times) when the card is less than 55% visible or when the arm can't reach it or would end in an impossible pose.

## Components

- **Card:** a 63 × 88 × 0.3 mm slab. The rounded corners (3 mm) come from a transparency mask in the material, computed in object coordinates. The gloss is a coat layer, and the edge is matte paper. Held cards may bend slightly.
- **Draw pile:** built card by card, each off by tenths of a millimetre and the odd one further, which gives the layered edges of a real deck.
- **Light:** 4 HDRIs: night with a yellow lamp (plus a warm point light over the table), a living room by day, outdoors in the shade, and hard light (plus a small sun that makes the gloss shine). Rotation and strength are drawn.
- **Tables:** two woods, laminate, black plastic and a checked tablecloth, with texture scales matched to real objects (checks of 2 to 3 cm).
- **Camera:** 26 mm equivalent, 36 mm sensor, f/7 to f/11 (the depth of field of a phone sensor at f/1.8), focus on the target and a 1 cm near clip.
- **Phone look:** Blender renders with AgX in the "AgX - Punchy" look (plain AgX washes out light colors like film). `phone_cam.py` adds the phone's tone processing: HDR that lifts the shadows (60% of photos), an S contrast curve and higher saturation, a bit more on dull colors. Each image's seed comes from its name (crc32), so the result is the same on every run.
- **Phone flash:** in 45% of the night scene's photos and 12% of the others. A tiny LED beside the lens, giving hard shadows and a strong highlight on the gloss; the room gets darker, as when the phone exposes for the flash. The label records `flash`.
- **Objects (`clutter.py`), placed by `table.py`:**
  - CC0 models from Poly Haven (cup with saucer, bottle, bowl, plate with croissant, pens, notepads, binder, fruit, jug, thermos, glasses, watch);
  - objects built in code (mug, glass with a drink, unbranded can, phone, coaster, score paper with pen): Poly Haven has no modern mug, drinking glass, soda can or smartphone;
  - the game box as a plain box without art (14.5 × 10.5 × 5 cm, an estimate);
  - rarely, the photographer's shadow (a body behind the camera, invisible to it).
- **Phone camera (`phone_cam.py`):** white balance, exposure, brightness-dependent noise followed by denoising, motion or focus blur, oversharpening, vignetting, chromatic aberration of up to 1 px and JPEG at 70 to 92 (sometimes twice). It never moves, crops or resizes pixels, so the labels stay valid.
- **Hand (`mh_hand.py`):**
  - **Body:** created for each image by MPFB, with drawn gender, age, weight, muscle and height, natural light, medium or dark skin, and the default skeleton (3 phalanges per finger).
  - **Fingers:** bend on a shared anatomical axis, taken from the rest mesh.
  - **Thumb:** fitted by an optimizer over its 5 joints until the skin touches the face.
  - **Arm:** shoulder, elbow and wrist solved analytically within anatomical limits.
  - **Mesh:** the arm is kept up to the shoulder, with the cut out of frame.

## Cards

Every set in the repo. The trait piles (scene C) use traits of every set. Scenes A and B use any card type: traits, Ages, Catastrophes, Trinkets, Treasures, Merchants and Meanings of Life. Gene Pools exist only in Classic.

## Photo Orientation

To look up a card, people hold the phone upright; to fit a mat or the table, they turn it sideways. Scenes A and B come out portrait (1500 × 2000) in 85% of images, and scene C landscape (2000 × 1500) in 85%. The rest take the other orientation, so the model doesn't depend on it. The draw is per image and independent of the rest of the scene.

## Labels

Each image's label says the kind of photo in `shot`, so accuracy can be measured separately for the whole table and per mat, and `points_circle.radius_px` measures how much detail each card has in the photo. Per card: its id, 4 corners, visible fraction, points circle, whether a hand covers it, face up or down and its owner. The full format is in [LABELS.md](LABELS.md).

## Decisions and Why

- **Blender with path tracing, not 2D compositing:** shadows between stacked cards, reflections on the gloss and bounced light come from physics, not tricks.
- **Synthetic data, not hand-annotated photos:** the label comes free and exact, and every card times every variation becomes thousands of images.
- **The repo's own assets:** the card images and the playmats, which give the exact geometry of the play layout.
- **MakeHuman/MPFB for the hand**, after two bad attempts (below): it has a real skeleton, textured skin and a CC0 output.

## Bugs Fixed

Each of these is easy to bring back:

- **Corner mask with the Z sign flipped:** cards and mat were fully transparent.
- **Side faces exactly on the mask's edge:** the draw pile was hollow. Fixed with a 0.1 mm tolerance.
- **Card side smoothed together with the face:** the card looked beveled and puffed up. The side now has flat shading.
- **Checked tablecloth at the wrong scale:** 10 cm squares.
- **Points circle position eyeballed at (0.157, 0.878):** 3.5% of the width too far left. Measured with Hough circles on every trait of every set, it is the same on all: (0.193, 0.866), radius 0.125 of the width.
- **Phone-camera seed from `hash()`:** Python randomizes the hash on every run, so the same image came out different each time. It is crc32 of the name now.
- **Mat shining like plastic:** the specular was lowered.
- **Draw pile as a single striped block:** it looked like a brick, and was rebuilt card by card.
- **Scene C framed too far away:** real photos are close-ups.
- **Default near clip of 10 cm:** an arm near the camera showed its own inside as a black smudge.
- **Cards upside down in the hand.**
- **`location` has no effect on `matrix_world` until Blender's next update:** `clutter.py` read the stale matrix and moved the object on top of it, so the box lid, the mug's liquid and the phone's camera went back to the object's origin. `bounds`, `footprint` and `move` now update the scene first.
- **Shadow body around the camera:** invisible to the camera, but the label rays hit it and gave 0% visibility. It now stands behind it.
- **Scene B's two cards at the same height:** where they overlapped, each showed through the other and the label called covered parts visible. One now lies on the other, and `check_labels.py` looks for it.
- **Light, mat and shot from the index modulo small numbers:** they followed each other, so every close-up had the same light. `draws.py` draws each on its own.
- **Decks sunk into tables without mats:** the central piles were lowered again for every mat after the central one.
- **Blender exits with 0 after a Python exception:** `bl.py` passes `--python-exit-code`.
- **Mats turned a few degrees cut into each other at the corners:** they are now pushed apart until they just touch.
- **Hand:**
  1. _Human Base Meshes_ (Blender Studio), without a skeleton, deformed by hand: waxy look, pinched joints and the arm coming in from above.
  2. MPFB with hand-picked angles: the fingers bent on a local axis 35° off the real joint (fanning out), the card was fitted into an open hand (palm to the camera) and the arm was the rest pose turned as a block.
  3. Redone with anatomical bending, the key grip, thumb optimization and a solved arm. Approved.
  4. Thumb slightly bent (it was straight before, because it stretched to a fixed point on the index finger; now the target is any skin of the index or middle finger the card rests on), the `support` grip, the arm always from below and skin without the waxy look.
  5. A card floating over an open hand, in `support` with the `edge` style: for the tucked fingers to fit below the edge, the thumb was put a few millimeters from the foot of the card, and the index and middle fingers ended up off it, with nothing requiring them to be behind. Now a grip only counts if at least 85% of the skin the card rests on (the two outer phalanges) is behind the card; the `support` placement search is wider and, if nothing fits, the last attempt is always `key`. Also: in the `art` style the thumb now leans inwards (straight up before, which needed the card turned past its limit and used up the recompositions, letting a strained wrist through); the card may turn up to 38° when the wrist needs it, at a cost, and scene A recomposes up to 10 times.

## Performance

On a mid-range laptop GPU (RTX 4060 Laptop), 2000 × 1500, 128 samples:

- **Scene B:** about 15 s per image, with the game around it.
- **Scene C:** about 17 s (building the table, labelling up to 80 cards and each background arm, about 1 s each).
- **Scene A:** about 23 s, with the recompositions; creating and posing the hand takes about 1 s.

## Known Limitations

- **New, perfect cards:** no wear, dirt or marks.
- **Table:** the game box has no art; the other players are only arms resting on the table (no torso, no hands on a chair back, nobody standing); whole-table photos are always landscape, although most real ones are portrait.
- **Hand:**
  - `support` is rare (about 1 in 12 images): the `art` style only uses `key`, and the resting check discards many `support` grips, above all in the `points` style;
  - the thumb sometimes climbs a third of the card, more than "near the edge";
  - in `support`, a tucked finger can stay too straight below the card.
- **Backs:** only Classic's back images exist (traits and Ages); the draw pile always uses the trait back.
- **GPUs other than NVIDIA on Linux** are untested (see [Setup](#setup)).
- **Domain gap:** however plausible, these are not photos, so the scanner must be evaluated on real ones.

## Sources (Fetched by `download.py`)

- **HDRIs, Poly Haven (2k, CC0):** `comfy_cafe`, `combination_room`, `cloudy_vondelpark`, `aft_lounge`, from `https://api.polyhaven.com/files/<id>`.
- **Textures, Poly Haven (2k diffuse, roughness and GL normal, CC0):** `wood_table_worn`, `wood_table_001`, `laminate_floor_02`, `fabric_pattern_07` (its diffuse is `col_1`).
- **Models, Poly Haven (glTF with 1k textures, CC0):** `tea_set_01` (`cup_small_01`, `saucer_circular_03`), `wine_bottles_01` (one bottle), `wooden_bowl_01` (scaled 0.5 to 0.65), `stationery_supplies` (pens, pencils), `office_notepads` (`sticky_stack`, `note_stack`, `yellow_pad`), `binder_notebook` (`binder_notebook_closed`), `food_apple_01`, `lemon`, `food_lime_01`, `croissant` (scaled 0.75), `carved_wooden_plate` (scaled 0.8), `jug_01` (scaled 0.8), `plastic_thermos`, `round_spectacles`, `digital_wrist_watch`.
- **MPFB 2.0.18:** [extensions.blender.org/add-ons/mpfb](https://extensions.blender.org/add-ons/mpfb/) (the code is GPL-3.0; what it generates is CC0).
- **MakeHuman asset packs (CC0):** `makehuman_system_assets`, `skins01`, `skins02`, from `https://files.makehumancommunity.org/asset_packs/<pack>/<pack>_cc0.zip`.
