# 14. Synthetic Training Data from Blender

- Status: accepted
- Date: 2026-11-29

## Context

The card scanner (phase 5 of the [ROADMAP](../../ROADMAP.md)) needs labeled photos to train on: cards held in a hand, lying on a table and stacked in trait piles, each with its corners, points circle, visibility and owner. Real photos are scarce: they can only be taken at game sessions. Labeling them by hand is slow, and corners and visible fractions drawn by hand are inexact. No public dataset of Doomlings cards exists.

## Decision

- The scanner trains on synthetic phone photos rendered in Blender with Cycles, from the repo's card art and playmats, MPFB (MakeHuman) hands and CC0 Poly Haven assets, followed by a phone-camera pass that changes color, noise, blur and compression but never geometry. Labels are computed from the 3D scene before each render.
- The maintainer's own real photos are used only to evaluate the scanner, never to train it.
- Photos that players choose to send ([ADR 0015](0015-scanner-photos-sent-by-players.md)) may evaluate it or train it. A photo used for training never evaluates.
- Real photos are never committed.
- The generator lives in `tools/synth/`, outside `app` and `shared`. Rendered images, labels, downloaded assets and real photos stay out of git.

## Alternatives Considered

- **Real photos annotated by hand as the main source:** the closest to what the scanner will see. Rejected: too few photos, slow to label and inexact labels. In training, the ones players send only add to the synthetic ones.
- **2D compositing and augmentation of card scans onto backgrounds:** simple and fast. Rejected: no shadows between stacked cards, no gloss highlights, no bent cards or hands covering them, which are what makes real photos hard.
- **Public datasets:** none exists for Doomlings, and generic playing card datasets don't have its cards or its trait piles.

## Consequences

- Labels are exact and free, in any volume and with any mix of scenes.
- Synthetic images differ from real photos in ways the model can learn (domain gap), so every claim about the scanner's accuracy must come from real photos. Synthetic photos kept out of training only choose between models.
- Rendering needs Blender; a GPU makes it practical. About 1.2 GB of assets are fetched by a script instead of committed.
- The generated images contain Doomlings art, so they stay local and are never published ([Doomlings Assets](../../CONTRIBUTING.md#doomlings-assets)).
