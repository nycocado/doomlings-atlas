# 17. Card Recognition by Image, with Trained Models

- Status: accepted
- Date: 2026-12-27

## Context

The card scanner (phase 5 of the [ROADMAP](../../ROADMAP.md)) has to find a card in a photo and tell which of the 902 it is, on the device and offline ([ADR 0002](0002-offline-without-backend.md)). Trained and untrained ways to do it were measured in [tools/recognition](../../tools/recognition/README.md), on synthetic photos. Those numbers choose between options and say nothing about real cards ([ADR 0014](0014-synthetic-training-data-from-blender.md)).

Unless it says otherwise, a percentage below is how often the right card comes first, from the photo to the card, in the 877 photos that no training saw ([Both Trainings Together](../../tools/recognition/README.md#both-trainings-together)).

## Decision

- **Finding the card:** the corner detector trained on our synthetic photos. It finds 99.8% of the cards, against 97.7% with SAM 2, with a tenth of its parameters ([From Photo to Card](../../tools/recognition/README.md#from-photo-to-card-1)).
- **Recognizing it:** DINOv2 small, trained on our cards. The card is straightened, and compared both ways up with every card image. It gets 98.9%.
- **What it reads:** the image alone, for now. No text reader, no points and no color. The accuracy on players' photos may change this, as Consequences says.
- **Opening the card:** directly when the first card's similarity is ahead of the second's by a set margin, otherwise the app shows the 5 most likely. The margin is the smallest that keeps the wrong cards at 0.5% or less of the ones opened, on the photos used to choose it: 0.08 now. Of the 877 photos, 860 open, 2 of them on the wrong card. The right card is among the first 5 in 99.3% of all photos.
- **A new set needs only its card images:** trained without a set, the same model gets 98.1% on it. Whether to train again is decided when a set comes out.
- **Runtime:** LiteRT, with its GPU library.
- **Distribution:** the models ship inside the app, in 16 bits. Weights trained on the card art are treated as Doomlings material, like the card images: they go under the same [notice](../../assets/doomlings/NOTICE.md) instead of GPL-3.0, and are never published apart from this project.
- **Licenses of what we start from, all compatible with GPL-3.0:** Apache-2.0 for LiteRT, for DINOv2 small and for the weights the detector started from (`timm/mobilenetv3_large_100.ra_in1k`), and BSD-3-Clause for torchvision's code of its network. What ImageNet's terms may add is a risk we accept, under Consequences.

## Alternatives Considered

- **SAM 2 to find the card:** nothing to train. Rejected: with the same trained image model it gets 96.9%.
- **Untrained image models:** no training to keep. Rejected: with the trained detector, the small one gets 59.3% and the large one 78.4%. Reading the name, points and color too takes them to 94.1% and 94.9%, still behind, and needs a text reader.
- **DINOv2 base, trained:** a larger model. Rejected: at 98.6% it shows no clear difference from the small one, and its weights take about 173 MB instead of 44 MB.
- **Reading the name, points and color too:** 98.7% instead of 98.1% on sets the model never saw. Rejected for the first version: it changes nothing on the sets it saw, and the name needs a text reader on the device. The tests used EasyOCR on a computer, and none for phones was measured on our cards. If real photos call for it, this is where to start:
  - **The reader:** [PP-OCRv5](https://huggingface.co/litert-community/PP-OCRv5-LiteRT) (Apache-2.0), already converted to LiteRT, adds about 27 MB in the files for the GPU. ML Kit would add about 5 MB, but it is closed source and [sends usage metrics to Google](https://developers.google.com/ml-kit/terms), which ADR 0012 doesn't allow.
  - **When to read:** only when the card wouldn't open directly, so the other photos take no longer. On sets the model never saw, that leaves 13 of the 877 photos wrong, against 17 with the image alone, which may be chance, and 11 when it always reads.
- **Opening directly at 1% wrong:** opens 868 photos instead of 860. Rejected: 6 on the wrong card instead of 2.
- **ExecuTorch (BSD-3-Clause):** takes models straight from PyTorch, and is about as small as LiteRT. Rejected: we found no measurement of this model on a phone with it. For LiteRT there is an [untrained DINOv2 small](https://huggingface.co/litert-community/DINOv2-ViT-S14-LiteRT) that runs whole on the GPU of a Pixel 8a, and takes 55 ms per image on the GPU of a Galaxy S26, with a larger image than ours.
- **ONNX Runtime (MIT):** runs on Android too. Rejected: 13.8 MB for arm64, against 4.6 MB for LiteRT with its GPU library.
- **Models in 8 bits:** half the size. Rejected for now: they lose more precision than 16 bits, and what that costs wasn't measured.
- **Models downloaded on first use:** the app would stay near 50 MB. Rejected: it needs the network the first time, a place to host them, more code and a change to [ADR 0012](0012-update-check-from-github-releases.md).
- **Weights that never saw ImageNet:** no doubt about its terms. Rejected: every recognition result this decision rests on uses DINOv2, so another model would have to be found and everything measured again.

## Consequences

- **The app grows from 47 MB to about 100 MB,** counting LiteRT for arm64 only. With every processor it supports, about 10 MB more. An update downloads the whole app, so each one grows as much.
- **How well it works on real cards is unknown,** and so is how it does on photos worse than the synthetic ones, which have only mild blur, noise and compression. Neither the app nor its release notes claim an accuracy.
- **Reading only the image is looked at again with real photos.** We trained the models on synthetic photos alone, so these numbers will probably change on real ones. The accuracy documented from what players choose to send ([ADR 0015](0015-scanner-photos-sent-by-players.md)) decides whether the image is enough. Reading the name could make up for what the training missed, since a text reader doesn't learn from our photos. So could training with the photos players send. A new ADR would record the change.
- **Gene Pools weren't measured with these models.** None is the main card of a measured photo, nor of one the image model learned from. The untrained small model, with every signal, got 76.4% of them with labelled corners, in photos of whole tables, where they are small ([Combined Signals](../../tools/recognition/README.md#combined-signals-1)). The search has to be tried on them, and table scoring depends on them.
- **Nothing ran on a phone yet.** The first build of the search ([#347](https://github.com/nycocado/doomlings-atlas/issues/347)) has to check that:
  - both models convert to LiteRT in 16 bits, which wasn't measured either, and still give the cards of [Both Trainings Together](../../tools/recognition/README.md#both-trainings-together);
  - the margin for opening directly still holds with the converted models, or is chosen again;
  - the time, the memory and the size are acceptable, also on a mid-range phone and on one whose GPU can't be used.
- **The weights exist only on the maintainer's computer.** #347 also settles how they reach the repository and the build, since they add about 50 MB each time they change, and adds them to the notice.
- **ImageNet is a risk we accept.** It is given out for non-commercial research only, and what that means for weights isn't clear. The detector started from weights trained on it, whose author [says to assume](https://github.com/huggingface/pytorch-image-models#pretrained-weights) that its terms apply to them, and DINOv2's training images [include it](https://arxiv.org/pdf/2304.07193). The app is free and has no ads, but it isn't research. To undo this, the detector would be trained again without those weights, and DINOv2 replaced.
- **Forks don't get the trained weights,** just as they don't get the card images: the permission of Doomlings LLC is for this project only.
- **Training again** takes `tools/synth`, `tools/recognition` and a GPU.
