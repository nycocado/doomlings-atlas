# Recognition Test Without Training

Step 1 of the card scanner plan (#300, #302): how well do off-the-shelf image models identify a card once it is straightened? It measures identification alone, without a corner detector, on the synthetic photos of [tools/synth](../synth/README.md).

## The Assets

The straightened crops and the failure contact sheets show card art, © Doomlings LLC and used with permission by Doomlings Atlas only ([Doomlings Assets](../../CONTRIBUTING.md#doomlings-assets)). The output (`out/`) never goes into git or anywhere public. The card art is read in place from `assets/doomlings/`, never copied, and the model weights are downloaded into `~/.cache`, never committed.

## What It Measures

- **Queries:** the main card of each scene A and B photo, the one held or the one placed on the table. `scene.py` labels it first, so it is `cards[0]` of each label. Face-down cards and cards with `visible_fraction` under 0.5 (`--min-visible`) are skipped; in the current data set none are, since scene A redraws a held card under 0.55.
- **Straightening:** a homography from the 4 labelled corners (top-left, top-right, bottom-right, bottom-left of the printed face, [LABELS.md](../synth/LABELS.md)) to a 541 × 757 crop, the size of the card art.
- **Gallery:** every card image of `assets/doomlings/*/cards.json` (902, card backs not included). A label `id` is a `cards.json` id, whose `image` names the file.
- **Matching:** query and gallery are resized to 224 × 308 (63:88, a multiple of DINOv2's 14 px patch), normalized for ImageNet (the transparent rounded corners of the card art go mid-gray), embedded, and ranked by cosine similarity.
- **Models:** DINOv2 small (`facebook/dinov2-small` at a pinned revision, Apache-2.0, CLS token) and MobileNetV3-Large (torchvision ImageNet weights, BSD-3-Clause, the 1280-wide penultimate layer).
- **Same name, other id:** a prediction with the same `name` in `cards.json` as the true card but another id (the same card in another set, or another copy of a card printed several times, like Kidney or Swarm) is counted apart, neither right nor wrong. Sameness is by name only: the same art under another name, or a translated card, is not detected.

## How to Run

The venv and weights go in `~/.cache`, since `/tmp` may be RAM; the model run is capped at 6 GB.

```sh
uv venv -p 3.11 ~/.cache/atlas-recognition/venv
VIRTUAL_ENV=~/.cache/atlas-recognition/venv uv pip install -r tools/recognition/requirements.txt \
  --extra-index-url https://download.pytorch.org/whl/cu130   # or /whl/cpu
export TORCH_HOME=~/.cache/atlas-recognition/torch HF_HOME=~/.cache/atlas-recognition/hf
systemd-run --user --scope -p MemoryMax=6G -p MemorySwapMax=0 \
  ~/.cache/atlas-recognition/venv/bin/python tools/recognition/zero_shot.py
```

Options: `--data` (default `tools/synth/out`), `--out` (default `tools/recognition/out`), `--models`, `--min-visible`, `--batch`, and `--sheet` for a contact sheet of failures (straightened photo, prediction, true card). Everything in `out/` stays local: it holds card art.

What every script shares about the photos is in `photo_set.py`. Saved readings and detections keep the SHA-256 of each photo they came from. The times in the reports leave out loading the model or reader. The image summaries of one model come from the same pass, so its time counts in each of them.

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
- **Tuning:** the reader, scale, threshold and margin were compared on every other query (the tuning half, or a third of it), and the report shows both halves apart. They aren't random samples: in the photos behind these results, light and playmat alternate by photo number, so the halves differ in both. In photos made since #341 they don't.

Gene Pools have no name: they are never a name match, and a Gene Pool query would be skipped (the data set has none).

`EASYOCR_MODULE_PATH` says where EasyOCR downloads its weights, `~/.EasyOCR` by default. Tesseract is optional: it needs the system's English data, `eng.traineddata`, in `TESSDATA_PREFIX` or `/usr/share/tesseract/tessdata`.

```sh
export EASYOCR_MODULE_PATH=~/.cache/atlas-recognition/easyocr
systemd-run --user --scope -p MemoryMax=6G -p MemorySwapMax=0 \
  ~/.cache/atlas-recognition/venv/bin/python tools/recognition/name_reading.py --images step1 best
```

Options: `--data`, `--out` (default `tools/recognition/out/name`), `--readers easyocr tesseract`, `--images` (`step1`: DINOv2 small, class token, whole card; `best`: DINOv2 base, `cls+mean`, `--art`), `--scale` (size of the straightened card), `--threshold`, `--margin`, `--min-visible` and `--batch`. It writes the report and every reading (`readings-<reader>.json`).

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
systemd-run --user --scope -p MemoryMax=6G -p MemorySwapMax=0 \
  ~/.cache/atlas-recognition/venv/bin/python tools/recognition/points_color.py --images step1 best
```

Options: `--data`, `--out` (default `tools/recognition/out/points-color`), `--images`, `--points-threshold`, `--points-margin`, `--frame-threshold`, `--min-patches`, `--share`, `--gray` (saturation below which a pixel is gray), `--exact`, `--min-visible` and `--batch`. It writes the report, with a sweep of each threshold on both halves, and every reading (`readings.json`).

For other scripts: `read_signals` returns the points similarities and frame patches per query, `frame_votes` turns patches into votes, `read_points` and `read_colors` give the readings, `points_matches` and `color_matches` the queries × cards masks in the shape of `name_matches`, and `both_matches` joins two masks.

## Combined Signals

The last test of step 2 (#308), in `combined_signals.py`: name, points and color used together with image similarity, against image similarity alone. It reuses the readings and masks of `name_reading.py` and `points_color.py` at their default thresholds, and both image setups.

- **Rule:** the signals go in order of trust: points, name, color (`ORDER`). Each readable signal narrows the cards the ones before it left, and image similarity ranks what is left. A signal that would leave no card contradicts a more trusted one and is set aside. When no signal is readable, image similarity ranks the whole gallery.
- **Weighted score:** the rule loses cards it shouldn't (see [Results](#combined-signals-1)), so there is also a score that rules no card out: cosine similarity, plus 0.4 times the name similarity, plus 0.2 if the points match, plus 0.1 if the color matches (`WEIGHTS`). An unreadable signal adds nothing. The variant "every name reading" also counts name readings below the threshold.
- **Top 5:** always the first five cards of the whole ranking, so in the rule the other cards follow the ones left. The strict top 5 counts only the cards left. The score has no strict one, since it rules no card out.
- **Tuning:** the order and the weights were chosen on the tuning half, one set for both image setups. The report shows both halves, and a sweep of the order, the name threshold and margin, and each weight.
- **Gallery limited to some sets:** the galleries of `--gallery-sizes`. The signals see only the cards of the gallery too: a name is matched against its names alone.

```sh
export EASYOCR_MODULE_PATH=~/.cache/atlas-recognition/easyocr
systemd-run --user --scope -p MemoryMax=6G -p MemorySwapMax=0 \
  ~/.cache/atlas-recognition/venv/bin/python tools/recognition/combined_signals.py
```

Options: `--data`, `--out` (default `tools/recognition/out/combined`), `--images` (default both setups), `--readings` (a `readings-<reader>.json` of `name_reading.py`, instead of running EasyOCR; refused if it came from other photos), `--min-visible` and `--batch`. It writes the report, and the readings when it runs the reader.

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
- **Tuning:** thresholds and the main card rule were compared on half of the tuning half.

```sh
for part in tolerance orientation detectors; do
  systemd-run --user --scope -p MemoryMax=6G -p MemorySwapMax=0 \
    ~/.cache/atlas-recognition/venv/bin/python tools/recognition/corner_detection.py $part
done
```

Options: `--data`, `--out` (default `tools/recognition/out/corners`), `--detectors`, `--reuse` (take the detections an earlier run saved in `--out`, refused if they came from other photos; run without it after changing a detector), `--no-identify` (only the corners), `--sheet` (draw detected and labelled corners on some photos, local only), `--sizes` and `--seed` (of the corner error), `--every` (a subset, for a quick try), `--min-visible` and `--batch`. A run writes over the files of the last one in `--out`, so give another `--out` to a run with other options or on other data.

## Lint and Tests

CI runs the tests of `photo_set.py`, which need only the packages of `requirements-test.txt`, and checks the scripts with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. From `tools/recognition`:

```sh
pip install -r requirements-lint.txt -r requirements-test.txt
python -m unittest discover -s tests
ruff check . && ruff format --check .   # ruff format . applies the format
```

## Results

These are identification numbers on synthetic photos, with perfect labelled corners except in [Corner Error and Corner Detection](#corner-error-and-corner-detection-1), not a claim about how well the scanner works: that is measured on real photos only ([ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md)). What they mean for the pipeline is for the recognition ADR of step 2 (#300) to conclude.

1,745 queries (1,001 A, 744 B), RTX 4060 Laptop, about 40 s per model, peak RSS 1.7 GB.

| Split | n | DINOv2 small top-1 | top-5 | MobileNetV3-L top-1 | top-5 |
| --- | --- | --- | --- | --- | --- |
| overall | 1745 | 61.5% | 77.5% | 50.0% | 72.0% |
| scene A (held, hand covers it) | 1001 | 57.4% | 74.2% | 53.3% | 76.2% |
| scene B (on the table) | 744 | 66.9% | 82.0% | 45.7% | 66.3% |
| flash | 348 | 58.1% | 71.8% | 49.4% | 71.3% |
| no flash | 1397 | 62.4% | 79.0% | 50.2% | 72.2% |
| visible 0.5–0.8 | 3 | 66.7% | 66.7% | 66.7% | 66.7% |
| visible 0.8–0.95 | 1067 | 57.5% | 74.0% | 53.3% | 75.6% |
| visible ≥ 0.95 | 675 | 67.9% | 83.3% | 44.7% | 66.2% |

Same name, other id: 18 at top-1 and 7 more within the top 5 for DINOv2 (mostly Kidney and Swarm copies), 10 and 11 for MobileNet. Every scene A card is touched by the hand and no scene B card is, so the hand split equals the scene split. Scene A's held cards are only 0.85 to 0.96 visible, so the visibility split mostly re-cuts the scene split. Most confusions are cards of the same set and frame, such as Acrobatic taken for Bloom, or Random Fertilization for Pollination.

### Card Name Reading

The same 1,745 queries with EasyOCR at the default options (transformers 5.25.0). Reading takes about 0.15 s per query on the same GPU, over the 8 name areas.

| Split | n | readable | right name | right name, of the readable | right id | true card among the name matches, of the readable |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 1745 | 87.6% | 83.6% | 95.4% | 79.0% | 97.8% |
| scene A | 1001 | 90.0% | 85.9% | 95.5% | 81.5% | 98.1% |
| scene B | 744 | 84.4% | 80.4% | 95.2% | 75.7% | 97.5% |
| flash | 348 | 86.2% | 81.0% | 94.0% | 76.4% | 98.0% |
| no flash | 1397 | 88.0% | 84.2% | 95.7% | 79.7% | 97.8% |

A readable name leaves 1.65 of the 902 cards on average, 20 at most. The best setup of #305 means its best at top-5: DINOv2 base, `cls+mean`, art area. The patch mean on the art area had a higher top-1 for the image alone (85.4%) and isn't used here.

With image similarity ranking them, right id:

| Split | step 1 top-1 | top-5 | with name top-1 | top-5 strict | top-5 filled |
| --- | --- | --- | --- | --- | --- |
| overall | 61.5% | 77.5% | 89.9% | 93.3% | 94.0% |
| scene A | 57.4% | 74.2% | 91.5% | 94.1% | 94.6% |
| scene B | 66.9% | 82.0% | 87.8% | 92.2% | 93.3% |
| flash | 58.1% | 71.8% | 86.8% | 91.4% | 92.5% |
| no flash | 62.4% | 79.0% | 90.7% | 93.8% | 94.4% |

| Split | best of #305 top-1 | top-5 | with name top-1 | top-5 strict | top-5 filled |
| --- | --- | --- | --- | --- | --- |
| overall | 84.5% | 94.0% | 92.9% | 96.4% | 97.8% |
| scene A | 84.3% | 94.0% | 94.1% | 97.1% | 98.2% |
| scene B | 84.7% | 94.1% | 91.3% | 95.4% | 97.2% |
| flash | 80.2% | 91.1% | 90.2% | 94.8% | 96.3% |
| no flash | 85.5% | 94.8% | 93.6% | 96.8% | 98.1% |

Counting any card with the true name as right, the combined top-1 is 91.4% with step 1's setup and 94.6% with the best one. The name fixes 173 of the best setup's top-1 misses and breaks 26 hits, each time because the reading pointed to other names.

**The threshold** trades reach for precision. On the check half, right name of the readable and combined top-1, at a margin of 0.1:

| Threshold | readable | right name, of the readable | with step 1 | with the best of #305 |
| --- | --- | --- | --- | --- |
| 0.5 | 93.4% | 89.8% | 90.0% | 91.4% |
| 0.55 | 88.9% | 92.9% | 90.5% | 93.1% |
| 0.6 | 87.5% | 94.0% | 89.9% | 93.1% |
| 0.65 | 84.9% | 96.0% | 90.1% | 93.9% |
| 0.7 | 82.3% | 97.1% | 89.8% | 93.9% |
| 0.8 | 78.1% | 97.2% | 88.2% | 93.4% |

On the tuning half the exact best was 0.55 with step 1 (90.0% against 89.9% at 0.6) and 0.65 with the best setup (93.0% against 92.7%). 0.6 is one value for both, in the flat part between them. Margins from 0 to 0.3 move the combined top-1 by about 1 point at 0.6.

**Tesseract** reads far less: at its best scale (2) 73.0% are readable, 57.1% have the right name, and 78.3% of the readable are right. At the same threshold it takes step 1 to 74.0% top-1, but lowers the best setup of #305 to 80.3%. At the threshold and margin that suit it best on the tuning half (0.8 and 0.3), it reaches 81.7% and 90.3% on the check half: better than the image alone (63.1% and 84.1%), still behind EasyOCR (89.9% and 93.1%). These numbers come from the English data of Fedora's `tesseract-langpack-eng` 4.1.0. EasyOCR gains nothing from a larger crop: 83.8%, 84.5% and 83.5% right names at scales 1, 1.5 and 2, on a sixth of the queries.

Limits:

- Scene A reads better than scene B because its cards are larger in the photo (median card width 358 px against 285 px): at similar widths both read about the same. How often a hand covers the name wasn't measured, and real players may hold cards differently: only real photos can tell.
- In a sample of 24 unreadable names, most were blurred or washed out by glare, and a few were covered by another card. Small cards read worse: 81.0% are readable under 275 px of card width, 95.6% from 375 px.
- A name that contains another card's name (Super Sneaky and Sneaky, Strange Matter and Strange) ties with it, so it isn't a right name by itself. Image similarity decides between them.
- The corners are the labelled ones. Corner error moves the name area too, and isn't measured here.

### Points Circle and Frame Color

The same 1,745 queries at the default options. Reading both signals takes about 22 ms per query on the CPU, opening the photo included.

**Points,** on the 1,159 queries of traits with a number, as #306 asks; the rows after the flash ones are the cards without a number, and all queries:

| Split | n | readable | right, of the readable | cards left, of the readable | true card dropped, of all n |
| --- | --- | --- | --- | --- | --- |
| overall | 1159 | 73.6% | 99.3% | 109.3 | 0.1% (1) |
| circle visible | 861 | 98.1% | 99.3% | 109.1 | 0.1% (1) |
| circle covered or out of frame | 298 | 2.7% | 100% | 125.2 | 0 |
| scene A | 663 | 56.6% | 99.2% | 110.3 | 0 |
| scene B | 496 | 96.4% | 99.4% | 108.4 | 0.2% (1) |
| flash | 241 | 75.9% | 99.5% | 103.2 | 0 |
| no flash | 918 | 73.0% | 99.3% | 110.9 | 0.1% (1) |
| traits with a compass star | 94 | 73.4% | 98.6% | 42.2 | 1.1% (1) |
| cards without a circle | 492 | 0% | – | – | 0 |
| all queries | 1745 | 52.8% | 99.2% | 104.3 | 0.1% (2) |

**Color,** on the 1,253 queries of traits; the cards with no color in `cards.json` are apart:

| Split | n | readable | right, of the readable | cards left, of the readable | true card dropped, of all n |
| --- | --- | --- | --- | --- | --- |
| overall | 1253 | 87.9% | 97.1% | 133.6 | 1.3% (16) |
| scene A | 713 | 88.8% | 97.0% | 132.6 | 1.5% (11) |
| scene B | 540 | 86.7% | 97.2% | 134.9 | 0.9% (5) |
| flash | 258 | 83.3% | 98.1% | 135.1 | 0 |
| no flash | 995 | 89.0% | 96.8% | 133.2 | 1.6% (16) |
| one color | 919 | 90.8% | 98.8% | 145.3 | 1.1% (10) |
| two colors | 92 | 84.8% | 80.8% | 38.4 | 0 |
| all four colors | 7 | 14.3% | 0% | 154.0 | 0 |
| colorless | 235 | 80.0% | 96.8% | 120.7 | 2.6% (6) |
| dominant, any color | 212 | 76.9% | 93.3% | 133.7 | 3.8% (8) |
| no color in the data | 492 | 1.2% | 0% | 145.7 | 1.2% (6) |
| all queries | 1745 | 63.4% | 96.6% | 133.6 | 1.3% (22) |

**Together,** over all queries: at least one signal is readable on 70.0% (97.0% of the traits) and leaves 58.5 cards on average. The true card is dropped on 1.3% (23). Image similarity re-run only on the cards left, right id:

| Split | step 1 top-1 | top-5 | with points | top-5 | with color | top-5 | with both | top-5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 61.5% | 77.5% | 68.4% | 84.1% | 67.7% | 84.5% | 74.0% | 89.2% |
| scene A | 57.4% | 74.2% | 63.2% | 80.0% | 63.9% | 81.7% | 69.6% | 86.3% |
| scene B | 66.9% | 82.0% | 75.3% | 89.7% | 72.8% | 88.3% | 80.0% | 93.0% |
| flash | 58.1% | 71.8% | 66.4% | 82.5% | 64.1% | 79.3% | 72.4% | 87.1% |
| no flash | 62.4% | 79.0% | 68.9% | 84.5% | 68.6% | 85.8% | 74.4% | 89.7% |

| Split | best of #305 top-1 | top-5 | with points | top-5 | with color | top-5 | with both | top-5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 84.5% | 94.0% | 88.5% | 96.3% | 86.6% | 95.0% | 89.3% | 96.2% |
| scene A | 84.3% | 94.0% | 87.7% | 96.1% | 86.0% | 94.7% | 88.8% | 95.8% |
| scene B | 84.7% | 94.1% | 89.5% | 96.6% | 87.5% | 95.4% | 90.1% | 96.6% |
| flash | 80.2% | 91.1% | 84.8% | 94.8% | 83.3% | 92.8% | 85.9% | 95.1% |
| no flash | 85.5% | 94.8% | 89.4% | 96.7% | 87.5% | 95.6% | 90.2% | 96.4% |

With step 1's setup, both signals fix 230 top-1 misses and break 11 hits. With the best setup of #305, points fix 71 and break 1, color fixes 56 and breaks 18, and both fix 103 and break 18. So on top of the best setup color adds 0.9 points of top-1 to what points give, and nothing at top-5.

**The thresholds** were chosen on the tuning half. On the check half, one changed at a time and the others at their defaults, over all queries for the drops and the top-1 (each signal alone):

| Points threshold | readable | right, of the readable | read on cards without a circle | true card dropped | with step 1 | with the best of #305 |
| --- | --- | --- | --- | --- | --- | --- |
| 0.3 | 81.0% | 94.5% | 25 | 45 | 67.2% | 84.5% |
| 0.4 | 76.9% | 98.9% | 3 | 4 | 70.6% | 88.5% |
| 0.5 | 76.0% | 99.1% | 0 | 1 | 70.9% | 88.9% |
| 0.6 | 74.8% | 99.3% | 0 | 1 | 70.9% | 88.8% |
| 0.7 | 71.1% | 99.3% | 0 | 0 | 70.6% | 88.5% |
| 0.8 | 61.1% | 99.7% | 0 | 0 | 69.6% | 87.7% |

| Frame threshold | readable | right, of the readable | read on cards without a color | true card dropped | with step 1 | with the best of #305 |
| --- | --- | --- | --- | --- | --- | --- |
| 0.7 | 95.1% | 96.8% | 31 | 46 | 65.7% | 83.8% |
| 0.75 | 91.6% | 95.8% | 13 | 27 | 67.2% | 85.1% |
| 0.8 | 87.4% | 96.2% | 3 | 15 | 68.1% | 86.4% |
| 0.85 | 81.7% | 95.7% | 1 | 13 | 67.9% | 85.9% |
| 0.9 | 68.2% | 95.6% | 0 | 9 | 66.7% | 85.2% |

- **Frame threshold and patches matter most.** Too low, Ages and other cards without a frame get a color, and with the best setup the signal hurts (83.8% against 84.1% with images alone on this half). With 3 patches instead of 5 it hurts too (83.8%).
- **Little effect:** a points margin from 0 to 0.06, a share from 0.6 to 0.9 and a gray limit from 0.15 to 0.3 move the top-1 by under 0.6 points.
- **`--exact`** leaves 111 cards instead of 134, but drops the true card 24 times instead of 15: better with step 1 (68.8%), worse with the best setup (85.4%).
- **Color dropped more on the check half** (15) than on the tuning half (7), at the same settings. The halves have different light (see the limits of the [combined signals](#combined-signals-1)): most drops are in `aft_lounge` photos, which scene A has only in the check half.

**The white line pays off:** without it (raw colors everywhere, the same gray limit as beside a gold line) color drops 31 traits instead of 16.

Limits:

- **Purple reads as red,** alone or next to purple, on 8 of the 16 traits dropped by color. Four of the 8 are under strong warm light, which in 3 of them tints the white line enough to pass for a gold one, so the light isn't cancelled. The matched frame style can't tell the two apart: the same styles hold dominants and other traits. The other four are dominants under mild light, whose gold line can't be used to cancel it. 12 of the 16 are in photos with one of the 4 light setups, `aft_lounge`.
- **Few cards for some values:** with the query's own card left out of its template, 18 of the 1,745 readings change: 13 negative values lose their minus sign, and 17 isn't read, since it then has no template. A new card with a rare value would read worse than this table says.
- **One circle fits no template:** Opposable Thumbs has a "?" (`points: null` too). In one of its photos it was read as a 2, which drops it.
- **Legends of Enderas frames** vary a lot: 94 of the 152 unreadable traits are from that set, which has 155 of the 1,253 queries.
- **A few circles labelled visible are not:** of the 20 unread ones, 8 are mostly or fully covered by another card in scene B, although `points_circle.visible` is true. The labels, not the reader, are wrong there: the photos behind these results have both cards of scene B at the same height, so where they overlap the render may show one on top while the label counts both as visible. The corners are right. In photos made since #341 one card lies on the other.
- **Fixed constants:** the frame hues, the gray and gold limits, and the number box (its size, shift, shade blur and color channel) were set while looking at all queries, not only the tuning half. Points thresholds from 0.4 to 0.8 were also seen on all queries before the tuning half chose one.
- The corners are the labelled ones. Corner error moves the circle and the frame lines too, and isn't measured here.

### Combined Signals

The same 1,745 queries at the default options. Right id, over all queries; the last column is the top-1 on the check half:

| Step 1's setup (DINOv2 small) | top-1 | top-5 | top-5 strict | top-1, check half |
| --- | --- | --- | --- | --- |
| image alone | 61.5% | 77.5% | – | 63.1% |
| with name | 89.9% | 94.0% | 93.3% | 89.9% |
| with points | 68.4% | 84.1% | 84.1% | 70.9% |
| with color | 67.7% | 84.5% | 84.5% | 68.1% |
| rule, without color | 90.8% | 95.2% | 94.5% | 91.1% |
| rule | 91.9% | 96.0% | 95.3% | 91.7% |
| weighted score, without color | 91.5% | 95.8% | – | 92.1% |
| weighted score | 92.8% | 96.6% | – | 92.9% |
| weighted score, every name reading | 93.6% | 97.1% | – | 93.8% |

| Best setup of #305 (DINOv2 base) | top-1 | top-5 | top-5 strict | top-1, check half |
| --- | --- | --- | --- | --- |
| image alone | 84.5% | 94.0% | – | 84.1% |
| with name | 92.9% | 97.8% | 96.4% | 93.1% |
| with points | 88.5% | 96.3% | 96.3% | 88.8% |
| with color | 86.6% | 95.0% | 95.0% | 86.4% |
| rule, without color | 93.8% | 98.2% | 97.0% | 93.9% |
| rule | 94.2% | 98.0% | 96.8% | 93.9% |
| weighted score, without color | 95.0% | 98.5% | – | 95.5% |
| weighted score | 95.6% | 98.3% | – | 95.9% |
| weighted score, every name reading | 95.9% | 98.7% | – | 96.3% |

By scene and flash, top-1 / top-5:

| Split | n | step 1 alone | rule | weighted score | best of #305 alone | rule | weighted score |
| --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 1745 | 61.5% / 77.5% | 91.9% / 96.0% | 92.8% / 96.6% | 84.5% / 94.0% | 94.2% / 98.0% | 95.6% / 98.3% |
| scene A | 1001 | 57.4% / 74.2% | 92.5% / 95.6% | 93.3% / 96.4% | 84.3% / 94.0% | 94.8% / 98.1% | 96.3% / 98.6% |
| scene B | 744 | 66.9% / 82.0% | 91.0% / 96.5% | 92.1% / 96.9% | 84.7% / 94.1% | 93.3% / 97.8% | 94.8% / 98.0% |
| flash | 348 | 58.1% / 71.8% | 90.5% / 94.8% | 90.8% / 94.8% | 80.2% / 91.1% | 92.2% / 97.1% | 92.8% / 97.4% |
| no flash | 1397 | 62.4% / 79.0% | 92.2% / 96.3% | 93.3% / 97.1% | 85.5% / 94.8% | 94.6% / 98.2% | 96.4% / 98.6% |
| scene A, flash | 202 | 54.0% / 69.8% | 91.6% / 95.0% | 92.1% / 95.5% | 82.7% / 93.6% | 94.1% / 97.5% | 94.6% / 98.0% |
| scene B, flash | 146 | 63.7% / 74.7% | 89.0% / 94.5% | 89.0% / 93.8% | 76.7% / 87.7% | 89.7% / 96.6% | 90.4% / 96.6% |
| tuning half | 873 | 59.9% / 76.9% | 92.0% / 96.9% | 92.7% / 97.4% | 84.9% / 95.1% | 94.4% / 98.4% | 95.4% / 98.7% |
| check half | 872 | 63.1% / 78.2% | 91.7% / 95.1% | 92.9% / 95.9% | 84.1% / 93.0% | 93.9% / 97.6% | 95.9% / 97.9% |

A card with the true name under another id (Kidney, Swarm) counts as a miss here. At top-1 it happens 20 times with the rule and 21 with the score on step 1's setup, 27 and 28 on the best one.

**Use of each signal by the rule:**

| Split | points used | name used | color used | no signal | cards left, if any used | true card dropped |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 52.8% | 87.2% | 62.2% | 4.9% | 6.2 | 2.0% (35) |
| scene A | 40.1% | 89.8% | 62.4% | 4.9% | 6.1 | 2.1% (21) |
| scene B | 70.0% | 83.6% | 62.0% | 5.0% | 6.4 | 1.9% (14) |
| flash | 56.9% | 85.6% | 61.8% | 5.2% | 6.7 | 1.1% (4) |
| no flash | 51.8% | 87.5% | 62.3% | 4.9% | 6.1 | 2.2% (31) |
| tuning half | 51.7% | 87.4% | 62.8% | 4.6% | 5.5 | 1.3% (11) |
| check half | 54.0% | 86.9% | 61.7% | 5.3% | 7.0 | 2.8% (24) |

**The rule drops the true card** on 35 queries (2.0%): 26 by the name, 7 by color and 2 by points. It sets the name aside 8 times and color 21 times, for contradicting a more trusted signal. The score fixes 26 top-1 misses of the rule on the best setup and breaks none; on step 1's setup it fixes 19 and breaks 3. A rule with a stricter name (threshold 0.7, margin 0.2, among the best on the tuning half with the best setup) reaches 95.0% on the check half there, against 95.9% for the score, but falls to 91.4% with step 1's setup, against 92.9%.

**Color,** added to the other signals: in the rule it fixes 20 top-1 misses and breaks 2 on step 1's setup, and fixes 11 and breaks 4 on the best one, where top-5 falls slightly and the check half gains nothing. In the score it fixes 25 and breaks 2, and fixes 13 and breaks 2.

**By which signals were readable,** top-1 / top-5:

| Readable | n | step 1 alone | weighted score | best of #305 alone | weighted score |
| --- | --- | --- | --- | --- | --- |
| name | 1529 | 63.4% / 79.5% | 97.7% / 99.4% | 86.3% / 95.0% | 98.0% / 99.6% |
| no name | 216 | 47.7% / 63.9% | 58.3% / 77.3% | 71.3% / 87.0% | 79.2% / 89.4% |
| only name + points + color | 722 | 59.7% / 76.3% | 97.4% / 99.2% | 84.2% / 93.9% | 97.0% / 99.4% |
| only name + points | 101 | 70.3% / 86.1% | 100.0% / 100.0% | 83.2% / 95.0% | 99.0% / 100.0% |
| only name + color | 269 | 59.9% / 77.3% | 98.9% / 99.6% | 90.3% / 97.8% | 99.3% / 100.0% |
| only name | 437 | 70.3% / 84.4% | 96.8% / 99.3% | 88.1% / 95.2% | 98.6% / 99.5% |
| only points + color | 85 | 42.4% / 61.2% | 67.1% / 91.8% | 72.9% / 90.6% | 87.1% / 96.5% |
| only points | 14 | 42.9% / 57.1% | 64.3% / 71.4% | 71.4% / 85.7% | 78.6% / 100.0% |
| only color | 31 | 48.4% / 58.1% | 45.2% / 61.3% | 67.7% / 90.3% | 80.6% / 83.9% |
| nothing | 86 | 53.5% / 69.8% | 53.5% / 69.8% | 70.9% / 82.6% | 70.9% / 82.6% |

With every signal, the small model passes the large one alone (92.8% against 84.5% at top-1), and stays 2.9 points behind the large one with the same signals (95.6%). Where the name is readable the gap is 0.3 points; where it isn't, it is 20.8 points (58.3% against 79.2%).

**Gallery limited to some sets,** top-1 / top-5, always with the query's own set. The report also has each set alone and Classic plus one expansion:

| Sets | mean cards | step 1 alone | rule | weighted score | best of #305 alone | rule | weighted score |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 126 | 70.2% / 87.1% | 94.6% / 98.2% | 95.0% / 98.3% | 88.9% / 97.3% | 96.5% / 99.1% | 97.0% / 99.3% |
| 2 | 207 | 68.0% / 85.0% | 93.8% / 97.6% | 94.2% / 97.8% | 87.8% / 96.6% | 96.2% / 99.0% | 96.7% / 99.1% |
| 3 | 289 | 66.1% / 83.6% | 93.5% / 97.2% | 93.9% / 97.5% | 87.4% / 96.2% | 96.0% / 98.7% | 96.6% / 98.9% |
| 5 | 464 | 64.9% / 81.0% | 93.1% / 97.0% | 93.6% / 97.1% | 86.8% / 95.5% | 95.7% / 98.5% | 96.4% / 98.7% |
| 7 | 647 | 63.2% / 79.2% | 92.7% / 96.6% | 93.3% / 96.7% | 85.5% / 95.0% | 95.0% / 98.3% | 96.0% / 98.5% |
| 10 | 902 | 61.5% / 77.5% | 91.9% / 96.0% | 92.8% / 96.6% | 84.5% / 94.0% | 94.2% / 98.0% | 95.6% / 98.3% |

**Main confusions left:** no pair stands out: the most common ones happen twice. With the score on the best setup, 48 top-1 misses are wrong names. In 42 of them the name was not readable; 18 are between cards of the same set and 30 between cards of the same card type. The two repeated pairs are Summer Nightflower Island taken for Nightflower Island, and Someone's Trash for Twisters. On step 1's setup there are 105 wrong names, 89 of them without a readable name.

**The weights** sit in a flat part of the sweep: with the name between 0.3 and 0.5, points between 0.05 and 0.3, or color between 0.05 and 0.15, one changed at a time, the top-1 moves by under 0.5 points on either half and setup.

Limits:

- **The halves aren't random samples.** In the photos behind these results, light and playmat alternate by photo number (not in those made since #341), and the halves take every other photo. So within a scene each half has only 2 of the 4 light setups, and in scene B only the check half has a playmat. Flash goes with the light, so its share differs too. A half is a different condition, not a repeat of the other. The choice doesn't depend on that split. In a one-off check, which the script doesn't include, on 1,000 random halves, the weighted score with these weights beat the rule every time, even with the rule's order and name threshold refitted on each half (by 0.7 to 2.0 points of top-1 in 90% of them).
- Both halves come from the same cards and generator, so neither says anything about real photos, where the weights may need another fit.
- The thresholds of the points and color readers are the ones chosen for each signal alone. Only the name's were swept in the combination.
- The best setup of #305 is its best at top-5 for the image alone. Its best top-1 came from the patch mean on the art area (85.4% / 93.9%, against 84.5% / 94.0%), which wasn't tried in the combination.
- A few constants of the points and color readers were set on all queries (see [their limits](#points-circle-and-frame-color-1)), so the check half isn't fully unseen for them.
- "Every name reading" was compared on all queries, with the weights chosen without it.
- Few queries have only points (14) or only color (31) readable, so those rows are rough.
- The corners are the labelled ones. Corner error affects every signal at once, and isn't measured here.

### Corner Error and Corner Detection

The same 1,745 queries, DINOv2 base with `cls+mean`. Each cell is top-1 / top-5.

**Corner error**, by size, as a share of the card's width (3.3 px for 1% of a median card):

| whole card | 0% | 1% | 2% | 3% | 4% | 5% | 6% | 8% | 10% |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 81.4% / 91.9% | 77.2% / 89.9% | 76.2% / 89.8% | 77.6% / 90.4% | 78.3% / 91.3% | 78.3% / 91.3% | 77.9% / 90.8% | 76.8% / 90.7% | 76.7% / 89.9% |
| scene A | 80.2% / 92.2% | 76.5% / 89.6% | 76.4% / 89.9% | 77.8% / 90.7% | 78.6% / 91.8% | 78.4% / 92.1% | 78.6% / 91.5% | 78.3% / 91.3% | 78.8% / 91.5% |
| scene B | 83.1% / 91.4% | 78.2% / 90.3% | 75.9% / 89.6% | 77.4% / 89.9% | 77.8% / 90.7% | 78.1% / 90.2% | 77.0% / 89.9% | 74.7% / 89.8% | 73.8% / 87.8% |
| flash | 79.6% / 90.2% | 74.7% / 88.2% | 75.6% / 88.5% | 73.9% / 89.1% | 75.6% / 89.4% | 75.6% / 90.5% | 75.0% / 89.7% | 71.3% / 88.5% | 73.6% / 87.9% |
| no flash | 81.9% / 92.3% | 77.9% / 90.3% | 76.4% / 90.1% | 78.6% / 90.7% | 79.0% / 91.8% | 79.0% / 91.5% | 78.7% / 91.1% | 78.2% / 91.2% | 77.5% / 90.4% |

| art area | 0% | 1% | 2% | 3% | 4% | 5% | 6% | 8% | 10% |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| overall | 84.5% / 94.0% | 82.3% / 92.6% | 79.5% / 91.5% | 77.5% / 90.3% | 75.4% / 89.4% | 74.2% / 88.9% | 72.8% / 88.1% | 69.6% / 85.9% | 66.4% / 83.7% |
| scene A | 84.3% / 94.0% | 81.5% / 92.4% | 78.0% / 90.3% | 76.9% / 89.5% | 74.4% / 88.6% | 74.4% / 88.7% | 73.0% / 88.5% | 69.3% / 86.5% | 66.0% / 83.8% |
| scene B | 84.7% / 94.1% | 83.5% / 92.9% | 81.5% / 93.0% | 78.2% / 91.4% | 76.6% / 90.5% | 73.8% / 89.2% | 72.6% / 87.5% | 69.9% / 85.1% | 66.8% / 83.6% |
| flash | 80.2% / 91.1% | 78.7% / 90.2% | 74.4% / 87.9% | 73.9% / 86.8% | 72.1% / 87.9% | 70.4% / 87.1% | 69.0% / 87.1% | 65.5% / 82.8% | 61.5% / 81.3% |
| no flash | 85.5% / 94.8% | 83.2% / 93.2% | 80.7% / 92.3% | 78.4% / 91.2% | 76.2% / 89.8% | 75.1% / 89.4% | 73.8% / 88.3% | 70.6% / 86.7% | 67.6% / 84.3% |

**The tolerated error is between 1% and 2% of the card's width.** On the art area, the better setup, top-5 falls by 1.4 points at 1% and 2.6 at 2%, the first size over 2 points. Two more draws of the random error (`--seed 318` and `319`) agree: 0.4 and 1.4 points at 1%, 2.5 and 2.2 at 2%. By scene, over the 3 draws, 2% costs 2.8 points in scene A and 1.9 in scene B, which passes 2 points at 3%.

The whole card behaves differently: it loses about 2 points of top-5, and 4 to 5 of top-1, as soon as the corners move at all, then stays almost flat up to 10%. The size at which it passes 2 points changes with the draw, so it gives no target. A one-off check on a quarter of the queries, which the script doesn't include, points to the strip of background that enters the crop: the card's outline enlarged by 1% around its center cost 2.7 points of top-5, and shrunk by 3% gained 2.7 over the exact one.

**Unknown orientation**, with the labelled corners:

| Split | whole card, known | unknown | right orientation | art area, known | unknown | right orientation |
| --- | --- | --- | --- | --- | --- | --- |
| overall | 81.4% / 91.9% | 79.5% / 89.3% | 91.1% | 84.5% / 94.0% | 83.2% / 91.7% | 92.7% |
| scene A | 80.2% / 92.2% | 79.3% / 90.4% | 93.4% | 84.3% / 94.0% | 82.6% / 91.6% | 92.6% |
| scene B | 83.1% / 91.4% | 79.8% / 87.9% | 87.9% | 84.7% / 94.1% | 83.9% / 91.8% | 92.7% |
| flash | 79.6% / 90.2% | 77.3% / 86.8% | 88.5% | 80.2% / 91.1% | 77.9% / 88.8% | 90.8% |
| no flash | 81.9% / 92.3% | 80.1% / 90.0% | 91.7% | 85.5% / 94.8% | 84.5% / 92.4% | 93.1% |

**Detectors**, finding the main card. The errors are of the found cards. The median and the 90th percentile take every corner by itself. The corner error of the test above moves all 4 corners, so a card is within a size only when its worst corner is. The last column counts those cards at 2%, the size to stay under. Within 1%, a size that costs less than 2 points, there are far fewer: overall 13.7% for `sam2`, 6.8% for `lines` and 2.1% for `contours`:

| Detector | Split | found | median error | 90th percentile | worst corner, 90th percentile | all 4 corners within 2% |
| --- | --- | --- | --- | --- | --- | --- |
| `contours` | overall | 67.2% | 7.2% | 26.1% | 37.7% | 6.7% |
| `contours` | scene A | 62.2% | 10.9% | 27.8% | 39.5% | 5.9% |
| `contours` | scene B | 73.9% | 4.4% | 24.4% | 35.9% | 7.6% |
| `contours` | flash | 63.8% | 8.2% | 28.8% | 41.9% | 9.0% |
| `contours` | no flash | 68.1% | 7.1% | 25.7% | 36.9% | 6.2% |
| `contours` | tuning half | 69.9% | 6.2% | 25.9% | 37.8% | 7.4% |
| `contours` | check half | 64.6% | 8.7% | 26.4% | 37.1% | 6.0% |
| `lines` | overall | 76.6% | 1.4% | 28.3% | 43.8% | 36.8% |
| `lines` | scene A | 86.8% | 1.4% | 27.6% | 42.5% | 34.4% |
| `lines` | scene B | 62.9% | 1.3% | 29.4% | 47.0% | 41.2% |
| `lines` | flash | 76.7% | 1.3% | 29.7% | 42.6% | 38.6% |
| `lines` | no flash | 76.6% | 1.4% | 27.4% | 44.5% | 36.4% |
| `lines` | tuning half | 79.1% | 1.3% | 23.0% | 41.2% | 38.6% |
| `lines` | check half | 74.1% | 1.5% | 32.9% | 48.6% | 34.8% |
| `sam2` | overall | 97.2% | 0.9% | 4.7% | 15.2% | 45.6% |
| `sam2` | scene A | 99.4% | 0.8% | 4.7% | 14.7% | 45.1% |
| `sam2` | scene B | 94.3% | 1.0% | 4.6% | 15.9% | 46.2% |
| `sam2` | flash | 97.4% | 0.8% | 4.3% | 15.7% | 45.4% |
| `sam2` | no flash | 97.2% | 0.9% | 4.8% | 15.1% | 45.6% |
| `sam2` | tuning half | 97.7% | 0.8% | 3.8% | 12.3% | 52.9% |
| `sam2` | check half | 96.8% | 0.9% | 5.5% | 17.4% | 38.1% |

From photo to card, orientation unknown, a card not found counted as wrong. "Labelled" is the same with the labelled corners:

| Setup | Split | labelled | `contours` | `lines` | `sam2` | `sam2`, of the found |
| --- | --- | --- | --- | --- | --- | --- |
| whole card | overall | 79.5% / 89.3% | 47.7% / 57.0% | 56.6% / 65.3% | 72.2% / 84.0% | 74.2% / 86.3% |
| whole card | scene A | 79.3% / 90.4% | 44.6% / 52.8% | 64.5% / 74.4% | 74.8% / 87.3% | 75.3% / 87.8% |
| whole card | scene B | 79.8% / 87.9% | 51.9% / 62.5% | 45.8% / 53.1% | 68.7% / 79.4% | 72.8% / 84.2% |
| whole card | flash | 77.3% / 86.8% | 41.7% / 51.1% | 55.2% / 64.1% | 68.7% / 82.8% | 70.5% / 85.0% |
| whole card | no flash | 80.1% / 90.0% | 49.2% / 58.4% | 56.9% / 65.6% | 73.1% / 84.2% | 75.2% / 86.7% |
| whole card | tuning half | 80.2% / 90.4% | 49.5% / 59.5% | 59.7% / 68.4% | 71.7% / 85.2% | 73.4% / 87.2% |
| whole card | check half | 78.9% / 88.3% | 45.9% / 54.5% | 53.4% / 62.3% | 72.7% / 82.7% | 75.1% / 85.4% |
| art area | overall | 83.2% / 91.7% | 43.3% / 53.5% | 52.5% / 61.8% | 73.5% / 85.3% | 75.6% / 87.7% |
| art area | scene A | 82.6% / 91.6% | 38.6% / 48.9% | 58.5% / 68.7% | 74.7% / 86.9% | 75.2% / 87.4% |
| art area | scene B | 83.9% / 91.8% | 49.7% / 59.7% | 44.5% / 52.5% | 71.9% / 83.2% | 76.2% / 88.2% |
| art area | flash | 77.9% / 88.8% | 37.6% / 48.6% | 49.1% / 58.6% | 67.0% / 81.6% | 68.7% / 83.8% |
| art area | no flash | 84.5% / 92.4% | 44.7% / 54.8% | 53.4% / 62.6% | 75.2% / 86.3% | 77.3% / 88.7% |
| art area | tuning half | 84.2% / 93.2% | 44.4% / 56.2% | 56.5% / 66.1% | 76.5% / 87.4% | 78.3% / 89.5% |
| art area | check half | 82.1% / 90.1% | 42.2% / 50.8% | 48.6% / 57.6% | 70.5% / 83.3% | 72.9% / 86.0% |

SAM 2 takes 0.14 s per photo on the same GPU, busy with other work at the time; `contours` takes 0.09 s and `lines` 0.04 s on the CPU.

Limits:

- **The main card is always near the center** of these photos: its center is at most 7% of the photo's sides away. All three detectors rely on that, and the ranges of size and distance they accept were set around what these photos show. Real photos may be framed differently.
- **The two halves are not alike** (see the limits of the [combined signals](#combined-signals-1)): in scene B the tuning half has only photos without a playmat, and the check half only photos with one.
- In scene B, SAM 2 mostly misses cards that another card covers: it finds 78.3% of the 161 cards less than 98% visible, and 98.8% of the others. Of the 35 it misses there, 23 have no quadrilateral it accepts, 5 outline the other card, and 7 a shape 1.7 to 3.8 times the card.
- `lines` takes the lines of the table for the card: in scene B it finds 54.0% on a playmat, 71.8% without one, and 29.1% on the checked cloth. `contours` often stops at the card's inner frame, which is why its error is large.
- The random error moves each corner on its own, by the same distance. A detector's errors vary in size and can move all corners together, so an equal median doesn't mean equal accuracy. SAM 2's median corner is off by 0.9%, but all 4 corners are within 2% on only 45.6% of the cards it finds.
- A wrong orientation can still give the right card, so the orientation is right less often than it costs top-5.
