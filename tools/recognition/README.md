# Recognition Test Without Training

Step 1 of the card scanner plan (#300, #302): how well do off-the-shelf image models identify a card once it is straightened? It measures identification alone, without a corner detector, on the synthetic photos of [tools/synth](../synth/README.md).

## What It Measures

- **Queries:** the main card of each scene A and B photo, the one held or the one placed on the table. `scene.py` labels it first, so it is `cards[0]` of each label. Face-down cards and cards with `visible_fraction` under 0.5 (`--min-visible`) are skipped; in the current data set none are, since scene A redraws a held card under 0.55.
- **Straightening:** a homography from the 4 labelled corners (top-left, top-right, bottom-right, bottom-left of the printed face, [LABELS.md](../synth/LABELS.md)) to a 541 × 757 crop, the size of the card art.
- **Gallery:** every card image of `assets/doomlings/*/cards.json` (902, card backs not included). A label `id` is a `cards.json` id, whose `image` names the file.
- **Matching:** query and gallery are resized to 224 × 308 (63:88, a multiple of DINOv2's 14 px patch), normalized for ImageNet, embedded, and ranked by cosine similarity.
- **Models:** DINOv2 small (`facebook/dinov2-small`, Apache-2.0, CLS token) and MobileNetV3-Large (torchvision ImageNet weights, BSD-3-Clause, the 1280-wide penultimate layer).
- **Same name, other id:** a prediction with the same `name` in `cards.json` as the true card but another id (the same card in another set, or another copy of a card printed several times, like Kidney or Swarm) is counted apart, neither right nor wrong.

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

## Results

1,745 queries (1,001 A, 744 B), RTX 4060 Laptop, about 40 s per model, peak RSS 1.7 GB.

| Split | n | DINOv2 small top-1 | top-5 | MobileNetV3-L top-1 | top-5 |
| --- | --- | --- | --- | --- | --- |
| overall | 1745 | 58.7% | 75.3% | 49.0% | 68.8% |
| scene A (held, hand covers it) | 1001 | 52.9% | 70.8% | 52.3% | 73.1% |
| scene B (on the table) | 744 | 66.5% | 81.3% | 44.6% | 63.0% |
| flash | 348 | 56.9% | 73.6% | 46.8% | 69.0% |
| no flash | 1397 | 59.1% | 75.7% | 49.5% | 68.8% |
| visible 0.8–0.95 | 1067 | 52.7% | 70.7% | 52.0% | 72.7% |
| visible ≥ 0.95 | 675 | 68.2% | 82.7% | 44.2% | 62.7% |

Same name, other id at top-1: 22 for DINOv2 (mostly Kidney and Swarm copies), 9 for MobileNet. Every scene A card is touched by the hand and no scene B card is, so the hand split equals the scene split. Most confusions are cards of the same set and frame, such as Conchomancy taken for Fragmentation, or Random Fertilization for Pollination.

Neither model is good enough without training: identification needs fine-tuning, not only the corner detector.
