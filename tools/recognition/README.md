# Recognition Test Without Training

Step 1 of the card scanner plan (#300, #302): how well do off-the-shelf image models identify a card once it is straightened? It measures identification alone, without a corner detector, on the synthetic photos of [tools/synth](../synth/README.md).

The later steps have sections of their own below. Only three train anything: the [Trained Corner Detector](#trained-corner-detector), [Trained Recognition](#trained-recognition) and [Bad Photos and Covered Cards](#bad-photos-and-covered-cards), which trains the image model of the app.

## The Assets

The straightened crops and the failure contact sheets show card art, © Doomlings LLC and used with permission by Doomlings Atlas only ([Doomlings Assets](../../CONTRIBUTING.md#doomlings-assets)). What the scripts write shows card art or was trained on it, so it never goes into git or anywhere public. The one exception is `models.json`, a text file ([Models for the Phone](#models-for-the-phone)). The card art is read in place from `assets/doomlings/`, never copied, and the ready-made model weights are downloaded outside the repo ([How to Run](#how-to-run)), never committed.

## What It Measures

- **Queries:** the main card of each scene A and B photo, the one held or the one placed on the table. `scene.py` labels it first, so it is `cards[0]` of each label. Face-down cards and cards with `visible_fraction` under 0.5 (`--min-visible`) are skipped; in the current data set none are, since scene A redraws a held card under 0.55.
- **Straightening:** a homography from the 4 labelled corners (top-left, top-right, bottom-right, bottom-left of the printed face, [LABELS.md](../synth/LABELS.md)) to a 541 × 757 crop, the size of the card art.
- **Gallery:** every card image of `assets/doomlings/*/cards.json` (902, card backs not included). A label `id` is a `cards.json` id, whose `image` names the file.
- **Matching:** query and gallery are resized to 224 × 308 (63:88, a multiple of DINOv2's 14 px patch), normalized for ImageNet (the transparent rounded corners of the card art go mid-gray), embedded, and ranked by cosine similarity.
- **Models:** DINOv2 small (`facebook/dinov2-small` at a pinned revision, Apache-2.0, CLS token) and MobileNetV3-Large (torchvision's ImageNet weights `IMAGENET1K_V2`, which state no license of their own; the code is BSD-3-Clause; the 1280-wide penultimate layer).
- **Same name, other id:** a prediction with the same `name` in `cards.json` as the true card but another id (the same card in another set, or another copy of a card printed several times, like Kidney or Swarm) is counted apart, neither right nor wrong. Sameness is by name only: the same art under another name, or a translated card, is not detected.

## Where the Files Go

Everything the scripts write goes to `tools/recognition/out`, which Git ignores. `ATLAS_RECOGNITION` replaces that folder, to keep the files elsewhere or to share them between worktrees. Each script has a folder of its own in it, and looks there for what another one wrote:

| Folder | Script |
| --- | --- |
| `image` | `zero_shot.py` |
| `name` | `name_reading.py` |
| `points-color` | `points_color.py` |
| `combined` | `combined_signals.py` |
| `corners` | `corner_detection.py` |
| `photo-to-card` | `photo_to_card.py` |
| `training/corners` | `train_corners.py` |
| `training/cards` | `trained_recognition.py` |
| `training/card-model` | `train_card_model.py` |
| `bad-and-covered` | `bad_and_covered.py` |
| `litert` | `convert_models.py` |
| `litert/measured` | `converted_models.py` |
| `litert/phone-build`, `litert/phone`, `litert/here` | `phone_check.py`: what it downloads and builds, and the measurements with `--phone` and with `--here` |

- **Options win:** `--out` says where one run writes, and `--weights`, `--corners`, `--cards`, `--today`, `--new`, `--models` and `--measured` where it reads.
- **In a worktree** `out` is a new, empty folder that goes away with the worktree. A training stops there before it begins, unless `ATLAS_RECOGNITION` or `--out` says where the weights go. The other scripts can write there, and one that doesn't find the weights or the converted models says where it looked. A worktree has no venv and no photos either: run the scripts with the Python of the main checkout's venv, `<main checkout>/tools/recognition/.venv/bin/python` (`.venv\Scripts\python` on Windows, and `.venv-litert` for the [phone models](#models-for-the-phone)), and give `--data <main checkout>/tools/synth/out` to every one that reads the photos, which is all but `convert_models.py`.
- **Trainings from before #425** are in `~/.cache/atlas-recognition`. With `ATLAS_RECOGNITION` set to that folder, the scripts find them. The weights downloaded then are there too: `HF_HOME` set to its `hf`, `TORCH_HOME` to its `torch` and `EASYOCR_MODULE_PATH` to its `easyocr` avoid downloading them again.
- **Weights downloaded ready-made** aren't in this folder, since they can be downloaded again: each library keeps its own ([How to Run](#how-to-run)).

## How to Run

On Linux, Windows and macOS, with Python 3.11 to 3.14, except 3.14.1, which the pinned torchvision refuses. The pinned packages have no build for 3.15.

**First, the photos.** The trainings and the measurements read the synthetic photos in `tools/synth/out`, which aren't in Git. Render some of scenes A and B as [tools/synth](../synth/README.md#how-to-run) says, or point `--data` at a folder that has them.

**Then the venv,** in `tools/recognition/.venv`. From the root of the repo, with a Python called by its version, since the system's own may be another (`py -3.13` instead of `python3.13` on Windows):

```sh
python3.13 -m venv tools/recognition/.venv
```

Activate it in each new terminal:

- **Linux and macOS:** `. tools/recognition/.venv/bin/activate`
- **Windows, in PowerShell:** `Set-ExecutionPolicy -Scope Process -Force RemoteSigned`, then `tools\recognition\.venv\Scripts\Activate.ps1`. PowerShell refuses scripts by default, and the first command allows them only until that window closes.
- **Windows, in the Command Prompt:** `tools\recognition\.venv\Scripts\activate.bat`

Unless a section says otherwise, the commands of this file are for the root of the repo with the venv active, and are the same on the three systems:

```sh
pip install -r tools/recognition/requirements.txt --extra-index-url https://download.pytorch.org/whl/cu130
python tools/recognition/zero_shot.py
```

- **The index** is for an NVIDIA GPU. To use the processor alone, `/whl/cpu` in its place is a smaller download, and a Mac needs no index: leave the option out.
- **With [uv](https://docs.astral.sh/uv/),** which brings a Python when there is none: `uv venv -p 3.13 tools/recognition/.venv`, and with the venv active `uv pip install` in place of `pip install`. On a Mac, leave the index out: with it, uv finds no PyTorch.
- **Downloaded weights** go where each library keeps them, in the home folder: `.cache/huggingface`, `.cache/torch` and `.EasyOCR`. `HF_HOME`, `TORCH_HOME` and `EASYOCR_MODULE_PATH` name other folders.
- **On Linux, a memory limit** is optional. The recorded runs had one of 6 GB, or what their section says: `systemd-run --user --scope -p MemoryMax=6G -p MemorySwapMax=0 python tools/recognition/zero_shot.py`.

Options: `--data` (default `tools/synth/out`), `--out`, `--models`, `--min-visible`, `--batch`, and `--sheet` for a contact sheet of failures (straightened photo, prediction, true card). It writes the report, and the sheets.

What every script shares about the photos is in `photo_set.py`. Saved readings and detections keep the SHA-256 of each photo they came from. The times in the reports leave out loading the model or reader, which they counted before #342: don't compare them with older ones. The image summaries of one model come from the same pass, so its time counts in each of them.

### What Runs Where

PyTorch uses an NVIDIA GPU or the processor, never the GPU of a Mac, of AMD or of Intel.

| System | Runs | Tested |
| --- | --- | --- |
| Linux, x86_64 | Everything | Every script, on the maintainer's computer with an NVIDIA GPU; the tests, in CI |
| Windows, x86_64 | All but `convert_models.py` and `phone_check.py` | In CI, on the processor |
| macOS 15 or newer, Apple processor | All but `phone_check.py` | In CI, on the processor, with macOS 26. The 15 is what the builds of OpenCV and tesserocr ask for |

- **What CI runs:** the tests, and in them short trainings of both models on images they draw, also with two processes that load photos, and once with the command of the corner detector.
- **Not tested on Windows and macOS:** installing `requirements.txt` and `requirements-phone.txt` (CI installs only `requirements-test.txt`), the measurements, a whole training, the ready-made weights, EasyOCR and Tesseract, LiteRT, the conversion on a Mac and an NVIDIA GPU on Windows.
- **A Mac with an Intel processor** runs nothing here: the pinned PyTorch has no build for it.
- **Windows on an ARM processor** can't install it: the pinned torchvision has no build for it.
- **Linux on an ARM processor** wasn't tried. The packages have builds for it, but not the ones of the conversion.
- **Windows and macOS** start each process that loads photos anew in every epoch, which takes some seconds and more memory. `--workers` says how many there are.

## Variations

Step 2 (#305) adds options for cheap variations, still without training, on the same queries:

- `--models dinov2-base`: DINOv2 base (`facebook/dinov2-base` at a pinned revision, Apache-2.0).
- `--pool cls mean cls+mean`: DINOv2's image summary: the class token (step 1), the mean of the patch tokens, or both, each normalized, concatenated.
- `--art`: match only the art area. The area of each card type is measured from the card images at startup (`art_boxes`): the rows are the longest run without text, found by mean edge density (Laplacian) across the type's cards, and the columns the longest run without a vertical frame line within those rows. The query's card type is unknown, so it is cropped with every type's box and compared to the card images of that type.
  - Known bias: scores of different card types come from crops of different shapes (Birth of Life is the whole card), so they are not strictly comparable when ranked together.
  - Known limits of the measure: the 6 Gene Pools share one drawing, so its edges count as fixed and their box is the top of the card; Treasure text varies in length, so its box keeps part of the text.
- `--gallery-sizes`: accuracy with the gallery limited to some sets, always including the query's own set: each set alone, Classic plus one expansion, and the query's set plus the next sets in a fixed order up to all of them.

## Card Name Reading

Another signal of step 2 (#307), in its own script: `name_reading.py` reads the printed name of the same queries and matches it against every card name. It reuses the queries, straightening and image similarity of `zero_shot.py`.

- **Readers:** [EasyOCR](https://github.com/JaidedAI/EasyOCR) (Apache-2.0; its CRAFT text detector is MIT) and [Tesseract](https://github.com/tesseract-ocr/tesseract) 5 (Apache-2.0, through `tesserocr`, MIT), both untrained on the card font. They stand in for an on-device reader such as ML Kit.
- **Name area:** measured per card type from the card images at startup (`name_areas`): EasyOCR finds each card's own name on its card image, and the area spans the names of all cards of the type, plus 1% of the card. The query's card type is unknown, so every type's area is read, and each reading is compared only to the names of that type.
- **Matching:** case, spaces and punctuation are dropped. The similarity is 1 minus the edit distance over the longer length ([RapidFuzz](https://github.com/rapidfuzz/RapidFuzz), MIT). The area also holds a label or flavor text, so every run of up to 5 consecutive text fragments is compared and the best one counts.
- **Unreadable:** no name reaches a similarity of 0.6 (`--threshold`).
- **Name matches:** the cards whose name is at most 0.1 (`--margin`) less similar than the best one.
- **Right name, right id:** the name is right when every best match has the true card's name. The id is right only when the true card is the single best match, which reading alone can't reach for cards that share a name (Kidney, Swarm, the merchants).
- **Combination:** image similarity ranks only the name matches, or the full gallery when the name is unreadable. In the strict top 5 only name matches count; in the filled one, the other cards follow them, ranked by image similarity.
- **Tuning:** the reader, scale, threshold and margin were compared on every other query (the tuning half, or a third of it), and the report shows both halves apart. They were chosen on the photos from before #341 and compared again on the tuning half of the present ones, and none changed ([The Halves](#the-halves)).

Gene Pools have no name: they are never a name match, and a Gene Pool query would be skipped (the data set has none).

`EASYOCR_MODULE_PATH` says where EasyOCR downloads its weights, `~/.EasyOCR` by default. Tesseract is optional: it needs its English data, `eng.traineddata`. `TESSDATA_PREFIX` says in which folder it is, and without it the script looks in `/usr/share/tesseract/tessdata`, where some Linux systems keep it.

```sh
python tools/recognition/name_reading.py --images step1 best
```

Options: `--data`, `--out`, `--readers easyocr tesseract`, `--images` (`step1`: DINOv2 small, class token, whole card; `best`: DINOv2 base, `cls+mean`, `--art`), `--scale` (size of the straightened card), `--threshold`, `--margin`, `--min-visible` and `--batch`. It writes the report and every reading (`readings-<reader>.json`).

For other scripts: `read_names` returns the readings per query, `name_similarities` the queries × cards matrix, `name_matches` the mask of matching cards, and `combine` puts those first in an image similarity matrix.

## Points Circle and Frame Color

Two more signals of step 2 (#306), in `points_color.py`: the value in the points circle and the color of the frame, read without training on the same queries. It reuses the queries and straightening of `zero_shot.py` and the splits, image setups and `combine` of `name_reading.py`. The readers use OpenCV and numpy only, no reading model.

**Points.** The circle is at one fixed place on every trait ([LABELS.md](../synth/LABELS.md)).

- **What is compared:** only a box inside the circle's ring, around the number, in the darkest of the R, G and B channels, where the white number stands out from any fill color. Wide shades (glare, shadows) are subtracted.
- **Templates:** one per value: the median box of all card images with that value. The texture and colors of a single card drop out, so a query is matched to a printed number, not to its own card. The exception is a value few cards have: 17 is on one card only, so its template is that card's box.
- **Reading:** the template with the highest normalized correlation, at the best shift of up to 4 px. Below 0.6 (`--points-threshold`) the circle is unreadable.
- **Compass star:** the traits with `points: null` have a compass star instead of a number, except Opposable Thumbs, which has a "?". The star has its own template, and reading it leaves those 41 traits. The margin applies to it too, but in no query was a value that close to it.
- **Cards left:** the cards whose value is at most 0.04 (`--points-margin`) less similar than the best one. This mostly keeps 4 and -4 together when the minus sign is in doubt.

**Color.** The left and right edges of the frame, in 9 patches each, between the top corners and the points circle.

- **Is it a trait frame?** Only traits have a color, and the query's card type is unknown. The brightness across each patch is compared to 16 frame styles, clustered from the card images of all traits. An edge counts with at least 5 patches (`--min-patches`) at a correlation of 0.8 or more (`--frame-threshold`). A hand, another card or the art of an Age rarely passes.
- **Light:** the frame has a printed white line. Each patch's colors are divided by that line's color in the photo, which cancels warm, cold and flash light. Dominants have a gold line, which can't serve as white: there the raw colors count, with a wider margin for gray.
- **Reading:** each pixel votes for the nearest of blue, green, purple and red, or for gray; gold and white don't vote. An edge has a color when it gets 70% (`--share`) of the votes. Two-color traits print one color on each edge, so the reading is what both edges show. Gray on one edge and a color on the other is unreadable.
- **Cards left:** the traits that have every color read, so a two-color trait with one covered edge stays in, and so do the 6 traits of all four colors, which two edges can't show. `--exact` keeps only the traits with just the colors read. Colorless leaves only the colorless traits.

An unreadable signal leaves all 902 cards. So do two signals that contradict each other (no card has both).

```sh
python tools/recognition/points_color.py --images step1 best
```

Options: `--data`, `--out`, `--images`, `--points-threshold`, `--points-margin`, `--frame-threshold`, `--min-patches`, `--share`, `--gray` (saturation below which a pixel is gray), `--exact`, `--min-visible` and `--batch`. It writes the report, with a sweep of each threshold on both halves, and every reading (`readings.json`).

For other scripts: `read_signals` returns the points similarities and frame patches per query, `frame_votes` turns patches into votes, `read_points` and `read_colors` give the readings, `points_matches` and `color_matches` the queries × cards masks in the shape of `name_matches`, and `both_matches` joins two masks.

## Combined Signals

The last test of step 2 (#308), in `combined_signals.py`: name, points and color used together with image similarity, against image similarity alone. It reuses the readings and masks of `name_reading.py` and `points_color.py` at their default thresholds, and both image setups.

- **Rule:** the signals go in order of trust: points, name, color (`ORDER`). Each readable signal narrows the cards the ones before it left, and image similarity ranks what is left. A signal that would leave no card contradicts a more trusted one and is set aside. When no signal is readable, image similarity ranks the whole gallery.
- **Weighted score:** the rule loses cards it shouldn't (see [Results](#combined-signals-1)), so there is also a score that rules no card out: cosine similarity, plus 0.4 times the name similarity, plus 0.2 if the points match, plus 0.1 if the color matches (`WEIGHTS`). Unreadable points or color add nothing. The name counts from a similarity of 0.4 (`SCORE_NAME_THRESHOLD`), lower than the 0.6 of the rule. The variant "readable names only" uses 0.6, as the score did before #342.
- **Top 5:** always the first five cards of the whole ranking, so in the rule the other cards follow the ones left. The strict top 5 counts only the cards left. The score has no strict one, since it rules no card out.
- **Tuning:** the order and the weights were chosen on the tuning half, one set for both image setups, and compared again on the photos of #342, together with the score's name threshold. The report shows both halves, and a sweep of the order, the name threshold and margin of the rule, the name threshold of the score, and each weight.
- **Gallery limited to some sets:** the galleries of `--gallery-sizes`. The signals see only the cards of the gallery too: a name is matched against its names alone.

```sh
python tools/recognition/combined_signals.py
```

Options: `--data`, `--out`, `--images` (default both setups), `--readings` (a `readings-<reader>.json` of `name_reading.py`, instead of running EasyOCR; refused if it came from other photos), `--min-visible` and `--batch`. It writes the report, and the readings when it runs the reader.

## Corner Error and Corner Detection

Another test of step 2 (#317), in its own script: `corner_detection.py` measures what identification loses without the labelled corners. It uses the same queries, with DINOv2 base and `cls+mean`, on the whole card and on the art area (`--art`).

- **Corner error** (`tolerance`): each labelled corner moves by a random error before the card is straightened. At size *s*, every corner moves by exactly *s* times the card's width (the mean of its top and bottom edges in the photo), in a direction of its own, all angles equally likely. The seed is fixed, and the directions are the same at every size.
- **Unknown orientation** (`orientation`): a detector finds 4 corners but not which one is the top left. The card is straightened in the 4 possible orders, and the one with the highest similarity to any card image counts. This part measures the cost with the labelled corners.
- **Detectors** (`detectors`): each one gets the photo alone, never a label.
  - `contours`: Canny edges, the contours around them, and a quadrilateral around each contour (OpenCV, Apache-2.0).
  - `lines`: Canny edges, straight Hough lines, and every quadrilateral that 4 of them make (OpenCV). A line goes on under a finger, which breaks a contour.
  - `sam2`: SAM 2.1 tiny (`facebook/sam2.1-hiera-tiny` at a pinned revision, Apache-2.0, loaded by transformers, Apache-2.0), asked for the object at 5 points around the photo's center, with a quadrilateral around each mask.
- **Main card:** a quadrilateral must have the size and shape of a card in perspective. `contours` and `sam2` take the largest one that covers the photo's center. `lines` looks for lines around the center and takes the quadrilateral with most of its outline on edges, plus a bonus for size.
- **Found:** an IoU of at least 0.5 with the labelled quadrilateral. A card not found counts as wrong in top-1 and top-5.
- **Detector error:** the distance from each corner to its labelled one, as a share of the card's width, over all 4 corners of the found cards. It uses the best of the 4 orders, since the detector doesn't know the top left.
- **Tuning:** thresholds and the main card rule were compared on half of the tuning half of the photos before #341, and weren't changed on the present ones.

```sh
python tools/recognition/corner_detection.py tolerance
python tools/recognition/corner_detection.py orientation
python tools/recognition/corner_detection.py detectors
```

Options: `--data`, `--out`, `--detectors`, `--reuse` (take the detections an earlier run saved in `--out`, refused if they came from other photos; run without it after changing a detector), `--no-identify` (only the corners), `--sheet` (draw detected and labelled corners on some photos, local only), `--sizes` and `--seed` (of the corner error), `--every` (a subset, for a quick try), `--min-visible` and `--batch`. A run writes over the files of the last one in `--out`, so give another `--out` to a run with other options or on other data.

## Trained Corner Detector

The first test of trained models (#338): a small network trained on the synthetic photos to find the 4 corners of the main card, against SAM 2.

- **Network** (`trained_corners.py`): MobileNetV3-Large without its classifier, a feature pyramid and a head that gives one map per corner, 3.1 million parameters in all. SAM 2.1 tiny has 31.4 million as loaded here. It sees 512 × 512 px (`--size`).
- **Two looks:** it sees the whole photo first, then a close-up of the card it found there, whose corners count. In the whole photo, 2% of a median card's width is 1.7 px of what the network sees; in the close-up it is about 4 px. If the close-up gives no card, the first look counts.
- **Main card:** the one nearest the middle, as in the photos it learns from.
- **Orientation:** a card upside down counts as right in training, since the way from photo to card tries both.
- **Starting weights:** `timm/mobilenetv3_large_100.ra_in1k` at a pinned revision, whose model card states Apache-2.0, compatible with GPL-3.0. They fill torchvision's MobileNetV3-Large (code under BSD-3-Clause) exactly, once its batch norms use timm's eps, and then the whole network gives the same output as timm's own. torchvision's `IMAGENET1K_V2` weights were ruled out, since they state no license.
- **What they were trained on:** ImageNet-1k, which is given out for non-commercial research and education only. timm's README says it isn't clear what that means for weights, and to assume the terms of ImageNet apply to the ones its author trained, like these. [ADR 0017](../../docs/adr/0017-card-recognition-by-image-with-trained-models.md) accepts that as a risk.

**Photos to train on** (`training_photos.py`):

- **From the measured folder** (`--data`): the main card of each photo in the tuning half, and every scene C photo. In scene C, each epoch takes one card at random among those that are face up, at least 50% visible, whole inside the photo and at least 60 px wide, and frames it as scenes A and B frame theirs.
- **From more folders** (`--extra`): everything. Without any, the training uses the measured folder alone.
- **Held out:** a tenth (`--held-out`) of the photos of each folder and scene decides when to stop and which epoch is kept. All views of one table go to the same side.
- **The check half is never used.** The script stops if a photo to train on, or one held out, is a photo of the check half (same SHA-256) or has its number. The same goes for a photo in two folders. The weights file lists every photo it saw, and `photo_to_card.py` refuses one that saw the check half.

**The extra photos** of #338 are 909 of scene A and 1,008 of scene B, numbered from 10000, with seed 1. They must not enter the measured folder, so they are rendered in a second copy of the repo, such as a `git worktree`, with its own `tools/synth` set up as in [its README](../synth/README.md#setup). From that copy's `tools/synth` (on Windows, with `python` and `.venv\Scripts\python`):

```sh
python3 scripts/bl.py -P scripts/scene.py -- --scene A --start 10000 --count 909 --seed 1
python3 scripts/bl.py -P scripts/scene.py -- --scene B --start 10000 --count 1008 --seed 1
.venv/bin/python scripts/phone_cam.py --all
python3 scripts/check_labels.py
```

A photo takes about 22 s on an RTX 4060 Laptop, about 12 hours in all. The same number always gives the same photo, so the render can be split into smaller runs of `--start` and `--count`, and `scene.py` renders again every number it is given, finished or not. After an interruption, give the first missing number as `--start` and only what is left as `--count`: if scene A stopped after 10299, `--start 10300 --count 609`. `phone_cam.py --all` makes again the photo of every render still in `out/raw`, which can be deleted once its photo is in `out/final`. That copy's `out` is the folder for `--extra`.

**Training** (`train_corners.py`): up to 60 epochs, one view per photo in each, turned at random and with changed colors. It stops after 15 epochs (`--patience`) without a lower error on the photos held out: the mean of each card's worst corner, as a share of its width, at most 10%.

```sh
python tools/recognition/train_corners.py --extra <folder>
```

Before the first epoch it opens every photo, and stops with the names of the damaged ones. It writes `best.pt`, the epoch that did best, `last.pt`, and `log.jsonl`, one line per epoch.

- **To train again from the same seed:** the same command, photos and `--seed` (default 338), with another `--out`. The split, the order and every view depend only on the seed, whatever `--workers` is. On the CPU the network comes out the same. On the GPU the script asks PyTorch for repeatable operations, and warns about any that isn't.
- **After an interruption:** the same command with `--resume`. It goes on from the last whole epoch and ends as it would have, and refuses other settings, other photos, other labelled corners, or a network with other starting weights or another batch norm eps. `photo_to_card.py` refuses the weights of such a network too.
- **For a quick try:** `--photos 32 --size 256 --epochs 12`, with another `--out`.

## From Photo to Card

`photo_to_card.py` measures the whole way with SAM 2 and with the trained detector (#338). Nothing comes from the labels but the scoring.

- **Way:** the detector finds the corners in the photo, and the card is straightened in the two orientations that put its short side on top. Name, points, color and image are read on both, and the orientation with the highest weighted score ([Combined Signals](#combined-signals)) counts. A card not found is wrong, as in [Corner Error and Corner Detection](#corner-error-and-corner-detection).
- **Report:** on the check half, how often the card is found, its corners and top-1 and top-5, by scene, and in scene B also by whether another card covers part of the main one (less than 98% visible). For SAM 2 also on all photos. The trained detector saw the tuning half, so there it isn't reported.
- **Yes or no:** the difference in top-1 on the check half, with a 95% interval from 10,000 random draws of the same photos. It is a yes for an image model when the whole interval is above zero.
- **How sure the app can be:** certainty is how far the first card's score is ahead of the second's. For several shares of wrong cards, the report takes the lowest certainty that stays within that share on the tuning half, and says how many photos open directly from there on, and how many of them wrong, on both halves. Here a right card counts as right even if its outline was poor, since the app opens the right card. For the trained detector, the tuning half is one it learned from, so its points may be too low: the check half tells.

```sh
python tools/recognition/photo_to_card.py
```

Options: `--data`, `--out`, `--detectors sam2 trained`, `--weights` (default the `best.pt` of the training), `--images`, `--batch` and `--reuse` (take the detections and signals an earlier run saved in `--out` and read only the missing ones; refused if they came from other photos, weights, corners, card data or card images; run without it after changing a detector or a signal; the labels are read again on every run) and `--every` (every n-th pair of photos, one of each half, for a quick try).

## Trained Recognition

The second test of trained models (#339): both image models trained on our cards, against the untrained ones, also on sets they never saw. `trained_recognition.py` trains, measures and reports in one command.

**Method** (`train_recognition.py`):

- **Models:** the two image setups of [Card Name Reading](#card-name-reading), DINOv2 small on the whole card and DINOv2 base on the art area. The model learns the same image summary, on the same crop, that is measured.
- **What it learns:** to put the crop of a photo closest to its own card image among all the card images that teach: a cross-entropy over cosine similarities, at a temperature of 0.05. The images of the cards in the batch are embedded anew, and the others are remembered from the last time they were ([Cross-Batch Memory](https://arxiv.org/abs/1912.06798)). So every card counts in every step, the look-alikes most, with a batch that fits in 8 GB.
- **What changes in the model:** the last 4 of its 12 blocks and the last norm. For DINOv2 base, [SALAD](https://arxiv.org/abs/2311.15937) got the best results with the last 2 or 4, better than with all. The highest learning rate (`--lr`) is 5e-5, close to the 6e-5 it used. In a small trial on 160 extra photos it did better than 1e-5 on the ones held out.
- **Crops:** straightened with the labelled corners, each moved by up to 2% of the card's width, with changed colors. Everything around the card is painted over with a random color.
- **When to stop:** a tenth of the photos (`--held-out`) decides, by the same loss. Up to 30 epochs, ending after 6 (`--patience`) without a better one. The best epoch is kept.
- **Wrong card types:** in the art area setup, a photo is measured with the box of each card type. In training it is cropped with the box of its own type only.

**What may teach** (`recognition_photos.py`):

- **Photos:** only the main card of scenes A and B in the extra folders (`--extra`). Neither half of the measured folder teaches. The weights of the combined score are chosen on the tuning half, and a model that had learned from those photos would look better there than it is.
- **Groups of sets,** always the same (`GROUPS`):

| Group | Sets | cards | photos, check half |
| --- | --- | --- | --- |
| group 1 | Classic, Upgrade, Special | 295 | 282 |
| group 2 | Overlush, Mokoko Village, Nightflower Island, Castle Glass | 320 | 330 |
| group 3 | Imaginary Ends, Legends of Enderas, Shadow Puppets | 287 | 265 |

- **A group left out teaches nothing:** no card image of it, not even as a wrong answer, and no photo that shows one of its cards in the crop, neither to train nor to decide when to stop. A card behind or beside the main one is painted over; one that lies on top of it rules the photo out.
- **Cards in more than one set:** Kidney and Swarm are in several sets, with nearly the same drawing, so leaving a group out leaves out all cards with a name it has. Nightflower Island and Mokoko Village print the same drawing of Silence, Honor and an Age, so they share a group. The script stops if two groups have the same drawing under different names.
- **The exception is the art area:** its box per card type is measured on the card images of every group. It is measured, not learned, so a new set only needs it measured again, without training, and every model gets the same box. Without group 2 the top edge of the traits' box moves from 0.284 to 0.295 of the height, and without group 3 its right edge from 0.889 to 0.825 of the width. The boxes of Ages and Catastrophes move by up to 0.08, and Merchants, Trinkets and Treasures exist only in group 3, and Meanings of Life, Gene Pools and Birth of Life only in group 1.
- **Checks:** before the first epoch the script checks all of this, and stops if a photo that teaches is a measured one, table photos included. Each weights file lists the photos it learned from, the cards in their crops and the card images. The measurement refuses one that saw a card left out or any measured photo.

**Measurement,** on the check half, with labelled corners and the whole gallery of 902 cards, image alone and all signals, by scene and by group:

- **Untrained,** with the present weights of the combined score. One more row has them chosen again as for the trained models, to tell what comes from the training.
- **Trained with the photo's set:** the model that saw every set.
- **Trained without it:** each photo is identified by the model that left its group out. Its weights are chosen on the tuning photos of the other groups, as they would be before a new set.
- **On as many photos:** the model that saw every set also learned from more photos, so a fall may come from that alone. One more comparison takes, for each photo, the model that left out the next group instead of its own. It saw the photo's set, from about as many photos as the model that didn't. Kidney and Swarm are left out of this comparison, since no model without a group saw them. It doesn't decide the answer.

**Yes or no,** by the top-1 with all signals over the whole check half. It is a yes if both hold:

- **It beats the untrained model:** the 95% interval of the difference is above zero.
- **It stays level on sets it never saw:** the interval of the model that saw the set minus the one that didn't holds zero or less, and ends below 2 points (`LEVEL`). If it is all above zero, it falls. If it ends at 2 points or more, the photos can't tell. Either way the answer is no.

The answer always gives the three differences with their intervals: the gain, the fall, and the model that didn't see the set minus the untrained one, which is what a new set would get without training again.

```sh
python tools/recognition/trained_recognition.py --extra <folder>
```

First it opens every photo and card image, and stops with the names of the damaged ones. Then it reads the signals that don't depend on the image model, measures the untrained models, trains the 8 models and measures them. It writes `report.md`, `report.json`, the signals and similarities, and a folder per training with `best.pt`, `last.pt` and `log.jsonl`.

- **Memory:** the run in the results reached 5.8 GB and 1.4 GB of swap, on Linux with `-p MemoryMax=8G` alone as its limit. The 6 GB without swap of the other scripts may not be enough.
- **After an interruption:** the same command. It skips what is finished, and a training cut off goes on from its last whole epoch and ends as it would have. It refuses other settings, photos, labelled corners or cards. If the file of a training is damaged, it names it and says which folder to delete to start that training over.
- **To train again from the same seed:** the same command, photos and `--seed` (default 339), with another `--out`. On the CPU the network comes out the same. On the GPU the script makes PyTorch stop at any operation it knows doesn't repeat.
- **Time:** 103 minutes in all on an RTX 4060 Laptop, 82 of them for the 8 trainings.
- **For a quick try:** `--photos 64 --epochs 2 --every 40`, with another `--out`.

## Bad Photos and Covered Cards

The image model of the app (#464): one model for whole cards, bad photos and the covered cards of a trait pile. The one of [Trained Recognition](#trained-recognition) learned only from good photos of whole cards. One command trains, and another measures the new model against that one:

```sh
python tools/recognition/train_card_model.py --extra <folder>
python tools/recognition/bad_and_covered.py
```

**The first stage** is the training of [Trained Recognition](#trained-recognition) for the small model, with the same photos, checks and settings, and half of the crops spoiled (`bad_photos.py`). Every other photo held out is spoiled too, so that they also decide when to stop. A spoiled crop has one of these defects, and 3 in 10 of them have two:

- **Shaken:** the blur of a curved path, 2% to 15% of the card's width long.
- **Out of focus:** each point becomes a disc, with a radius of 0.6% to 3% of the card's width.
- **Glare:** one to three bands, polygons or spots of light, from faint to blown out.
- **Few pixels:** a card 38 to 160 pixels wide, enlarged again.

**The second stage** goes on from those weights, with whole cards and strips together (`train_card_model.py`, `covered_cards.py`):

- **A strip** is one end of the card, as tall as what shows under the next card of a pile: 45%, 35%, 28%, 22% or 17% of its height. The bottom has the face value, and the top the name. It keeps the width of 224 pixels, so it reaches the model as a wider image than a whole card.
- **Where they come from:** the same photos of single cards. A photo of a trait teaches its whole card 40% of the time, a bottom 34% and a top 26%. The other cards never lie in a pile, so they always teach whole. 4 in 10 crops are spoiled, as in the first stage.
- **As in a pile:** a strip is up to 2% of the card taller or shorter than its height says, and 6 in 10 have a flat color over up to 14% of the hidden side, like the edge of the next card.
- **What it is compared with:** the same part of the card images, never the whole ones.
- **The loss embeds every card image anew.** The one of the first stage compares with card images remembered from earlier steps. With strips it falls while the model only moves away from what is remembered, without learning to tell the strips apart. Here each part of the batch is compared with its own cards, the 6 that look the most like each one and 24 at random, all embedded in that step. Besides its own cards, that is at most 80, so that it fits in 8 GB: the look-alikes go first. Most of a batch teaches whole cards, so for them the look-alikes usually fill the 80 and leave no random ones.
- **When to stop:** the mean of three losses on the photos held out, of whole cards, bottoms and tops. Up to 24 epochs (`--strip-epochs`), ending after 6 without a better one.

**Four trainings of two stages each:** with every set, which is the model of the app, and without each [group of sets](#trained-recognition). The weights are the `best.pt` of the folders `with-strips-...`, and the ones of the first stage are in `bad-photos-...`.

- **After an interruption:** the same command, which goes on from the last whole epoch of the stage that was cut off, and ends as it would have. A second stage is refused if its first stage was trained again: delete its folder too.
- **For a quick try:** `--photos 96 --epochs 2 --strip-epochs 2`, with another `--out`.
- **Other options:** the ones of `trained_recognition.py`. `--workers` is 3 by default.

**What it measures** (`bad_and_covered.py`), always with the image alone and with four models for each photo: today's and the new one, each trained with the photo's set and without it.

- **Whole cards,** from the photo to the card, as in [From Photo to Card](#from-photo-to-card): the trained detector finds the corners, in the spoiled photo too, and the card is compared both ways up. On the check half.
- **Six defects in three strengths** (`bad_photos.py`). They spoil the whole photo, not the crop, with other shapes than the ones that teach. Few pixels is the exception: the same change, at widths that also teach, so it only says how well the model learned it. Two never teach: darkness and compression, which tell a tougher model from one that knows the defects it trained on.

| Defect | How | weak | medium | strong |
| --- | --- | --- | --- | --- |
| blur | the camera moves in a straight line, in pixels of a photo with 2000 on its long side | 12 | 25 | 45 |
| focus | a Gaussian blur, by its standard deviation in the same pixels | 3 | 6 | 11 |
| darkness | the light left, with the noise of few photons, brightened again | 35% | 15% | 5% |
| glare | the area of a white ellipse with its center on the card, as a share of the card's: part of it may fall outside | 15% | 35% | 60% |
| few pixels | the card's width in pixels | 110 | 65 | 40 |
| compression | the JPEG quality | 30 | 12 | 5 |

- **Covered cards** (`covered_cards.py`), of the table photos, scene C: 80 of each kind of shot, drawn once, and in them the whole trait piles of 3 cards or more, inside the photo and with cards mostly from 150 pixels wide. The labels say which card lies right over each one, and so which end is in sight and how much of it. With the labelled corners, by the tallest strip that fits in what shows, and by every shorter one, which is what a tighter pile would leave. Only traits are compared, since a pile has nothing else.
- **The margin** for opening a card, by the rule of ADR 0017: the smallest that keeps the wrong cards at 0.5% or less of the ones opened, on the original photos of the tuning half. The report says what opens with it and with the 0.0806 of the ADR, on the good photos and on the bad ones.
- **Yes or no:** a no if, on the original photos, the new model puts the right card first less often than today's by more than chance, with the whole 95% interval below zero.
- **Refused:** weights of another training, and any that saw a measured photo, table photos included, or a card left out.
- **The intervals take each card as drawn by itself.** The covered ones come in piles, and several photos show one table, so theirs are narrower than they should be.
- **Options:** `--data`, `--out`, `--corners` (the weights of the detector), `--today` and `--new` (the folders of the two trainings), `--workers` and `--every` (every n-th pair of photos and pile, for a quick try, in a folder of its own inside `--out`). An interrupted run goes on from the last defect it finished. What it saved is refused if it came from other photos, labels, weights or card images.

**No sleeved cards, cards attached to a host or cards covered sideways:** the synthetic photos have none.

## Models for the Phone

The two models of the app, the trained corner detector and the image model of [Bad Photos and Covered Cards](#bad-photos-and-covered-cards), converted to LiteRT files in 16 bits, and measured against the trained ones on the computer. On one phone, only with the earlier image model (#419). The conversion needs a venv of its own, so the one of the recorded results stays as it was: `tools/recognition/.venv-litert`, made and activated as in [How to Run](#how-to-run).

```sh
pip install -r tools/recognition/requirements-phone.txt
python tools/recognition/convert_models.py
python tools/recognition/converted_models.py
```

**The conversion runs on Linux with an x86_64 processor and on a Mac with an Apple processor,** where `litert-converter` has a build. Elsewhere `requirements-phone.txt` leaves its packages out and the script stops with a message. On Windows, run it in WSL. The measurement runs on the three systems, with models converted on another computer. It also needs the two `best.pt` they were converted from. Copy the whole output folder and set `ATLAS_RECOGNITION` to the copy, or give `--models`, `--corners` and `--cards`.

The recorded runs had a memory limit of 6 GB and could use swap: `-p MemoryMax=6G` alone, on Linux.

**Conversion** (`convert_models.py`, 25 s): writes `corners.tflite`, `cards.tflite` and `models.json`.

- **`models.json`** is the text file the repository will keep. It has the SHA-256 of each model and says which weights it comes from, with their settings and how many photos they saw, which versions converted them, and that they are under the notice of the Doomlings assets.
- **Where the models live:** in a GitHub release of their own, not in Git ([#347](https://github.com/nycocado/doomlings-atlas/issues/347)). It isn't in place yet: they exist only on the maintainer's computer, and no script here publishes or downloads them.
- **Input:** both take RGB from 0 to 255, 512 × 512 for the detector and 224 × 308 for the image model, one image at a time. So `cards.tflite` takes whole cards only: the strips have other sizes.
- **The image model of [Trained Recognition](#trained-recognition),** which the results of 2026-12-27 used, is still converted and measured with `--cards <its best.pt>` in both scripts.
- **Output:** the 4 maps of the corners, and the 384 values of the class token, which have to be normalized before they are compared.
- **What differs from the trained networks** (`phone_models.py`), with the same weights:
  - The place of each patch is worked out for our image size and kept. As transformers computes it, LiteRT's GPU engine refuses the model.
  - GELU is written out by its tanh formula. The ready-made operation also ran whole here, but the [published conversion](https://huggingface.co/litert-community/DINOv2-ViT-S14-LiteRT) says it isn't checked on Mali GPUs.
  - The batch norms of the detector go into the convolutions before them.
- **What the published conversion also changes and ours doesn't:** the attention, which already has no array of 5 dimensions in the version of transformers used here, and the layer norm. It divides by 64 before squaring, so that large values fit in 16 bits. The values of our model are small, and there the division loses them: in 16 bits it left the embeddings 0.993 alike on average (cosine), and 0.9998 without it, on 43 images, none of the check half, on the computer's graphics card. On the GPU of a phone, in 16 bits, no answer with it was a number.
- **Check:** it stops if an answer of a converted model is less than 0.999 alike to the trained one's on 16 card images.

**Measurement** (`converted_models.py`): the way of [From Photo to Card](#from-photo-to-card) with the image alone, three times: with PyTorch, with LiteRT on the processor and with LiteRT on the graphics card.

- **What each one tests:** on the processor, LiteRT keeps the weights in 16 bits and **computes in 32**, so that run tests the conversion and the weights, and nothing about a phone's GPU. On the graphics card it computes in 16 bits, with the GPU engine LiteRT also has on phones, but through WebGPU instead of OpenCL and on another GPU. It doesn't stand for a phone: the first one measured [gave other answers in 16 bits](#models-for-the-phone-1).
- **Card images:** their embeddings come from the converted model too, on the processor. The run on the graphics card compares with those same ones, as an app that ships them would.
- **Yes or no:** a no if the converted models put the right card first less often than PyTorch by more than chance, with the whole 95% interval below zero.
- **Margin:** chosen again on the tuning half with the rule of ADR 0017, and measured on the check half.
- **Refused:** weights that saw a photo of the check half, or any measured photo for the image model, and converted files that `models.json` doesn't tie to those weights.
- **Options:** `--corners`, `--cards` (the weights), `--models`, `--data`, `--out`, `--without-gpu` and `--every` (every n-th pair of photos, for a quick try, in a folder of its own inside `--out`). The first run takes about 8 minutes. The next one takes what it saved in `--out`, and measures again what came from other photos, models or card images.

**On a phone** (`phone_check.py`, only on Linux): the same way on some photos of the check half (`--photos`, 100), on the GPU and then on the processor alone. It says how far the corners are from the computer's, which photos have another first card, the time and memory of each model, and the battery's temperature and whether the screen was on before and after each one.

```sh
python tools/recognition/phone_check.py --prepare          # downloads LiteRT for Android and builds the program
python tools/recognition/phone_check.py --here             # tries all of it on this computer
python tools/recognition/phone_check.py --phone <number>   # on the phone, by its number in adb devices
```

- **The GPU computes in 32 bits,** unless `--bits 16` asks for LiteRT's own default. The report says which. The processor always computes in 32.
- **`--place gpu` or `--place cpu`** runs only one of them, which helps with a phone that warms up. The script doesn't watch the temperature while it runs.
- **Ask the owner of the phone first.** Every `adb` command names the phone.
- **Nothing is installed.** A small program (`phone/run_model.cc`), the two libraries of LiteRT, the models and the images go to a folder of the run's own, `/data/local/tmp/atlas-recognition-check-<random>`.
- **The folder goes away at the end,** also after an error, Ctrl-C, SIGTERM or SIGHUP, and the program is stopped first. If the phone went away, the script tries again for 30 s, and then prints the command that deletes it. SIGKILL can't be covered: after one, look for the folder with `adb -s <number> shell ls /data/local/tmp`.
- **The images go in parts of 50,** each in a run of the program that loads the model again, so a phone that goes away doesn't take the finished parts with it: their answers stay in `--out`, and their times in the report. The script doesn't go on from there. The later parts aren't run, what comes next fails too unless the phone is back, and the finished answers aren't compared with the computer's.
- **Each model has a result of its own,** saved in `report.json` as soon as it is there, with the whole reason if it fails. If the detector gives nothing on the GPU, the image model is still tried there, with the computer's corners, and the report says so.
- **Time of a photo:** the median time of the detector's first look, plus the one of its second look, plus twice the one of the image model, for both ways up. Each time counts handing over the image, running and reading the answer. Left out: the first image of each part, which has a number of its own (the median, like the load), loading the models, decoding the photo, cutting the views, straightening the card and comparing it with the 902 card images.
- **Memory, in two numbers that aren't alike:** the highest resident memory of the process (VmHWM), which leaves out what the GPU's driver holds, and what Android counts for it at the end (PSS), which isn't its highest and has the GPU's memory only if the driver reports it. The first is the highest of all parts, the second comes from the first part only.
- **How it reached the GPU,** OpenCL or OpenGL, is in LiteRT's log, kept in `--out` with everything the program said.
- **Its report is never overwritten:** `--phone` and `--here` write to folders of their own, and the script stops if `--out` has the report of a phone. `--phone` also stops if it has the answers of any run.
- **It needs** the Android NDK (27.1.12297006) and `converted_models.py`'s output.
- **Limits:** a program run from a shell isn't an app, and Android may give an app other processor cores. The load time is without the cache of compiled GPU programs that an app can keep. `phone/run_model.cc` takes any other option of LiteRT's GPU engine as text, which is how that cache was tried.

## Values for the App's Tests

The app has this recognition again in Kotlin, in [`shared`](../../docs/architecture.md#from-a-photo-to-a-card). `kotlin_test_values.py` draws three photos, puts them through the code of these scripts, with a detector and an image model that only pretend, and writes what comes out to `RecognitionScenes.kt`, which the tests of `shared` compare with. Run it again after changing how a photo is viewed, straightened or compared. It takes a second and needs no photos or weights:

```sh
python tools/recognition/kotlin_test_values.py
```

## Lint and Tests

CI runs the tests on Linux, Windows and macOS. They need only the packages of `requirements-test.txt` and no photos or weights: they draw their own cards. One reads the card data, to see that every set is in one of the [groups](#trained-recognition) the trainings leave out, and that each group has about a third of the cards, so CI runs them when a set's `cards.json` changes too. What `phone_check.py` does with a phone is tested only on Linux; its options and its message for other systems, on all three. CI also checks the scripts with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. From `tools/recognition`:

```sh
pip install -r requirements-lint.txt -r requirements-test.txt --extra-index-url https://download.pytorch.org/whl/cpu
python -m unittest discover -s tests
ruff check .
ruff format --check .   # ruff format . applies the format
```

## Results

These are identification numbers on synthetic photos, with perfect labelled corners except in [Corner Error and Corner Detection](#corner-error-and-corner-detection-1), [From Photo to Card](#from-photo-to-card-1), [Both Trainings Together](#both-trainings-together), the whole cards of [Bad Photos and Covered Cards](#bad-photos-and-covered-cards-1) and [Models for the Phone](#models-for-the-phone-1), not a claim about how well the scanner works: that is measured on real photos only ([ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md)). What they mean for the app is in [ADR 0017](../../docs/adr/0017-card-recognition-by-image-with-trained-models.md).

1,754 queries (1,008 A, 746 B), on the photos rendered for #342. The older numbers, on photos with the defects of #341, are in this file's history.

### The Halves

The tuning half is every other query, and the check half the rest. Light and playmat are drawn for each photo on its own since #341, so both halves hold about the same mix. In scene A, each of the 4 lights has 24% to 27% of each half, and 88% of both halves have a playmat. In scene B, 43% of the tuning half and 42% of the check half have one, and three lights have 24% to 28%. What differs there, by chance, is the fourth light, `comfy_cafe` (27% against 18%), and the flash (23% against 16%). In the photos before #341, light and playmat alternated by photo number, so the halves were two different conditions.

The thresholds of name, points and color, the order of the rule and the weights of the score come from the older photos. #342 compared them again on the present tuning half. A value was to change only if another one gained more than 0.5 points of top-1, averaged over both image setups. One did, the name threshold of the score, where every value from 0 to 0.4 beats the old 0.6 by about as much. The tuning half doesn't choose among those: Gene Pools, which neither half has, ruled out 0, and 0.4 leaves the most margin over what is read on them ([Combined Signals](#combined-signals-1)). The rest stay.

### Image Similarity

DINOv2 small takes 45 s for all queries and the gallery, MobileNet 33 s, on an RTX 4060 Laptop, without loading the model. Peak RSS is 1.7 GB.

| Split | n | DINOv2 small top-1 | top-5 | MobileNetV3-L top-1 | top-5 |
| --- | --- | --- | --- | --- | --- |
| overall | 1754 | 64.5% | 79.0% | 50.5% | 70.2% |
| scene A (held, hand covers it) | 1008 | 58.5% | 74.3% | 51.9% | 73.0% |
| scene B (on the table) | 746 | 72.5% | 85.3% | 48.7% | 66.5% |
| flash | 339 | 61.4% | 73.7% | 50.4% | 72.0% |
| no flash | 1415 | 65.2% | 80.2% | 50.5% | 69.8% |
| visible 0.5–0.8 | 21 | 23.8% | 38.1% | 47.6% | 61.9% |
| visible 0.8–0.95 | 1082 | 58.2% | 73.7% | 51.5% | 72.7% |
| visible ≥ 0.95 | 651 | 76.2% | 89.1% | 49.0% | 66.4% |

Same name, other id: 13 at top-1 and 6 more within the top 5 for DINOv2 (mostly Kidney and Swarm copies), 13 and 9 for MobileNet. Every scene A card is touched by the hand and no scene B card is, so the hand split equals the scene split. Scene A's held cards are only 0.83 to 0.96 visible, so the visibility split mostly re-cuts the scene split. Of DINOv2's wrong names, 90% are cards of the same type and 44% of the same set, such as Fangs or Flatulence taken for Saliva.

### Card Name Reading

The same 1,754 queries with EasyOCR at the default options (transformers 5.25.0). Reading takes about 0.17 s per query on the same GPU, over the 8 name areas.

| Split | n | readable | right name | right name, of the readable | right id | true card among the name matches, of the readable |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 1754 | 88.1% | 84.5% | 95.9% | 81.0% | 98.3% |
| scene A | 1008 | 90.5% | 86.9% | 96.1% | 82.9% | 99.0% |
| scene B | 746 | 85.0% | 81.4% | 95.7% | 78.4% | 97.3% |
| flash | 339 | 87.9% | 84.1% | 95.6% | 79.6% | 98.3% |
| no flash | 1415 | 88.2% | 84.7% | 96.0% | 81.3% | 98.3% |

A readable name leaves 1.48 of the 902 cards on average, 21 at most. The best setup of #305 means its best at top-5 on the older photos: DINOv2 base, `cls+mean`, art area. On the present ones, the patch mean alone on the art area is about level with it for the image alone (84.8% / 93.0%, against 84.2% / 92.9%), and isn't used here.

With image similarity ranking them, right id:

| Split | step 1 top-1 | top-5 | with name top-1 | top-5 strict | top-5 filled |
| --- | --- | --- | --- | --- | --- |
| overall | 64.5% | 79.0% | 90.9% | 93.8% | 94.7% |
| scene A | 58.5% | 74.3% | 91.6% | 94.7% | 95.2% |
| scene B | 72.5% | 85.3% | 89.9% | 92.6% | 94.0% |
| flash | 61.4% | 73.7% | 90.6% | 92.9% | 93.5% |
| no flash | 65.2% | 80.2% | 91.0% | 94.1% | 95.0% |

| Split | best of #305 top-1 | top-5 | with name top-1 | top-5 strict | top-5 filled |
| --- | --- | --- | --- | --- | --- |
| overall | 84.2% | 92.9% | 93.3% | 96.1% | 97.1% |
| scene A | 82.3% | 92.6% | 94.6% | 97.4% | 98.1% |
| scene B | 86.6% | 93.4% | 91.4% | 94.2% | 95.7% |
| flash | 82.3% | 90.9% | 93.5% | 96.2% | 96.8% |
| no flash | 84.6% | 93.4% | 93.2% | 96.0% | 97.2% |

Counting any card with the true name as right, the combined top-1 is 91.8% with step 1's setup and 94.4% with the best one. The name fixes 176 of the best setup's top-1 misses and breaks 16 hits, each time because the reading pointed to other names.

**The threshold** trades reach for precision. On the check half, right name of the readable and combined top-1, at a margin of 0.1:

| Threshold | readable | right name, of the readable | with step 1 | with the best of #305 |
| --- | --- | --- | --- | --- |
| 0.5 | 94.6% | 90.6% | 90.6% | 91.7% |
| 0.55 | 90.0% | 94.8% | 91.4% | 93.6% |
| 0.6 | 88.7% | 95.9% | 91.6% | 94.0% |
| 0.65 | 86.4% | 97.1% | 91.6% | 94.2% |
| 0.7 | 84.3% | 97.4% | 91.0% | 93.8% |
| 0.8 | 80.8% | 97.9% | 89.5% | 93.4% |

On the tuning half, at this margin, the exact best is 0.55 with step 1 (90.4% against 90.2% at 0.6) and 0.7 with the best setup (93.0% against 92.6%). 0.6 is one value for both, in the flat part between them. No other pair of threshold and margin gains more than 0.4 points averaged over both setups. Margins from 0 to 0.3 move the combined top-1 by under 1 point at 0.6.

**Tesseract** reads far less: at scale 2, 74.5% are readable, 58.6% have the right name, and 78.7% of the readable are right. At the same threshold it takes step 1 to 75.8% top-1, but lowers the best setup of #305 to 80.5%. At the threshold and margin that suit both setups best on the tuning half (0.8 and 0), it reaches 82.8% and 90.1% on the check half: better than the image alone (65.3% and 84.8%), still behind EasyOCR (91.6% and 94.0%). These numbers come from the English data of Fedora's `tesseract-langpack-eng` 4.1.0. The scale matters little from 1.5 on: on a sixth of the queries, Tesseract gets 57.7%, 61.4% and 60.1% right names at scales 1, 1.5 and 2, and EasyOCR 85.7%, 85.7% and 84.6%.

Limits:

- Scene A reads better than scene B mostly because its cards are larger in the photo (median card width 365 px against 308 px): at similar widths, neither scene is always ahead. How often a hand covers the name wasn't measured, and real players may hold cards differently: only real photos can tell.
- In a sample of 24 unreadable names, most were blurred or noisy, two were washed out by glare and one was covered by another card. Small cards read worse: 77.5% are readable under 275 px of card width, 94.7% from 375 px.
- A name that contains another card's name (Selective Memory and Memory, Strange Matter and Strange) ties with it, so it isn't a right name by itself. Image similarity decides between them.
- The corners are the labelled ones. Corner error moves the name area too, and isn't measured here.

### Points Circle and Frame Color

The same 1,754 queries at the default options. Reading both signals takes about 22 ms per query on the CPU, opening the photo included.

**Points,** on the 1,185 queries of traits with a number, as #306 asks; the rows after the flash ones are the cards without a number, and all queries:

| Split | n | readable | right, of the readable | cards left, of the readable | true card dropped, of all n |
| --- | --- | --- | --- | --- | --- |
| overall | 1185 | 72.6% | 99.2% | 108.3 | 0.1% (1) |
| circle visible | 855 | 99.6% | 99.2% | 108.1 | 0.1% (1) |
| circle covered or out of frame | 330 | 2.4% | 100% | 133.6 | 0 |
| scene A | 692 | 56.2% | 98.7% | 109.2 | 0.1% (1) |
| scene B | 493 | 95.5% | 99.6% | 107.6 | 0 |
| flash | 224 | 73.2% | 100% | 107.1 | 0 |
| no flash | 961 | 72.4% | 99.0% | 108.6 | 0.1% (1) |
| traits with a compass star | 82 | 63.4% | 96.2% | 44.2 | 2.4% (2) |
| cards without a circle | 487 | 0% | – | – | 0 |
| all queries | 1754 | 52.0% | 99.0% | 104.7 | 0.2% (3) |

**Color,** on the 1,267 queries of traits; the cards with no color in `cards.json` are apart:

| Split | n | readable | right, of the readable | cards left, of the readable | true card dropped, of all n |
| --- | --- | --- | --- | --- | --- |
| overall | 1267 | 87.4% | 97.5% | 135.0 | 0.9% (11) |
| scene A | 734 | 88.7% | 97.7% | 134.3 | 1.0% (7) |
| scene B | 533 | 85.6% | 97.1% | 135.9 | 0.8% (4) |
| flash | 240 | 84.2% | 98.0% | 137.0 | 0.4% (1) |
| no flash | 1027 | 88.1% | 97.3% | 134.5 | 1.0% (10) |
| one color | 947 | 89.5% | 99.6% | 145.7 | 0.3% (3) |
| two colors | 77 | 89.6% | 78.3% | 41.8 | 0 |
| all four colors | 8 | 25.0% | 0% | 144.0 | 0 |
| colorless | 235 | 80.0% | 95.7% | 120.9 | 3.4% (8) |
| dominant, any color | 216 | 76.4% | 92.1% | 139.0 | 3.2% (7) |
| no color in the data | 487 | 1.2% | 0% | 138.3 | 1.2% (6) |
| all queries | 1754 | 63.5% | 96.9% | 135.0 | 1.0% (17) |

**Together,** over all queries: at least one signal is readable on 70.4% (96.9% of the traits) and leaves 59.7 cards on average. The true card is dropped on 1.1% (20). Image similarity re-run only on the cards left, right id:

| Split | step 1 top-1 | top-5 | with points | top-5 | with color | top-5 | with both | top-5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 64.5% | 79.0% | 70.3% | 85.3% | 68.0% | 85.3% | 74.9% | 89.5% |
| scene A | 58.5% | 74.3% | 63.6% | 80.7% | 62.2% | 81.6% | 68.9% | 86.5% |
| scene B | 72.5% | 85.3% | 79.4% | 91.6% | 75.7% | 90.3% | 82.8% | 93.6% |
| flash | 61.4% | 73.7% | 66.7% | 81.4% | 63.4% | 80.8% | 70.8% | 87.6% |
| no flash | 65.2% | 80.2% | 71.2% | 86.2% | 69.0% | 86.4% | 75.8% | 90.0% |

| Split | best of #305 top-1 | top-5 | with points | top-5 | with color | top-5 | with both | top-5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 84.2% | 92.9% | 88.9% | 95.7% | 86.5% | 94.4% | 90.3% | 96.1% |
| scene A | 82.3% | 92.6% | 86.6% | 95.2% | 85.4% | 94.1% | 88.7% | 95.7% |
| scene B | 86.6% | 93.4% | 92.1% | 96.2% | 87.9% | 94.6% | 92.4% | 96.5% |
| flash | 82.3% | 90.9% | 86.1% | 94.7% | 84.4% | 92.0% | 88.2% | 94.7% |
| no flash | 84.6% | 93.4% | 89.6% | 95.9% | 87.0% | 94.9% | 90.7% | 96.4% |

With step 1's setup, both signals fix 192 top-1 misses and break 10 hits. With the best setup of #305, points fix 86 and break 2, color fixes 56 and breaks 15, and both fix 124 and break 17. So on top of the best setup color adds 1.3 points of top-1 to what points give, and 0.4 at top-5.

**The thresholds** hold on the tuning half of the present photos: no other value there, of points threshold and margin or of frame threshold and patches, gains more than 0.3 points. On the check half, one changed at a time and the others at their defaults, over all queries for the drops and the top-1 (each signal alone):

| Points threshold | readable | right, of the readable | read on cards without a circle | true card dropped | with step 1 | with the best of #305 |
| --- | --- | --- | --- | --- | --- | --- |
| 0.3 | 83.7% | 91.7% | 25 | 53 | 67.5% | 84.3% |
| 0.4 | 78.1% | 97.7% | 3 | 6 | 71.4% | 89.2% |
| 0.5 | 75.9% | 98.9% | 0 | 1 | 71.7% | 89.4% |
| 0.6 | 74.8% | 99.1% | 0 | 1 | 71.6% | 89.4% |
| 0.7 | 71.9% | 99.3% | 0 | 0 | 71.3% | 89.4% |
| 0.8 | 62.0% | 100.0% | 0 | 0 | 70.4% | 88.6% |

| Frame threshold | readable | right, of the readable | read on cards without a color | true card dropped | with step 1 | with the best of #305 |
| --- | --- | --- | --- | --- | --- | --- |
| 0.7 | 94.5% | 98.2% | 20 | 25 | 68.1% | 86.0% |
| 0.75 | 91.8% | 97.8% | 12 | 16 | 68.3% | 86.7% |
| 0.8 | 88.7% | 97.7% | 3 | 6 | 69.2% | 87.5% |
| 0.85 | 84.5% | 98.1% | 1 | 3 | 69.3% | 87.5% |
| 0.9 | 70.0% | 97.1% | 0 | 1 | 68.2% | 87.1% |

- **Frame threshold and patches matter most.** Too low, Ages and other cards without a frame get a color, and on the tuning half the signal then hurts with the best setup: 82.0% at a threshold of 0.7 and 82.8% with 3 patches, against 83.5% with images alone.
- **Little effect:** a points margin from 0 to 0.06, a share from 0.6 to 0.9 and a gray limit from 0.15 to 0.3 move the top-1 by under 0.9 points.
- **`--exact`** leaves 112 cards instead of 135, but drops the true card 16 times instead of 6: better with step 1 (69.7% against 69.2%), worse with the best setup (86.3% against 87.5%).
- **Color drops** the true card 11 times on the tuning half and 6 on the check half, few enough for the difference to be chance.

**The white line pays off:** without it (raw colors everywhere, the same gray limit as beside a gold line) color drops 25 traits instead of 11.

Limits:

- **Colorless dominants read as blue** on 6 of the 11 traits dropped by color. Their line is gold, so it can't be used to cancel the light. Of the 42 queries of colorless dominants, 17 read right, 6 as blue and 19 are unreadable. Of the other 5 drops, 2 are purple and 2 colorless, all read as red, and 1 is blue read as colorless. 6 of the 11 are in photos with one of the 4 light setups, `aft_lounge`.
- **Few cards for some values:** with the query's own card left out of its template, 13 of the 1,754 readings change: 11 negative values lose their minus sign, one 5 becomes unreadable, and 17 isn't read, since it then has no template. A new card with a rare value would read worse than this table says.
- **One circle fits no template:** Opposable Thumbs has a "?" (`points: null` too). In two of its photos it was read as a 2, which drops it. The third card dropped by points is a Fangs with its circle half under a finger, whose 1 was read as -1.
- **Legends of Enderas frames** vary a lot: 90 of the 160 unreadable traits are from that set, which has 144 of the 1,267 queries.
- **Circles labelled visible are nearly all read:** 3 of the 855 with a number are not, and none of the 3 is under another card. In the photos before #341 it was 20, of which 8 were mostly or fully covered by another card that the label didn't count.
- **Fixed constants:** the frame hues, the gray and gold limits, and the number box (its size, shift, shade blur and color channel) were set while looking at all queries of the photos before #341. They weren't changed on the present ones.
- The corners are the labelled ones. Corner error moves the circle and the frame lines too, and isn't measured here.

### Combined Signals

The same 1,754 queries at the default options. Right id, over all queries; the last column is the top-1 on the check half:

| Step 1's setup (DINOv2 small) | top-1 | top-5 | top-5 strict | top-1, check half |
| --- | --- | --- | --- | --- |
| image alone | 64.5% | 79.0% | – | 65.3% |
| with name | 90.9% | 94.7% | 93.8% | 91.6% |
| with points | 70.3% | 85.3% | 85.3% | 71.6% |
| with color | 68.0% | 85.3% | 85.3% | 69.2% |
| rule, without color | 91.4% | 96.0% | 95.3% | 92.0% |
| rule | 92.6% | 96.4% | 95.7% | 93.6% |
| weighted score, without color | 93.7% | 97.4% | – | 93.8% |
| weighted score | 94.5% | 98.1% | – | 94.6% |
| weighted score, readable names only | 93.3% | 97.0% | – | 93.8% |

| Best setup of #305 (DINOv2 base) | top-1 | top-5 | top-5 strict | top-1, check half |
| --- | --- | --- | --- | --- |
| image alone | 84.2% | 92.9% | – | 84.8% |
| with name | 93.3% | 97.1% | 96.1% | 94.0% |
| with points | 88.9% | 95.7% | 95.7% | 89.4% |
| with color | 86.5% | 94.4% | 94.4% | 87.5% |
| rule, without color | 94.6% | 98.1% | 97.3% | 95.7% |
| rule | 95.2% | 98.4% | 97.6% | 96.0% |
| weighted score, without color | 95.6% | 98.7% | – | 95.8% |
| weighted score | 96.1% | 99.3% | – | 96.4% |
| weighted score, readable names only | 96.0% | 98.9% | – | 96.6% |

By scene and flash, top-1 / top-5:

| Split | n | step 1 alone | rule | weighted score | best of #305 alone | rule | weighted score |
| --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 1754 | 64.5% / 79.0% | 92.6% / 96.4% | 94.5% / 98.1% | 84.2% / 92.9% | 95.2% / 98.4% | 96.1% / 99.3% |
| scene A | 1008 | 58.5% / 74.3% | 92.7% / 96.0% | 94.3% / 97.9% | 82.3% / 92.6% | 95.5% / 98.6% | 96.5% / 99.3% |
| scene B | 746 | 72.5% / 85.3% | 92.6% / 96.8% | 94.8% / 98.3% | 86.6% / 93.4% | 94.6% / 98.1% | 95.6% / 99.2% |
| flash | 339 | 61.4% / 73.7% | 92.3% / 95.9% | 94.1% / 97.9% | 82.3% / 90.9% | 94.7% / 97.6% | 95.9% / 99.1% |
| no flash | 1415 | 65.2% / 80.2% | 92.7% / 96.5% | 94.6% / 98.1% | 84.6% / 93.4% | 95.3% / 98.6% | 96.2% / 99.3% |
| scene A, flash | 196 | 54.1% / 67.3% | 92.9% / 96.4% | 94.9% / 98.5% | 81.1% / 90.3% | 95.9% / 98.5% | 96.9% / 99.5% |
| scene B, flash | 143 | 71.3% / 82.5% | 91.6% / 95.1% | 93.0% / 97.2% | 83.9% / 91.6% | 93.0% / 96.5% | 94.4% / 98.6% |
| tuning half | 877 | 63.6% / 77.7% | 91.7% / 95.7% | 94.4% / 98.1% | 83.5% / 92.9% | 94.3% / 98.3% | 95.9% / 99.4% |
| check half | 877 | 65.3% / 80.3% | 93.6% / 97.0% | 94.6% / 98.1% | 84.8% / 92.9% | 96.0% / 98.5% | 96.4% / 99.1% |

A card with the true name under another id (Kidney, Swarm) counts as a miss here. At top-1 it happens 17 times with the rule and with the score on step 1's setup, 22 with each on the best one.

**Use of each signal by the rule:**

| Split | points used | name used | color used | no signal | cards left, if any used | true card dropped |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 52.0% | 87.7% | 62.5% | 4.2% | 5.7 | 1.5% (26) |
| scene A | 40.4% | 90.4% | 63.8% | 4.3% | 5.0 | 1.2% (12) |
| scene B | 67.7% | 84.0% | 60.7% | 4.2% | 6.5 | 1.9% (14) |
| flash | 52.2% | 87.0% | 59.0% | 5.0% | 5.3 | 1.8% (6) |
| no flash | 51.9% | 87.8% | 63.3% | 4.0% | 5.7 | 1.4% (20) |
| tuning half | 49.6% | 87.2% | 61.0% | 4.7% | 6.1 | 2.1% (18) |
| check half | 54.4% | 88.1% | 64.0% | 3.8% | 5.2 | 0.9% (8) |

**The rule drops the true card** on 26 queries (1.5%): 20 by the name, 3 by color and 3 by points. It sets the name aside 8 times and color 17 times, for contradicting a more trusted signal. The score fixes 23 top-1 misses of the rule on the best setup and breaks 6; on step 1's setup it fixes 43 and breaks 10. A rule with a stricter name (threshold 0.7, margin 0.2, among the best on the tuning half with the best setup) reaches 95.8% on the check half there, against 96.4% for the score, but falls to 92.8% with step 1's setup, against 94.6%.

**Color,** added to the other signals: in the rule it fixes 24 top-1 misses and breaks 3 on step 1's setup, and fixes 12 and breaks 3 on the best one. In the score it fixes 16 and breaks 1, and fixes 10 and breaks 1.

**By which signals were readable,** top-1 / top-5:

| Readable | n | step 1 alone | weighted score | best of #305 alone | weighted score |
| --- | --- | --- | --- | --- | --- |
| name | 1546 | 67.2% / 81.4% | 98.1% / 99.9% | 86.9% / 94.6% | 98.3% / 99.7% |
| no name | 208 | 44.2% / 61.1% | 67.8% / 84.6% | 63.5% / 80.3% | 79.8% / 95.7% |
| only name + points + color | 703 | 65.7% / 80.4% | 98.7% / 99.9% | 85.2% / 93.9% | 98.7% / 99.9% |
| only name + points | 102 | 62.7% / 78.4% | 99.0% / 100.0% | 84.3% / 93.1% | 99.0% / 99.0% |
| only name + color | 295 | 59.0% / 71.9% | 98.3% / 100.0% | 89.2% / 95.9% | 98.3% / 100.0% |
| only name | 446 | 76.0% / 89.9% | 96.9% / 99.8% | 88.8% / 95.3% | 97.5% / 99.6% |
| only points + color | 88 | 43.2% / 60.2% | 73.9% / 92.0% | 56.8% / 78.4% | 80.7% / 98.9% |
| only points | 19 | 47.4% / 52.6% | 52.6% / 84.2% | 52.6% / 57.9% | 73.7% / 84.2% |
| only color | 27 | 25.9% / 51.9% | 66.7% / 74.1% | 63.0% / 77.8% | 81.5% / 96.3% |
| nothing | 74 | 51.4% / 67.6% | 64.9% / 79.7% | 74.3% / 89.2% | 79.7% / 94.6% |

With every signal, the small model passes the large one alone (94.5% against 84.2% at top-1), and stays 1.6 points behind the large one with the same signals (96.1%). Where the name is readable the gap is 0.2 points; where it isn't, it is 12 points (67.8% against 79.8%).

**Gallery limited to some sets,** top-1 / top-5, always with the query's own set. The report also has each set alone and Classic plus one expansion:

| Sets | mean cards | step 1 alone | rule | weighted score | best of #305 alone | rule | weighted score |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 123 | 72.5% / 86.5% | 95.4% / 98.4% | 96.8% / 99.1% | 88.5% / 96.7% | 96.9% / 99.5% | 97.7% / 99.9% |
| 2 | 204 | 70.9% / 85.5% | 94.8% / 97.9% | 96.2% / 98.9% | 87.2% / 95.8% | 96.4% / 99.2% | 97.3% / 99.8% |
| 3 | 288 | 69.4% / 83.6% | 94.2% / 97.7% | 95.8% / 98.9% | 86.3% / 95.0% | 96.2% / 99.0% | 97.1% / 99.6% |
| 5 | 461 | 68.2% / 81.7% | 93.8% / 97.1% | 95.5% / 98.6% | 85.8% / 94.2% | 95.9% / 98.7% | 97.1% / 99.5% |
| 7 | 644 | 66.5% / 80.3% | 93.4% / 96.8% | 95.3% / 98.3% | 85.2% / 93.6% | 95.7% / 98.6% | 96.6% / 99.4% |
| 10 | 902 | 64.5% / 79.0% | 92.6% / 96.4% | 94.5% / 98.1% | 84.2% / 92.9% | 95.2% / 98.4% | 96.1% / 99.3% |

**Main confusions left:** the only pairs that repeat with the score on the best setup are Spring and Summer Nightflower Island, 3 times each, taken for Nightflower Island. In all, 46 top-1 misses there are wrong names. In 35 of them the name was not readable; 13 are between cards of the same set and 33 between cards of the same card type. On step 1's setup there are 79 wrong names, 64 of them without a readable name.

**The name threshold of the score** was 0.6 before #342, the one of the rule. Top-1 by threshold, with the weights unchanged:

| Name counts from | step 1, tuning half | best of #305, tuning half | mean, tuning half | step 1, check half | best of #305, check half |
| --- | --- | --- | --- | --- | --- |
| 0 (every reading) | 94.5% | 95.9% | 95.2% | 94.6% | 96.2% |
| 0.3 | 94.5% | 95.9% | 95.2% | 94.8% | 96.4% |
| 0.4 | 94.4% | 95.9% | 95.2% | 94.6% | 96.4% |
| 0.5 | 93.8% | 95.8% | 94.8% | 94.3% | 96.4% |
| 0.6 (readable names only) | 92.7% | 95.4% | 94.1% | 93.8% | 96.6% |
| 0.7 | 91.7% | 95.3% | 93.5% | 92.8% | 96.1% |

On the tuning half, 0.4 gains 1.1 points over 0.6 (1.7 with step 1's setup, 0.5 with the best one), and from 0 to 0.4 the values are level. On the check half it gains 0.8 points with step 1's setup but loses 0.2 with the best one, where it fixes 3 queries and breaks 5. The rule and the name alone keep 0.6: no other threshold and margin gains more than 0.4 points there.

**Gene Pools** rule out 0 among those level values. They have no name, so whatever is read on one can only raise the other cards. No query of scenes A and B is a Gene Pool, so a one-off check, which the script doesn't include, took the 784 of scene C that are face up, at least 50% visible and at least 150 px wide, on 283 tables. Half are under 173 px wide, and only 55 are 200 px or more:

| Name counts from | step 1 top-1 | top-5 | best of #305 top-1 | top-5 |
| --- | --- | --- | --- | --- |
| 0 (every reading) | 76.3% | 89.7% | 43.5% | 57.9% |
| 0.3 | 76.4% | 89.7% | 44.0% | 58.7% |
| 0.4 | 76.4% | 89.7% | 44.0% | 58.7% |
| 0.6 (readable names only) | 76.4% | 89.7% | 44.0% | 58.7% |

A Gene Pool prints only numbers, but the reader also takes some for letters, such as F, D or T. That gives 184 of the 784 a name similarity above 0, and with no threshold a few queries are lost. From 0.3 up, Gene Pools do as well as at 0.6. The score takes 0.4 for its margin: the highest similarity measured on a Gene Pool is 0.33, and 12 of them reach 0.3, while none comes near 0.4.

**The weights** hold with the new threshold: of 336 combinations of the three, compared at each threshold on the tuning half, none gains more than 0.1 points over them, averaged over both setups. They sit in a flat part of the sweep: with the name between 0.3 and 0.5, points between 0.05 and 0.3, or color between 0.05 and 0.15, one changed at a time, the top-1 moves by under 0.5 points on either half and setup.

Limits:

- **The choice doesn't depend on the split.** In a one-off check, which the script doesn't include, on 1,000 random halves, the weighted score with these weights beat the rule in all of them on both setups, even with the rule's order and name threshold refitted on each half (in 90% of them, by 1.4 to 3.0 points of top-1 with step 1's setup and 0.6 to 1.5 with the best one).
- Both halves come from the same cards and generator, so neither says anything about real photos, where the weights may need another fit.
- The thresholds of the points and color readers are the ones chosen for each signal alone. Only the name's were chosen in the combination.
- The best setup of #305 was its best at top-5 for the image alone on the older photos. On the present ones the patch mean on the art area is about level with it (84.8% / 93.0%, against 84.2% / 92.9%), and wasn't tried in the combination.
- A few constants of the points and color readers were set on all queries of the older photos (see [their limits](#points-circle-and-frame-color-1)). The photos are new, but the cards are the same, so the check half isn't fully unseen for them.
- With the best setup, the lower name threshold helps on the tuning half and hurts on the check half, each by a few queries: there its effect is about zero. The gain is with step 1's setup.
- **No query of scenes A and B is a Gene Pool,** so no table above but the one of the one-off counts them. Even without a name bonus on other cards, the score finds only 76.4% and 44.0% of them. Those are small in the photo, and larger ones were hardly measured (6 are over 275 px wide).
- Few queries have only points (19) or only color (27) readable, so those rows are rough.
- The corners are the labelled ones. Corner error affects every signal at once, and isn't measured here.

### Corner Error and Corner Detection

The same 1,754 queries, DINOv2 base with `cls+mean`. Each cell is top-1 / top-5.

**Corner error**, by size, as a share of the card's width (3.4 px for 1% of a median card):

| whole card | 0% | 1% | 2% | 3% | 4% | 5% | 6% | 8% | 10% |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 81.9% / 92.1% | 79.2% / 90.6% | 77.5% / 90.4% | 77.7% / 91.0% | 78.5% / 91.6% | 78.7% / 91.4% | 78.2% / 91.6% | 78.3% / 91.5% | 78.2% / 91.0% |
| scene A | 80.6% / 92.2% | 79.0% / 90.8% | 77.6% / 91.1% | 78.4% / 92.1% | 79.4% / 92.9% | 79.7% / 92.8% | 80.3% / 93.2% | 80.2% / 92.5% | 80.3% / 92.4% |
| scene B | 83.6% / 92.1% | 79.6% / 90.3% | 77.5% / 89.5% | 76.8% / 89.7% | 77.3% / 89.8% | 77.5% / 89.7% | 75.5% / 89.4% | 75.9% / 90.2% | 75.5% / 89.3% |
| flash | 78.8% / 90.6% | 76.7% / 90.0% | 74.6% / 90.0% | 76.1% / 89.7% | 74.6% / 91.2% | 76.4% / 90.6% | 76.1% / 90.0% | 73.2% / 89.1% | 74.3% / 89.4% |
| no flash | 82.6% / 92.5% | 79.9% / 90.7% | 78.2% / 90.5% | 78.1% / 91.4% | 79.4% / 91.7% | 79.3% / 91.7% | 78.7% / 91.9% | 79.6% / 92.1% | 79.2% / 91.4% |

| art area | 0% | 1% | 2% | 3% | 4% | 5% | 6% | 8% | 10% |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 84.2% / 92.9% | 82.3% / 91.8% | 78.4% / 91.6% | 75.9% / 90.7% | 73.9% / 89.0% | 72.5% / 88.1% | 70.4% / 86.3% | 67.0% / 84.1% | 65.3% / 82.0% |
| scene A | 82.3% / 92.6% | 80.3% / 90.9% | 76.1% / 90.9% | 73.3% / 90.4% | 72.7% / 88.4% | 70.5% / 87.3% | 67.9% / 85.9% | 64.9% / 83.2% | 62.9% / 81.3% |
| scene B | 86.6% / 93.4% | 85.1% / 93.0% | 81.6% / 92.5% | 79.4% / 91.2% | 75.5% / 89.8% | 75.1% / 89.1% | 73.7% / 86.9% | 69.8% / 85.3% | 68.5% / 82.8% |
| flash | 82.3% / 90.9% | 79.1% / 91.4% | 75.2% / 91.4% | 72.6% / 91.2% | 68.1% / 88.2% | 67.6% / 86.4% | 64.9% / 83.5% | 59.3% / 80.8% | 58.7% / 79.6% |
| no flash | 84.6% / 93.4% | 83.1% / 91.9% | 79.2% / 91.6% | 76.7% / 90.6% | 75.3% / 89.2% | 73.6% / 88.5% | 71.7% / 87.0% | 68.8% / 84.9% | 66.9% / 82.5% |

**The tolerated error is about 2% of the card's width.** On the art area, the better setup with exact corners, top-5 falls by 1.1 points at 1%, 1.4 at 2% and 2.2 at 3%. Two more draws of the random error (`--seed 318` and `319`) give 0.7 and 0.7 points at 1%, 1.9 and 2.4 at 2%, and 4.2 and 3.5 at 3%. So 1% stays under 2 points in every draw, 2% in two of the three, and 3% in none. By scene, over the 3 draws, 2% costs 2.5 points in scene A and 1.1 in scene B, which passes 2 points at 3%.

The whole card behaves differently: it loses 1.5 to 2 points of top-5, and 2 to 3 of top-1, as soon as the corners move by 1%, then stays almost flat up to 10%. It never passes 2 points of top-5 in the 3 draws, so it gives no target. A one-off check on a quarter of the queries, which the script doesn't include, points to the strip of background that enters the crop: the card's outline shrunk by 3% around its center gained 3.9 points of top-5 and 7.1 of top-1 over the exact one, and enlarged by 1% it lost 0.5 and 2.2.

**Unknown orientation**, with the labelled corners:

| Split | whole card, known | unknown | right orientation | art area, known | unknown | right orientation |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 81.9% / 92.1% | 80.8% / 89.8% | 90.8% | 84.2% / 92.9% | 82.3% / 90.3% | 92.9% |
| scene A | 80.6% / 92.2% | 79.7% / 90.2% | 92.9% | 82.3% / 92.6% | 80.4% / 89.5% | 93.0% |
| scene B | 83.6% / 92.1% | 82.3% / 89.3% | 87.9% | 86.6% / 93.4% | 84.9% / 91.3% | 92.9% |
| flash | 78.8% / 90.6% | 76.4% / 85.5% | 83.8% | 82.3% / 90.9% | 81.4% / 88.8% | 94.1% |
| no flash | 82.6% / 92.5% | 81.8% / 90.8% | 92.4% | 84.6% / 93.4% | 82.5% / 90.6% | 92.7% |

**Detectors**, finding the main card. The errors are of the found cards. The median and the 90th percentile take every corner by itself. The corner error of the test above moves all 4 corners, so a card is within a size only when its worst corner is. The last column counts those cards at 2%, about the most identification tolerates. Within 1%, which costs less than 2 points in every draw, there are far fewer: overall 16.1% for `sam2`, 7.4% for `lines` and 2.0% for `contours`:

| Detector | Split | found | median error | 90th percentile | worst corner, 90th percentile | all 4 corners within 2% |
| --- | --- | --- | --- | --- | --- | --- |
| `contours` | overall | 67.6% | 6.5% | 26.0% | 38.3% | 6.4% |
| `contours` | scene A | 62.8% | 9.8% | 26.6% | 38.2% | 6.0% |
| `contours` | scene B | 74.1% | 4.0% | 25.2% | 38.4% | 6.9% |
| `contours` | flash | 68.1% | 4.7% | 27.2% | 40.9% | 6.5% |
| `contours` | no flash | 67.5% | 6.8% | 25.9% | 37.4% | 6.4% |
| `contours` | tuning half | 66.7% | 6.1% | 26.4% | 40.1% | 6.2% |
| `contours` | check half | 68.5% | 6.7% | 25.7% | 37.3% | 6.7% |
| `lines` | overall | 77.5% | 1.3% | 25.0% | 42.2% | 36.4% |
| `lines` | scene A | 87.1% | 1.5% | 24.8% | 42.8% | 32.3% |
| `lines` | scene B | 64.5% | 1.2% | 25.3% | 39.5% | 43.9% |
| `lines` | flash | 77.6% | 1.2% | 22.4% | 37.8% | 37.6% |
| `lines` | no flash | 77.5% | 1.4% | 25.6% | 43.8% | 36.1% |
| `lines` | tuning half | 76.5% | 1.4% | 24.3% | 41.9% | 36.8% |
| `lines` | check half | 78.4% | 1.3% | 25.4% | 42.5% | 36.0% |
| `sam2` | overall | 97.6% | 0.9% | 4.3% | 14.6% | 45.7% |
| `sam2` | scene A | 99.5% | 0.8% | 4.8% | 16.3% | 42.2% |
| `sam2` | scene B | 95.0% | 0.9% | 3.7% | 13.2% | 50.8% |
| `sam2` | flash | 98.2% | 0.9% | 4.6% | 15.2% | 45.3% |
| `sam2` | no flash | 97.5% | 0.9% | 4.3% | 14.5% | 45.8% |
| `sam2` | tuning half | 97.5% | 0.9% | 4.5% | 15.4% | 46.0% |
| `sam2` | check half | 97.7% | 0.9% | 4.2% | 14.2% | 45.5% |

From photo to card, orientation unknown, a card not found counted as wrong. "Labelled" is the same with the labelled corners:

| Setup | Split | labelled | `contours` | `lines` | `sam2` | `sam2`, of the found |
| --- | --- | --- | --- | --- | --- | --- |
| whole card | overall | 80.8% / 89.8% | 48.1% / 57.6% | 57.3% / 66.8% | 73.7% / 84.6% | 75.5% / 86.7% |
| whole card | scene A | 79.7% / 90.2% | 43.4% / 54.0% | 63.1% / 75.0% | 75.7% / 88.3% | 76.1% / 88.7% |
| whole card | scene B | 82.3% / 89.3% | 54.4% / 62.6% | 49.5% / 55.6% | 70.9% / 79.6% | 74.6% / 83.8% |
| whole card | flash | 76.4% / 85.5% | 45.7% / 56.9% | 53.7% / 64.6% | 70.2% / 82.3% | 71.5% / 83.8% |
| whole card | no flash | 81.8% / 90.8% | 48.6% / 57.8% | 58.2% / 67.3% | 74.5% / 85.2% | 76.4% / 87.4% |
| whole card | tuning half | 79.8% / 89.1% | 47.3% / 56.8% | 56.3% / 65.8% | 74.1% / 83.1% | 76.0% / 85.3% |
| whole card | check half | 81.8% / 90.5% | 48.8% / 58.5% | 58.3% / 67.7% | 73.2% / 86.1% | 74.9% / 88.1% |
| art area | overall | 82.3% / 90.3% | 41.4% / 51.5% | 52.6% / 62.1% | 73.7% / 83.9% | 75.5% / 86.0% |
| art area | scene A | 80.4% / 89.5% | 37.3% / 46.7% | 56.5% / 67.5% | 71.9% / 84.0% | 72.3% / 84.5% |
| art area | scene B | 84.9% / 91.3% | 46.9% / 57.9% | 47.2% / 55.0% | 76.1% / 83.8% | 80.1% / 88.1% |
| art area | flash | 81.4% / 88.8% | 40.1% / 47.2% | 52.8% / 62.5% | 70.5% / 81.7% | 71.8% / 83.2% |
| art area | no flash | 82.5% / 90.6% | 41.7% / 52.5% | 52.5% / 62.0% | 74.5% / 84.5% | 76.4% / 86.7% |
| art area | tuning half | 81.4% / 90.3% | 41.6% / 51.4% | 51.4% / 61.5% | 72.7% / 83.5% | 74.6% / 85.6% |
| art area | check half | 83.1% / 90.2% | 41.2% / 51.5% | 53.7% / 62.8% | 74.7% / 84.4% | 76.4% / 86.4% |

SAM 2 takes 0.15 s per photo on the same GPU; `contours` takes 0.09 s and `lines` 0.08 s on the CPU, with other programs running.

Limits:

- **The main card is always near the center** of these photos: its center is at most 6% of the photo's sides away. All three detectors rely on that, and the ranges of size and distance they accept were set around photos framed the same way. Real photos may be framed differently.
- **The detectors were tuned on older photos** with the same scenes and framing, so no half of the present ones was used to set them.
- In scene B, SAM 2 mostly misses cards that another card covers: it finds 79.2% of the 154 cards less than 98% visible, and 99.2% of the others. Of the 32 it misses there, 24 have no quadrilateral it accepts, 3 outline the other card, 3 a shape 0.4 times the card and 2 a shape 2.0 to 2.4 times the card.
- `lines` takes the lines of the table for the card: in scene B it finds 51.3% on a playmat, 74.2% without one, and 25.2% on the checked cloth. `contours` often stops at the card's inner frame, which is why its error is large.
- The random error moves each corner on its own, by the same distance. A detector's errors vary in size and can move all corners together, so an equal median doesn't mean equal accuracy. SAM 2's median corner is off by 0.9%, but all 4 corners are within 2% on only 45.7% of the cards it finds.
- A wrong orientation can still give the right card, so the orientation is right less often than it costs top-5.

### From Photo to Card

The check half, 877 photos that the trained detector never saw. Step 1's setup is the small image model (DINOv2 small), and the best setup of #305 the large one (DINOv2 base).

**Yes: the trained detector beats SAM 2 by more than chance, with both image models.** The right card comes first 2.9 points more often with the small model and 1.8 with the large one. It has a tenth of SAM 2's parameters. The limits below say how far this goes.

Each cell is top-1 / top-5, and the brackets hold the 95% interval of the difference.

| Small model | n | `sam2` | trained | difference in top-1, points | only trained right | only `sam2` right |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 91.2% / 94.9% | 94.1% / 97.1% | +2.9 [+1.4, +4.3] | 35 | 10 |
| scene A | 504 | 93.1% / 96.6% | 95.0% / 97.2% | +2.0 [+0.2, +3.8] | 15 | 5 |
| scene B | 373 | 88.7% / 92.5% | 92.8% / 97.1% | +4.0 [+1.3, +6.7] | 20 | 5 |
| scene B, covered by another card | 77 | 74.0% / 75.3% | 87.0% / 92.2% | +13.0 [+3.9, +22.1] | 12 | 2 |
| scene B, not covered | 296 | 92.6% / 97.0% | 94.3% / 98.3% | +1.7 [-0.3, +3.7] | 8 | 3 |
| flash | 153 | 91.5% / 96.1% | 92.8% / 96.1% | +1.3 [-2.0, +4.6] | 4 | 2 |
| no flash | 724 | 91.2% / 94.6% | 94.3% / 97.4% | +3.2 [+1.5, +4.8] | 31 | 8 |

| Large model | n | `sam2` | trained | difference in top-1, points | only trained right | only `sam2` right |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 93.0% / 95.9% | 94.9% / 97.7% | +1.8 [+0.5, +3.2] | 26 | 10 |
| scene A | 504 | 94.6% / 97.4% | 95.6% / 97.6% | +1.0 [-0.2, +2.2] | 8 | 3 |
| scene B | 373 | 90.9% / 93.8% | 93.8% / 97.9% | +2.9 [+0.3, +5.6] | 18 | 7 |
| scene B, covered by another card | 77 | 75.3% / 75.3% | 87.0% / 92.2% | +11.7 [+1.3, +22.1] | 13 | 4 |
| scene B, not covered | 296 | 94.9% / 98.6% | 95.6% / 99.3% | +0.7 [-1.0, +2.7] | 5 | 3 |
| flash | 153 | 91.5% / 96.1% | 92.2% / 96.7% | +0.7 [-1.3, +2.6] | 2 | 1 |
| no flash | 724 | 93.4% / 95.9% | 95.4% / 97.9% | +2.1 [+0.6, +3.6] | 24 | 9 |

**Corners.** The median error takes every corner of the found cards by itself, as a share of the card's width:

| Split | n | found, `sam2` | trained | median error, `sam2` | trained | all 4 corners within 2%, of all cards, `sam2` | trained |
| --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 97.7% | 99.8% | 0.9% | 0.6% | 44.5% | 60.8% |
| scene A | 504 | 99.4% | 100.0% | 0.8% | 0.6% | 40.9% | 54.2% |
| scene B | 373 | 95.4% | 99.5% | 0.9% | 0.6% | 49.3% | 69.7% |
| scene B, covered by another card | 77 | 79.2% | 97.4% | 1.0% | 0.7% | 31.2% | 15.6% |
| scene B, not covered | 296 | 99.7% | 100.0% | 0.9% | 0.6% | 54.1% | 83.8% |
| flash | 153 | 98.7% | 99.3% | 0.9% | 0.6% | 48.4% | 63.4% |
| no flash | 724 | 97.5% | 99.9% | 0.9% | 0.6% | 43.6% | 60.2% |

On covered cards the trained detector finds more, but fewer have all 4 corners right. On the 60 of them that both find, its three best corners are nearer the labelled ones than SAM 2's, but its worst corner is further off: a median of 5.2% of the width, against 3.4% (a one-off check, not in the script).

**How sure the app can be**, on the check half, with the points chosen on the tuning half. Each cell is the share that opens directly / the share of those that are wrong (and how many):

| Wrong at most | small model, `sam2` | trained | large model, `sam2` | trained |
| --- | --- | --- | --- | --- |
| 0.5% | 83.4% / 0.1% (1) | 87.8% / 0.1% (1) | 87.8% / 0.1% (1) | 91.1% / 0.0% (0) |
| 1% (proposed) | 88.4% / 0.8% (6) | 90.5% / 0.8% (6) | 91.0% / 0.6% (5) | 92.7% / 0.9% (7) |
| 2% | 89.7% / 1.1% (9) | 93.3% / 1.7% (14) | 93.6% / 1.9% (16) | 95.8% / 1.9% (16) |
| 5% | 95.1% / 4.7% (39) | 97.0% / 3.9% (33) | 96.8% / 4.1% (35) | 99.9% / 5.0% (44) |

The certainty at the proposed point, the least the first card must be ahead of the second to open directly, is 0.0553 with SAM 2 and 0.0529 with the trained detector for the small model, and 0.0496 and 0.0455 for the large one.

**What labelled corners would still add.** The same photos and the same weighted score, with the signals read for #342 on the labelled corners. There the right way up is known, while a detector's card is read both ways up. Top-1:

| Split | n | small model: `sam2` | trained | labelled | large model: `sam2` | trained | labelled |
| --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 91.2% | 94.1% | 94.6% | 93.0% | 94.9% | 96.4% |
| scene A | 504 | 93.1% | 95.0% | 94.8% | 94.6% | 95.6% | 96.6% |
| scene B | 373 | 88.7% | 92.8% | 94.4% | 90.9% | 93.8% | 96.0% |
| scene B, covered by another card | 77 | 74.0% | 87.0% | 93.5% | 75.3% | 87.0% | 93.5% |
| scene B, not covered | 296 | 92.6% | 94.3% | 94.6% | 94.9% | 95.6% | 96.6% |

With the small model, the trained detector is 0.6 points behind labelled corners, with an interval that includes zero [-1.7, +0.6]. With the large one it is 1.5 points behind [-2.4, -0.6]. This comparison was a one-off check that the script doesn't include.

**The training:** 3,743 photos to train on and 413 held out, 1,917 of them the extra ones. All 60 epochs ran, in 42 minutes on an RTX 4060 Laptop, and the 53rd was the best. The measurement of both detectors took 34 minutes. The whole run peaked at 5.6 GB of memory, page cache included. On that GPU SAM 2 takes 0.15 s per photo and the trained detector 0.01 s, which says nothing about the time on a phone.

Limits:

- **Much of the gain is on few cards.** Cards covered by another one are 77 of the 877 photos, and give 10 of the 25 photos gained with the small model and 9 of the 16 with the large one. On the uncovered cards of scene B the interval includes zero with both models, and on scene A with the large one, so there the lead may be chance. The same goes for the 153 photos with flash, with both models.
- **The detector learned from the generator that measures it:** the same hands, tables, playmats and lights. SAM 2's network never saw them, though the thresholds and the main card rule of our `sam2` detector were compared on older photos of the same generator ([Corner Error and Corner Detection](#corner-error-and-corner-detection)). Part of the lead may not hold on real photos, and nothing here measures how much. Synthetic numbers choose between options, they don't promise accuracy ([ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md)).
- **The points of certainty come from photos the detector learned from.** At the 1% point, the check half stays under 1% wrong with both detectors and both models. At the 5% point the trained detector with the large model opens all but one photo and is slightly over, with 5.0% wrong (44 of 876).
- **One training, one seed.** The intervals cover the draw of the photos, not how much another training would change.

### Trained Recognition

The check half, 877 photos that no training saw, with labelled corners. The small model is DINOv2 small (step 1's setup) and the large one DINOv2 base (the best setup of #305).

**Yes, for both models: training beats the untrained model, and on sets it never saw the trained model stays level.** Top-1 with all signals:

| | untrained | trained with the photo's set | trained without it |
| --- | --- | --- | --- |
| Small model | 94.6% (47 wrong) | 99.4% (5 wrong) | 99.0% (9 wrong) |
| Large model | 96.4% (32 wrong) | 99.2% (7 wrong) | 98.9% (10 wrong) |

So a new set would get 4.3 points more than today with the small model and 2.5 with the large one, without training again. The limits below say how far this goes.

In the tables, each cell is top-1 / top-5. The differences are in top-1, in points, with their 95% interval. The last column is the comparison [on as many photos](#trained-recognition), without Kidney and Swarm: 855 photos.

**All signals.** Small model:

| | n | untrained | trained with the set | without it | with the set minus untrained | with the set minus without it | without it minus untrained | on as many photos, minus without it |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 94.6% / 98.1% | 99.4% / 100.0% | 99.0% / 99.8% | +4.8 [+3.3, +6.4] | +0.5 [-0.2, +1.1] | +4.3 [+3.0, +5.8] | +0.2 [-0.2, +0.7] |
| scene A | 504 | 94.8% / 97.6% | 99.2% / 100.0% | 99.0% / 99.8% | +4.4 [+2.4, +6.3] | +0.2 [-0.6, +1.0] | +4.2 [+2.4, +6.2] | +0.2 [0.0, +0.6] |
| scene B | 373 | 94.4% / 98.7% | 99.7% / 100.0% | 98.9% / 99.7% | +5.4 [+3.2, +7.8] | +0.8 [-0.3, +1.9] | +4.6 [+2.4, +6.7] | +0.3 [-0.6, +1.1] |
| group 1 | 282 | 92.6% / 96.8% | 99.3% / 100.0% | 98.6% / 99.6% | +6.7 [+3.5, +9.9] | +0.7 [-0.7, +2.1] | +6.0 [+3.2, +9.2] | +0.4 [0.0, +1.1] |
| group 2 | 330 | 95.5% / 99.4% | 99.4% / 100.0% | 99.1% / 100.0% | +3.9 [+1.8, +6.4] | +0.3 [-0.9, +1.5] | +3.6 [+1.8, +5.8] | 0.0 [-0.9, +0.9] |
| group 3 | 265 | 95.8% / 97.7% | 99.6% / 100.0% | 99.2% / 99.6% | +3.8 [+1.5, +6.0] | +0.4 [0.0, +1.1] | +3.4 [+1.5, +5.7] | +0.4 [0.0, +1.1] |

Large model:

| | n | untrained | trained with the set | without it | with the set minus untrained | with the set minus without it | without it minus untrained | on as many photos, minus without it |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 96.4% / 99.1% | 99.2% / 99.9% | 98.9% / 99.9% | +2.9 [+1.7, +4.0] | +0.3 [-0.1, +0.8] | +2.5 [+1.4, +3.6] | -0.1 [-0.6, +0.2] |
| scene A | 504 | 96.6% / 98.8% | 99.4% / 99.8% | 99.0% / 99.8% | +2.8 [+1.4, +4.4] | +0.4 [-0.4, +1.2] | +2.4 [+1.0, +4.0] | -0.2 [-1.0, +0.4] |
| scene B | 373 | 96.0% / 99.5% | 98.9% / 100.0% | 98.7% / 100.0% | +2.9 [+1.1, +4.8] | +0.3 [0.0, +0.8] | +2.7 [+1.1, +4.6] | 0.0 [0.0, 0.0] |
| group 1 | 282 | 95.0% / 98.6% | 99.3% / 100.0% | 98.2% / 100.0% | +4.3 [+2.1, +6.7] | +1.1 [0.0, +2.5] | +3.2 [+1.1, +5.7] | +0.4 [0.0, +1.1] |
| group 2 | 330 | 97.3% / 99.7% | 98.8% / 100.0% | 98.8% / 100.0% | +1.5 [-0.3, +3.3] | 0.0 [-0.9, +0.9] | +1.5 [-0.3, +3.3] | -0.6 [-1.5, 0.0] |
| group 3 | 265 | 96.6% / 98.9% | 99.6% / 99.6% | 99.6% / 99.6% | +3.0 [+1.1, +5.3] | 0.0 [0.0, 0.0] | +3.0 [+1.1, +5.3] | 0.0 [0.0, 0.0] |

**Image alone.** Small model:

| | n | untrained | trained with the set | without it | with the set minus untrained | with the set minus without it | without it minus untrained | on as many photos, minus without it |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 65.3% / 80.3% | 99.3% / 99.8% | 98.6% / 99.7% | +34.0 [+30.9, +37.2] | +0.7 [-0.1, +1.5] | +33.3 [+30.2, +36.5] | +0.4 [-0.2, +0.9] |
| scene A | 504 | 60.3% / 76.2% | 99.2% / 99.8% | 98.8% / 99.6% | +38.9 [+34.5, +43.3] | +0.4 [-0.4, +1.2] | +38.5 [+34.3, +42.9] | 0.0 [0.0, 0.0] |
| scene B | 373 | 72.1% / 85.8% | 99.5% / 99.7% | 98.4% / 99.7% | +27.3 [+22.8, +31.9] | +1.1 [-0.3, +2.7] | +26.3 [+21.7, +30.8] | +0.8 [-0.6, +2.2] |
| group 1 | 282 | 56.7% / 73.4% | 98.9% / 99.6% | 97.9% / 99.3% | +42.2 [+36.2, +47.9] | +1.1 [-0.7, +2.8] | +41.1 [+35.1, +47.2] | +0.4 [-0.7, +1.5] |
| group 2 | 330 | 67.9% / 81.8% | 99.4% / 100.0% | 99.1% / 100.0% | +31.5 [+26.4, +36.7] | +0.3 [-0.6, +1.2] | +31.2 [+26.1, +36.4] | 0.0 [-0.9, +0.9] |
| group 3 | 265 | 71.3% / 85.7% | 99.6% / 99.6% | 98.9% / 99.6% | +28.3 [+23.0, +33.6] | +0.8 [0.0, +1.9] | +27.5 [+22.3, +32.8] | +0.8 [0.0, +1.9] |

Large model:

| | n | untrained | trained with the set | without it | with the set minus untrained | with the set minus without it | without it minus untrained | on as many photos, minus without it |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 877 | 84.8% / 92.9% | 98.9% / 99.8% | 98.1% / 99.8% | +14.0 [+11.6, +16.4] | +0.8 [0.0, +1.6] | +13.2 [+10.9, +15.6] | +0.6 [0.0, +1.2] |
| scene A | 504 | 82.5% / 92.1% | 98.8% / 99.8% | 98.6% / 99.8% | +16.3 [+13.1, +19.6] | +0.2 [-0.8, +1.2] | +16.1 [+12.9, +19.4] | +0.2 [-0.4, +0.8] |
| scene B | 373 | 87.9% / 94.1% | 98.9% / 99.7% | 97.3% / 99.7% | +11.0 [+7.8, +14.2] | +1.6 [+0.5, +2.9] | +9.4 [+6.4, +12.6] | +1.1 [+0.3, +2.2] |
| group 1 | 282 | 80.5% / 90.4% | 98.6% / 99.6% | 96.8% / 100.0% | +18.1 [+13.5, +22.7] | +1.8 [0.0, +3.5] | +16.3 [+12.1, +20.9] | +1.5 [+0.4, +3.0] |
| group 2 | 330 | 88.5% / 96.1% | 98.5% / 100.0% | 98.2% / 100.0% | +10.0 [+6.7, +13.6] | +0.3 [-0.9, +1.5] | +9.7 [+6.4, +13.3] | 0.0 [-0.9, +0.9] |
| group 3 | 265 | 84.9% / 91.7% | 99.6% / 99.6% | 99.2% / 99.2% | +14.7 [+10.6, +19.2] | +0.4 [0.0, +1.1] | +14.3 [+10.2, +18.5] | +0.4 [0.0, +1.1] |

**The weights of the combined score.** Chosen again for the untrained models, they change no accuracy above. The trained ones keep the present weights, except the small model that saw every set: it gives the name no weight.

**The trainings:** 1,725 photos taught and 192 decided when to stop, all of them from the 1,917 extra ones. The trainings without a group had 1,010 to 1,123 photos. Everything ran on 2026-12-27 on an RTX 4060 Laptop in 103 minutes, without an interruption. With a short trial before it, it peaked at 5.8 GB of memory, page cache included, and 1.4 GB of swap. The best epoch, of those that ran:

| | every set | without group 1 | without group 2 | without group 3 |
| --- | --- | --- | --- | --- |
| Small model | 23 of 29 | 19 of 25 | 26 of 30 | 29 of 30 |
| Large model | 30 of 30 | 13 of 19 | 28 of 30 | 19 of 25 |

Limits:

- **The photos and the card images come from the same files.** The card in a synthetic photo is the very image it is compared with, and the photos that teach come from the same scenes and simulated camera as the ones that measure. The model may have learned to undo our camera. The sets left out don't show that, because their photos come from the same camera. A printed card differs from its file in ways nothing here measures ([ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md)).
- **What counts as level is still for the maintainer to settle.** The yes uses a margin of 2 points. The interval of the fall ends at 1.1 points with the small model and 0.8 with the large one, so any margin from 1.2 points up gives the same yes for both. With 1 point, only the large one would get it.
- **By group, the photos tell less.** In group 1, with all signals, the interval of the fall ends at 2.1 points with the small model and 2.5 with the large one. In group 2 the gain of the large model may be chance.
- **With the image alone, the large model does fall in scene B:** 1.6 points [0.5, 2.9], and still 1.1 [0.3, 2.2] on as many photos. On as many photos it also falls in group 1, by 1.5 points [0.4, 3.0]. These are 4 to 6 photos each, among many splits. No other split has an interval of the fall all above zero, and none has with all signals.
- **Near the ceiling, small differences mean little.** The trained models get 5 to 10 of the 877 photos wrong. Two trainings had their best epoch at 29 or 30 of 30, so more epochs might still help.
- **One seed per training.** The intervals cover the draw of the photos, not how much another training would change.

#### Checks Outside the Script

Three one-off comparisons for the ADR, from the similarities and signals the run saved, on the same photos and with the same kind of interval. The script doesn't include them.

**Small or large?** No clear difference between the trained models. Top-1, in points, small minus large:

| | trained with the set | trained without it |
| --- | --- | --- |
| all signals | +0.2 [-0.3, +0.8] | +0.1 [-0.6, +0.8] |
| image alone | +0.5 [0.0, +1.0] | +0.6 [-0.3, +1.5] |

**Are the name, the points and the color still worth reading?** They add little to a trained model. "Without the name" is image, points and color, with the weights of the last two chosen again on the tuning half, by the script's rule: they stay at 0.2 and 0.1. Top-1:

| | image alone | without the name | all signals | all signals minus image alone, points | all signals minus without the name, points |
| --- | --- | --- | --- | --- | --- |
| Small, with the set | 99.3% | 99.4% | 99.4% | +0.1 [0.0, +0.3] | 0.0 [0.0, 0.0] |
| Small, without it | 98.6% | 98.9% | 99.0% | +0.3 [-0.1, +0.8] | +0.1 [-0.2, +0.5] |
| Large, with the set | 98.9% | 99.0% | 99.2% | +0.3 [-0.1, +0.8] | +0.2 [-0.2, +0.7] |
| Large, without it | 98.1% | 98.6% | 98.9% | +0.8 [+0.2, +1.4] | +0.2 [-0.2, +0.7] |

The small model that saw every set already gave the name no weight, so for it the last column can only be zero. Only the large model without the set gains more than chance explains from the other signals together. The name, the one signal that needs a text reader, adds at most 0.2 points, which may be chance in every row.

**What does the small model without the set still get wrong,** with all signals? 9 photos, and 6 of them are cards that exist in nearly the same drawing: a Swarm of Classic taken for another one (3), the Age Spring Nightflower Island of the Nightflower Island set taken for the Age Nightflower Island of Mokoko Village (2), which print different names, and Honor of Mokoko Village taken for Honor of the Nightflower Island set (1). The other 3 are Ethereal taken for Collective, Migratory for Mitosis, and Tiny Shells for Fall Nightflower Island. 5 are in scene A and 4 in scene B, none with flash.

### Both Trainings Together

What the app would do from the photo to the card, with both trained models: the detector of #338 finds the corners, and the image models of #339 compare the card both ways up. A one-off measurement on 2026-12-27 for [ADR 0017](../../docs/adr/0017-card-recognition-by-image-with-trained-models.md), from the detections, signals and weights the two runs saved. Of its rows, a script here repeats only the one ADR 0017 chose, the small trained model with the image alone and the trained detector ([Models for the Phone](#models-for-the-phone)). Its rows with untrained image models and all signals give the numbers of [From Photo to Card](#from-photo-to-card-1) again.

Each cell is top-1 / top-5 on the check half, 877 photos:

| Detector | Image model | image alone | image, points and color | all signals |
| --- | --- | --- | --- | --- |
| `sam2` | small, untrained | 53.8% / 69.3% | 65.7% / 82.9% | 91.2% / 94.9% |
| `sam2` | small, trained with the photo's set | 96.9% / 97.3% | 97.1% / 97.7% | 97.1% / 97.7% |
| `sam2` | small, trained without it | 96.0% / 97.1% | 96.2% / 97.3% | 96.6% / 97.4% |
| `sam2` | large, untrained | 74.9% / 84.7% | 80.4% / 90.2% | 93.0% / 95.9% |
| `sam2` | large, trained with the photo's set | 96.6% / 97.4% | 96.6% / 97.4% | 96.7% / 97.4% |
| `sam2` | large, trained without it | 96.1% / 97.1% | 96.4% / 97.4% | 96.6% / 97.5% |
| trained | small, untrained | 59.3% / 72.3% | 71.7% / 87.2% | 94.1% / 97.1% |
| trained | small, trained with the photo's set | 98.9% / 99.3% | 98.9% / 99.5% | 98.9% / 99.5% |
| trained | small, trained without it | 98.1% / 99.0% | 98.2% / 99.2% | 98.7% / 99.3% |
| trained | large, untrained | 78.4% / 87.6% | 85.9% / 94.0% | 94.9% / 97.7% |
| trained | large, trained with the photo's set | 98.6% / 99.4% | 98.7% / 99.5% | 98.7% / 99.4% |
| trained | large, trained without it | 98.1% / 99.3% | 98.4% / 99.4% | 99.0% / 99.5% |

The weights of the combined score are the ones chosen in [Trained Recognition](#trained-recognition-1), and 0.2 for the points and 0.1 for the color without the name.

- **Against today's models:** the small trained model with the image alone and the trained detector get 7.6 points more [5.8, 9.6] than the small untrained one with `sam2` and all signals, and 5.8 more [4.2, 7.5] than the large one. On sets the model never saw, 6.8 [5.0, 8.8] and 5.0 [3.4, 6.7].
- **The trained detector still helps a trained model:** with the small one and the image alone, 1.9 points [0.9, 3.0] more than `sam2`, and 2.1 [1.0, 3.1] on sets it never saw.
- **Small or large, with the image alone:** no clear difference, +0.2 [-0.3, +0.8] for the small one and 0.0 [-0.9, +0.9] on sets they never saw.
- **The other signals** change nothing for the small model on sets it saw. On sets it never saw they give 0.7 points [0.1, 1.4]. The name gives 0.6 of them [0.0, 1.1], which may be chance.
- **Cards covered by another one,** 77 photos: 96.1% with the small trained model, the image alone and the trained detector, and 90.9% on sets it never saw.

**How sure the app can be,** with the trained detector and the image alone. The points are chosen on the tuning half. Each cell is the share of the check half that opens directly (photos) / how many of them are wrong:

| Wrong at most | small, trained with the set | small, trained without it | large, trained with the set |
| --- | --- | --- | --- |
| 0.5% | 98.1% (860) / 2 | 97.0% (851) / 4 | 98.2% (861) / 4 |
| 1% | 99.0% (868) / 6 | 98.1% (860) / 8 | 99.4% (872) / 9 |

At 0.5%, the first card has to be at least 0.0806 ahead of the second with the small model that saw every set, and 0.0554 with the ones trained without the photo's set.

**Reading the other signals only in doubt,** when the card wouldn't open directly at the 0.5% point: 17 of the 877 photos with the small model that saw every set, and 26 on sets it never saw. The wrong ones stay at 10 on sets it saw. On sets it never saw they go from 17 to 13, a gain of 0.5 points [0.0, 1.0] that may be chance, against 11 when the signals are always read.

**Time:** on an RTX 4060 Laptop, over 50 photos, the detector and the small model take 31 ms per photo together, and EasyOCR 330 ms more, since it reads the 8 name areas both ways up. This says nothing about the time on a phone.

Limits: those of [From Photo to Card](#from-photo-to-card-1) and [Trained Recognition](#trained-recognition-1) hold here too. The photos have only the mild blur, noise and compression of `phone_cam.py`, so nothing here says how the models do on a clearly bad photo.

### Bad Photos and Covered Cards

`train_card_model.py` and `bad_and_covered.py` on 2026-12-30, on an RTX 4060 Laptop, held to 3 processor cores and 6 GB of memory, besides swap: 152 minutes for the 8 trainings and 27 for the measurement.

**Yes: on the original photos the new model is at least as good as today's,** +0.6 [+0.0, +1.1] points. It is far better on covered cards and on the photos that are hard for today's, also on sets it never saw. Where today's already does well, as in the dark or with a weak defect, it gains little, and some of that may be chance.

**Whole cards,** 877 photos of the check half, from the photo to the card, by the image alone. Each percentage is the top-1, and each difference is in points with its 95% interval. The last three columns say how many photos open directly and how many of those are wrong, with the set seen and by margin (today's at 0.0806):

| Photos | today | new | new minus today | today, set unseen | new, set unseen | new minus today, set unseen | open / wrong: today | new, 0.0806 | new, 0.0405 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| original | 98.9% | 99.4% | +0.6 [+0.0, +1.1] | 98.1% | 98.9% | +0.8 [+0.1, +1.6] | 860 / 2 | 866 / 1 | 869 / 2 |
| blur, weak | 96.8% | 98.5% | +1.7 [+0.8, +2.6] | 94.6% | 97.9% | +3.3 [+1.9, +4.7] | 837 / 6 | 856 / 4 | 863 / 5 |
| blur, medium | 86.8% | 97.0% | +10.3 [+8.1, +12.4] | 78.7% | 95.7% | +17.0 [+14.4, +19.5] | 680 / 13 | 835 / 5 | 858 / 14 |
| blur, strong | 40.4% | 88.3% | +47.9 [+44.6, +51.2] | 34.5% | 84.6% | +50.1 [+46.8, +53.5] | 280 / 47 | 754 / 17 | 800 / 40 |
| focus, weak | 97.7% | 99.2% | +1.5 [+0.6, +2.4] | 97.7% | 98.4% | +0.7 [-0.2, +1.6] | 852 / 2 | 859 / 1 | 867 / 2 |
| focus, medium | 89.1% | 95.4% | +6.4 [+4.7, +8.2] | 82.7% | 93.8% | +11.2 [+8.9, +13.5] | 734 / 21 | 821 / 4 | 844 / 12 |
| focus, strong | 31.8% | 75.8% | +44.0 [+40.6, +47.3] | 25.3% | 67.4% | +42.1 [+38.8, +45.4] | 224 / 61 | 598 / 20 | 693 / 59 |
| darkness, weak | 98.7% | 99.1% | +0.3 [-0.1, +0.8] | 98.3% | 98.9% | +0.6 [-0.2, +1.4] | 862 / 3 | 866 / 1 | 871 / 3 |
| darkness, medium | 98.9% | 99.4% | +0.6 [+0.1, +1.1] | 98.4% | 98.9% | +0.5 [-0.3, +1.2] | 863 / 3 | 864 / 1 | 871 / 3 |
| darkness, strong | 98.7% | 99.3% | +0.6 [+0.0, +1.1] | 97.6% | 98.7% | +1.1 [+0.1, +2.2] | 858 / 4 | 859 / 0 | 867 / 3 |
| glare, weak | 96.1% | 98.2% | +2.1 [+0.9, +3.3] | 93.5% | 97.7% | +4.2 [+2.9, +5.7] | 818 / 9 | 847 / 1 | 858 / 4 |
| glare, medium | 93.4% | 96.7% | +3.3 [+1.8, +4.9] | 90.1% | 95.9% | +5.8 [+3.9, +7.8] | 788 / 6 | 815 / 2 | 848 / 12 |
| glare, strong | 92.6% | 94.4% | +1.8 [+0.2, +3.5] | 89.3% | 93.7% | +4.5 [+2.4, +6.5] | 774 / 10 | 801 / 7 | 831 / 18 |
| few pixels, weak | 98.4% | 99.3% | +0.9 [+0.3, +1.6] | 97.8% | 98.6% | +0.8 [+0.0, +1.7] | 858 / 2 | 866 / 2 | 869 / 2 |
| few pixels, medium | 97.4% | 98.7% | +1.4 [+0.5, +2.4] | 95.0% | 98.3% | +3.3 [+2.1, +4.7] | 833 / 2 | 863 / 2 | 866 / 4 |
| few pixels, strong | 81.1% | 97.0% | +16.0 [+13.5, +18.5] | 71.2% | 96.2% | +25.1 [+22.2, +28.1] | 593 / 18 | 835 / 7 | 861 / 14 |
| compression, weak | 98.4% | 99.0% | +0.6 [+0.0, +1.1] | 97.7% | 98.5% | +0.8 [-0.1, +1.7] | 859 / 4 | 861 / 2 | 869 / 3 |
| compression, medium | 96.8% | 98.7% | +1.9 [+1.0, +3.0] | 95.6% | 97.4% | +1.8 [+0.7, +3.1] | 839 / 6 | 852 / 1 | 863 / 2 |
| compression, strong | 78.1% | 93.2% | +15.0 [+12.7, +17.6] | 73.9% | 87.2% | +13.3 [+10.7, +16.0] | 652 / 28 | 773 / 11 | 829 / 32 |

- **Where the gain isn't from having seen the defect:** compression never teaches, and at its strongest the new model still gets 15.0 points more. Few pixels teaches at the same widths, so its gain says only that the model learned it.
- **On a set it never saw,** the new model loses 0.6 [0.0, 1.1] points on the original photos and 1.4 [0.3, 2.4] with a medium blur. It loses the most in the worst photos: 8.4 [5.9, 10.8] with a strong blur of focus and 5.9 [4.1, 7.8] with strong compression.
- **What the image model can't fix:** in a strong blur of focus the detector doesn't find the card in 11.2% of the photos, and in a strong shake in 5.7%. In the others it misses at most 1.7%.
- **The margin stays at 0.08,** and not at the 0.0405 that the rule of ADR 0017 gives with this model. The rule chooses on the original photos, where the new model is rarely wrong, so it doesn't see what a smaller margin does to bad ones. On the original photos, 0.0405 opens 3 more, and 2 wrong cards instead of 1. Over the 18 rows of bad photos it opens 403 more, and 144 of those are wrong: 232 wrong cards instead of 88.

**Covered cards,** 1,263 in 106 whole piles, with the labelled corners and by the visible strip alone. Few piles show 45% of a card, so those two rows say little:

| In sight | Strip | cards | today | new | new minus today | today, set unseen | new, set unseen | new minus today, set unseen |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| bottom, face value | the tallest that fits | 957 | 37.5% | 93.9% | +56.4 [+53.3, +59.6] | 26.1% | 89.3% | +63.2 [+60.1, +66.3] |
| bottom, face value | 45% | 3 | 33.3% | 100.0% | +66.7 [+0.0, +100.0] | 33.3% | 100.0% | +66.7 [+0.0, +100.0] |
| bottom, face value | 35% | 663 | 39.5% | 95.8% | +56.3 [+52.5, +60.0] | 27.1% | 91.1% | +63.9 [+60.3, +67.6] |
| bottom, face value | 28% | 957 | 36.8% | 91.7% | +55.0 [+51.8, +58.2] | 25.7% | 85.9% | +60.2 [+57.0, +63.3] |
| bottom, face value | 22% | 957 | 33.4% | 83.8% | +50.4 [+46.9, +53.7] | 23.4% | 79.8% | +56.4 [+53.1, +59.8] |
| bottom, face value | 17% | 957 | 25.5% | 78.2% | +52.7 [+49.3, +56.0] | 19.0% | 74.5% | +55.5 [+52.2, +58.8] |
| top, name | the tallest that fits | 306 | 39.9% | 94.1% | +54.2 [+48.7, +60.1] | 30.7% | 85.0% | +54.2 [+48.7, +60.1] |
| top, name | 45% | 34 | 70.6% | 100.0% | +29.4 [+14.7, +44.1] | 67.6% | 97.1% | +29.4 [+14.7, +44.1] |
| top, name | 35% | 233 | 42.1% | 95.7% | +53.6 [+47.2, +60.1] | 34.3% | 83.7% | +49.4 [+42.9, +56.2] |
| top, name | 28% | 306 | 20.6% | 89.9% | +69.3 [+64.0, +74.8] | 14.4% | 85.3% | +70.9 [+65.7, +76.1] |
| top, name | 22% | 306 | 19.6% | 82.7% | +63.1 [+57.5, +68.6] | 10.5% | 71.2% | +60.8 [+55.2, +66.3] |
| top, name | 17% | 306 | 16.0% | 43.8% | +27.8 [+21.9, +33.7] | 10.1% | 37.6% | +27.5 [+21.9, +33.0] |

- **The shorter the strip, the fewer it tells apart,** and the name suffers the most: with 17% of the card in sight, less than half of the tops are right.
- **Today's model** was never taught strips, and is compared here in the same way, with the same part of the card images.

**Limits:** the photos are synthetic, and so are the defects, one at a time. The covered cards have the labelled corners, since no detector here finds several cards. The [other limits](#bad-photos-and-covered-cards) of the measurement hold too: no sleeved cards, cards attached to a host or cards covered sideways.

### Models for the Phone

`converted_models.py` on 2026-12-27, with the two models ADR 0017 chose, and then `phone_check.py` [on a phone](#on-a-phone). The image model was trained again after that ([Bad Photos and Covered Cards](#bad-photos-and-covered-cards)): what its conversion changes is in [The New Image Model](#the-new-image-model), on the computer only.

#### On the Computer

`corners.tflite` takes 6.1 MB and `cards.tflite` 44.0 MB. PyTorch gives again the numbers of [Both Trainings Together](#both-trainings-together), photo by photo.

On the check half, 877 photos:

| | PyTorch, 32 bits | LiteRT, processor (computes in 32 bits) | LiteRT, graphics card (computes in 16 bits) |
| --- | --- | --- | --- |
| top-1 | 98.9% (867) | 98.7% (866) | 98.9% (867) |
| top-5 | 99.3% (871) | 99.3% (871) | 99.3% (871) |
| top-1 minus PyTorch, 95% interval | | -0.1 points [-0.3, 0.0] | 0.0 [0.0, 0.0] |
| photos with another first card | | 1 | 0 |
| worst corner more than 2% of the card's width from PyTorch's | | 2 photos | 6 photos |
| margin for 0.5% wrong, from the tuning half | 0.0806 | 0.0801 | 0.0758 |
| open directly with it / wrong | 860 / 2 | 859 / 1 | 861 / 2 |
| open directly with 0.0806 / wrong | 860 / 2 | 859 / 1 | 860 / 2 |

- **Yes,** computing in 32 bits: it isn't worse than PyTorch by more than chance, and [a phone](#on-a-phone) gave the same first cards on its processor (100 photos) and on its GPU (the 94 photos it finished). In 16 bits the graphics card isn't worse either, but it didn't predict the phone's GPU, where 16 bits gave other cards.
- **The margin stays at 0.08.** On the processor, the one chosen again opens the same 859 photos as 0.0806. On the graphics card, one more.
- **The photo that changed,** `b_1323.jpg`, is a Swarm that becomes another Swarm of the same set, with nearly the same drawing. PyTorch was already unsure of it, 0.005 ahead. It is among the first 5 on both sides.
- **The corners** differ by 0.02% of the card's width on the median photo on the processor, and 0.07% on the graphics card. The table below has every photo where the worst corner moved more than 2%. The first card stays right in all of them, at least 0.226 ahead of the second.
  | Photo | Ran on | From PyTorch's | PyTorch's from the label | This one's from the label |
  | --- | --- | --- | --- | --- |
  | `a_1283` | processor | 0.730 | 0.388 | 0.299 |
  | `b_1111` | processor | 0.052 | 0.029 | 0.027 |
  | `b_1725` | graphics card | 0.284 | 0.302 | 0.152 |
  | `b_1081` | graphics card | 0.235 | 0.120 | 0.118 |
  | `b_1345` | graphics card | 0.099 | 0.228 | 0.284 |
  | `b_1621` | graphics card | 0.075 | 0.136 | 0.067 |
  | `a_1701` | graphics card | 0.053 | 0.080 | 0.029 |
  | `a_1159` | graphics card | 0.020 | 0.118 | 0.101 |

  Each number is the worst corner, as a share of the card's width. PyTorch's own corner was already more than 2% off in all of them.
- **On a GPU:** both models ran whole on the one of this computer (RTX 4060 Laptop, through WebGPU), 854 and 205 operations. LiteRT's older check of what a GPU accepts found nothing against either file, but it also passed the version that this engine refused, so it proves little.

#### The New Image Model

`converted_models.py` on 2026-12-30, with the image model of [Bad Photos and Covered Cards](#bad-photos-and-covered-cards-1) and the same corner detector. The files have the same sizes. On the check half, 877 photos:

| | PyTorch, 32 bits | LiteRT, processor (computes in 32 bits) | LiteRT, graphics card (computes in 16 bits) |
| --- | --- | --- | --- |
| top-1 | 99.4% (872) | 99.4% (872) | 99.3% (871) |
| top-5 | 99.7% (874) | 99.7% (874) | 99.7% (874) |
| top-1 minus PyTorch, 95% interval | | 0.0 points [0.0, 0.0] | -0.1 [-0.3, 0.0] |
| photos with another first card | | 0 | 1 |
| margin for 0.5% wrong, from the tuning half | 0.0405 | 0.0407 | 0.0326 |
| open directly with 0.0806 / wrong | 866 / 1 | 866 / 1 | 865 / 1 |

- **Yes:** the converted model isn't worse than PyTorch by more than chance, on the processor or on the graphics card.
- **The photo that changed,** `a_1583.jpg`, on the graphics card, is a Fwip that becomes a Wisdom Stick, of the same set. PyTorch was already unsure of it, 0.003 ahead, so it opens directly on none of them. It is among the first 5 on all.
- **Not run on a phone.** Everything in [On a Phone](#on-a-phone) is of the earlier image model.

#### On a Phone

A Xiaomi 12 (Snapdragon 8 Gen 1, SM8450, Android 15). Its GPU ran both models whole, through OpenCL.

**The whole way on 100 photos of the check half,** against LiteRT on the computer's processor, which has 99 right:

| | Processor, 4 threads (32 bits) | GPU in 16 bits | GPU in 32 bits |
| --- | --- | --- | --- |
| right | 99 of 100 | 84 of 100 | 94 of 94 |
| right on the computer, same photos | 99 | 99 | 94 |
| photos with another first card | 0 | 16 | 0 |
| worst corner, median photo / highest, share of the card's width | 0.00000 / 0.00003 | 0.008 / 0.720 | 0.00001 / 0.00005 |
| worst corner more than 2% away | 0 photos | 8 photos | 0 photos |
| each photo | 483 ms | 88 ms | about 150 ms, a sum |
| detector: each look, first and second | 56 and 57 ms | 13 and 12 ms | 20 to 21 ms |
| image model: each image | 185 ms | 32 ms | 54 ms * |
| load, detector / image model | 0.1 s / 0.2 s | 2.6 to 3.0 s / 2.6 s | 2.0 to 2.3 s / 2.4 s * |
| highest resident memory, detector / image model | 115 / 190 MB | 144 / 288 MB | 134 / 334 MB * |
| PSS at the end, detector / image model | 98 / 170 MB | 89 / 165 MB | 85 / 206 MB * |

\* From the runs on 30 photos below.

**Why 94 photos:** the USB connection dropped in both runs in 32 bits, about 12 s after the image model started. The phone didn't restart and the program's log shows no error, though how it ended was lost. It didn't happen in the shorter runs nor in the 41 s on the processor. Why isn't known. The detector had already done the 100 photos, both times. In the second run the image model had written 189 of its 200 answers, both ways up of 94 photos. They were pulled from the phone and compared by hand, not by the report of `phone_check.py`: at least 0.9999999 alike to the computer's processor on the same images (cosine), and the same first card in all 94. What the program had said of its times was lost. Since then the script sends the images in parts, which hasn't run on a phone.

**Why the GPU got other cards:** each model alone, on 30 of those photos, with the corners and views of the computer, so an error of the detector doesn't reach the image model. The 30 were **picked because of the failures**: the 16 photos with another first card above, and 14 without. So the cards right among them are not an accuracy.

| On the GPU | 16 bits | 32 bits |
| --- | --- | --- |
| image model: alike to the computer's (cosine), mean / worst of 60 images | 0.591 / 0.282 | 1.000 / 1.000 |
| image model: photos of the 30 with another first card | 14 | 0 |
| detector, first look: worst corner, median / highest of 30 | 0.016 / 0.486 | 0.000 / 0.000 |
| detector, second look: worst corner, median / highest of 30 | 0.005 / 0.073 | 0.000 / 0.000 |
| each look / each image | 10 / 32 ms | 21 / 54 ms |
| load, detector / image model | 2.7 / 2.6 s | 2.0 / 2.4 s |
| highest resident memory, detector / image model | 143 / 286 MB | 134 / 334 MB |

- **The 16 bits are the cause, in both models.** In 32 bits the same GPU, with the same files, gave the computer's answers. The weights can stay in 16 bits.
- **Why 16 bits fail there isn't known.** The layer norm of the published conversion doesn't repair it: with it, none of the 60 answers was a number.
- **A photo in 32 bits takes about 150 ms.** That is a sum, two looks of 20 ms and two images of 54 ms, from different runs. In the runs of the saved programs below, an image took 58 ms.
- **Saved GPU programs:** with LiteRT's program cache, in 32 bits, the image model loaded in 2.7 s the first time and 0.6 s the second, with the same answers. The cache takes 88 MB on the phone, and the detector's 12 MB. It also costs memory: the image model's highest resident memory was 502 MB on the load that writes the cache and 395 MB on the next, against 334 MB without it. The second load of the detector wasn't measured.
- **Limits:** one phone. Its screen was locked about twice during the runs on the 30 photos, and it isn't known in which, so the times of those runs and of the saved programs may be affected.

These are the same synthetic photos as before, so nothing here says how the models do on real cards.
