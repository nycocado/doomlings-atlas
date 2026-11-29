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

## Lint

CI checks the script with [ruff](https://docs.astral.sh/ruff/), at the version pinned in `requirements-lint.txt`, with the rules of `ruff.toml`: lint and the format. From `tools/recognition`:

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
