# Geometry and Label Format

Conventions shared by the scripts of the synthetic photo generator ([README](README.md)).

## Card Geometry (Blender, meters)

A card is a mesh object, origin at its center, face up along local +Z, width 0.063 along local X, height 0.088 along local Y, thickness 0.0003 (z from -0.00015 to +0.00015), corner radius 0.003. The top of the printed art is local +Y. The printed face is the +Z side.

## Points Circle (Traits Only)

In card UV space (u right, v down, 0..1 over the face image), the points circle center is at (0.193, 0.866) with radius 0.125 in units of card width, the same on the traits of every set. It was measured with Hough circles; an earlier eyeballed (0.157, 0.878) was 3.5% of the width too far left.

## Card Art

Read in place, never copied: `assets/doomlings/<set>/<kind>/*.webp` (541 × 757 px), the card backs in `assets/doomlings/classic/backs/{traits,ages}.jpg` and the playmats in `assets/doomlings/playmats/*.jpg`. The card ids are the ones of `cards.json`.

## Outputs

All under `tools/synth/out/`, which git ignores:

- `raw/<name>.png`: the clean render, sRGB, 8 bit, 1500 × 2000 or 2000 × 1500.
- `final/<name>.jpg`: the phone photo, the same size as the raw render. The phone-camera pass never moves, crops, scales or warps pixels, so labels computed on the raw render stay valid.
- `labels/<name>.json`: the labels, below.
- `overlay/<name>.jpg`: the labels drawn on the photo, for checking.

`<name>` is `<scene>_<index>`, such as `a_007`, or `c_<index>_v<k>` for the paired views of scene C.

## Labels

```json
{
  "image": "c_5000_v1.jpg",
  "scene": "C",
  "width": 2000,
  "height": 1500,
  "lighting": "comfy_cafe",
  "surface": "wood_table_001",
  "playmat": "player-desert",
  "flash": false,
  "players": 6,
  "shot": "seat",
  "group": "c_5000",
  "view_of": 0,
  "views": 8,
  "cards": [
    {
      "id": "upgrade/traits/serrated-teeth",
      "face_up": true,
      "corners": [[267.9, 696.4], [447.4, 719.7], [329.6, 924.2], [125.2, 896.0]],
      "height_mm": 3.19,
      "visible_fraction": 0.46,
      "points_circle": { "center": [185.1, 871.3], "radius_px": 25.2, "visible": true },
      "occluded_by_hand": false,
      "owner": 0
    }
  ]
}
```

Top level:

- `lighting`, `surface`, `playmat`: the HDRI, the table top and the player's playmat; `playmat` is null on a table without mats.
- `flash`: whether the phone flash fired.
- `players`: the number of players at the table, 3 to 6.
- `shot`: what the photo is of. `card` is a lookup of one card (scenes A and B); for scene C, `overview` is the whole table, `neighbour` another player's mat, and `close`, `seat` or `above` the player's own mat (or, with `--views`, the framed mat).
- `group` and `view_of` (scene C with `--views` only): `group` is the same in every view of one table, and `view_of` is the owner of the framed mat, `"central"` or `"table"`.
- `views` (scene C with `--views` only): how many views the table has, so one cut off halfway can be told from a finished one.

Per card:

- `id`: the card's id in `cards.json`.
- `face_up`: whether the printed face is up.
- `corners`: the 4 corners of the card face in image pixels (origin top-left, y down), in the order top-left, top-right, bottom-right, bottom-left of the printed face, not of the image.
- `height_mm`: how high the center of the face is above the table, in millimeters. Where two cards overlap, the higher one lies on top.
- `visible_fraction`: the share of the face seen by the camera, from rays cast from the camera to a grid on the face.
- `points_circle`: center and radius in pixels, and `visible` when at least 60% of the circle is uncovered and inside the frame; null for cards without one (Gene Pools, backs). `radius_px` measures how much detail the card has in the photo.
- `occluded_by_hand`: whether any hand or arm covers the card.
- `owner`: the index of the player on whose mat the card lies (0 is the player taking the photo), `"central"` on the central mat, null for the held card and stray cards.

Cards wholly out of frame or covered are left out, except scene A's held card, which is always first. Face-down decks are not labelled. The labels are computed in the 3D scene before the render, so they are exact. `scripts/check_labels.py` checks every label against this format ([README](README.md#checking-the-labels)).
