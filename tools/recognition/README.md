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
- **Tuning:** the reader, scale, threshold and margin were compared on every other query (the tuning half, or a third of it), and the report shows both halves apart. They aren't random samples: the generator alternates light and playmat by photo number, so the halves differ in both.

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

## Lint

CI checks the scripts with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. From `tools/recognition`:

```sh
pip install -r requirements-lint.txt
ruff check . && ruff format --check .   # ruff format . applies the format
```

## Results

These are identification numbers on synthetic photos with perfect labelled corners, not a claim about how well the scanner works: that is measured on real photos only ([ADR 0014](../../docs/adr/0014-synthetic-training-data-from-blender.md)). What they mean for the pipeline is for the recognition ADR of step 2 (#300) to conclude.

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
- **Color dropped more on the check half** (15) than on the tuning half (7), at the same settings. The halves have different light: most drops are in `aft_lounge` photos, which scene A has only in the check half.

**The white line pays off:** without it (raw colors everywhere, the same gray limit as beside a gold line) color drops 31 traits instead of 16.

Limits:

- **Purple reads as red,** alone or next to purple, on 8 of the 16 traits dropped by color. Four of the 8 are under strong warm light, which in 3 of them tints the white line enough to pass for a gold one, so the light isn't cancelled. The matched frame style can't tell the two apart: the same styles hold dominants and other traits. The other four are dominants under mild light, whose gold line can't be used to cancel it. 12 of the 16 are in photos with one of the 4 light setups, `aft_lounge`.
- **Few cards for some values:** with the query's own card left out of its template, 18 of the 1,745 readings change: 13 negative values lose their minus sign, and 17 isn't read, since it then has no template. A new card with a rare value would read worse than this table says.
- **One circle fits no template:** Opposable Thumbs has a "?" (`points: null` too). In one of its photos it was read as a 2, which drops it.
- **Legends of Enderas frames** vary a lot: 94 of the 152 unreadable traits are from that set, which has 155 of the 1,253 queries.
- **A few circles labelled visible are not:** of the 20 unread ones, 8 are mostly or fully covered by another card in scene B, although `points_circle.visible` is true. The labels, not the reader, are wrong there: the generator lays both cards of scene B at the same height, so where they overlap the render may show one on top while the label counts both as visible. The corners are right.
- **Fixed constants:** the frame hues, the gray and gold limits, and the number box (its size, shift, shade blur and color channel) were set while looking at all queries, not only the tuning half. Points thresholds from 0.4 to 0.8 were also seen on all queries before the tuning half chose one.
- The corners are the labelled ones. Corner error moves the circle and the frame lines too, and isn't measured here.
