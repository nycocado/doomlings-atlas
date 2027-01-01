# Architecture Decision Records

Each file records one architecture decision: its context, the alternatives considered and why this one won.

## When to Write One

Write an ADR when a decision meets at least two of these:

- Hard to reverse: changing it later means rewriting large parts.
- Shapes the project structure: modules, data flow or core dependencies.
- Had real alternatives, discussed and rejected.
- A contributor would ask "why is it like this?" and the code does not answer it.

Not an ADR:

- Scope and order of work: [ROADMAP.md](../../ROADMAP.md).
- Project rules (licensing, commits, assets): [CONTRIBUTING.md](../../CONTRIBUTING.md).
- Small libraries, naming, UI and code details: the code, the PR description or the commit message.

## Format

- File name: `NNNN-kebab-case-title.md`, with the next free four-digit number. Numbers are never reused or changed.
- Content: copy [template.md](template.md) and fill every section. No extra sections.
- Write in English, short and direct.

## Lifecycle

- **proposed:** under discussion, may still change.
- **accepted:** in effect. From here on only the Status line may change.
- **amended:** still accepted, but a newer ADR changes part of it. Add `; <part> amended by [NNNN](NNNN-title.md)` to the status and write the new ADR; the rest of the old one still applies.
- **superseded:** replaced by a newer ADR. Never edit or delete the old one; set its status to `superseded by [NNNN](NNNN-title.md)` and write a new ADR explaining the change.
- **deprecated:** no longer applies and nothing replaces it.

## Index

| ADR                                                           | Title                                          | Status     |
| ------------------------------------------------------------- | ---------------------------------------------- | ---------- |
| [0001](0001-kotlin-multiplatform-android-first.md)            | Kotlin Multiplatform, Android First            | amended    |
| [0002](0002-offline-without-backend.md)                       | Offline, Without Backend                       | amended    |
| [0003](0003-card-data-json-effects-kotlin.md)                 | Card Data in JSON, Scoring Effects in Kotlin   | superseded |
| [0004](0004-compendium-before-scoring.md)                     | Compendium Before Scoring                      | accepted   |
| [0005](0005-scoring-rules-in-card-data.md)                    | Scoring Rules in Card Data                     | amended    |
| [0006](0006-own-design-system.md)                             | Own Design System on Compose Foundation        | accepted   |
| [0007](0007-card-language-apart-from-interface.md)            | Card Language Apart from Interface Language    | amended    |
| [0008](0008-card-language-defaults-to-the-device.md)          | Card Language Defaults to the Device Language  | amended    |
| [0009](0009-card-text-as-a-list-of-effects.md)                | Card Text as a List of Effects                 | amended    |
| [0010](0010-ink-marks-in-effect-text.md)                      | Ink Marks in Effect Text                       | amended    |
| [0011](0011-yellow-ink-and-effect-ink.md)                     | Yellow Ink and an Effect's Ink                 | accepted   |
| [0012](0012-update-check-from-github-releases.md)             | Update Check from GitHub Releases              | accepted   |
| [0013](0013-small-type-in-effect-text.md)                     | Small Type in Effect Text                      | accepted   |
| [0014](0014-synthetic-training-data-from-blender.md)          | Synthetic Training Data from Blender           | accepted   |
| [0015](0015-scanner-photos-sent-by-players.md)                | Scanner Photos Sent by Players                 | proposed   |
| [0016](0016-search-in-every-translation.md)                   | Search in Every Translation                    | accepted   |
| [0017](0017-card-recognition-by-image-with-trained-models.md) | Card Recognition by Image, with Trained Models | accepted   |
| [0018](0018-choices-by-shape-keyed-by-the-card.md)            | Choices by Shape, Keyed by the Card That Asks  | accepted   |
| [0019](0019-one-screen-at-a-time.md)                          | One Screen at a Time, Also on Tablets          | accepted   |
