<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="design/brand/banner/banner-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="design/brand/banner/banner-light.png">
  <img alt="Doomlings Atlas" src="design/brand/banner/banner-light.png">
</picture>
<br><br>

**Unofficial, not affiliated with or endorsed by Doomlings LLC.**

[![Download APK](https://img.shields.io/badge/Download-APK-f7c443?logo=android&logoColor=white)](https://github.com/nycocado/doomlings-atlas/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-3da639.svg)](LICENSE)
![Status](https://img.shields.io/badge/status-in%20development-6f42c1)
[![Release](https://img.shields.io/github/v/release/nycocado/doomlings-atlas?include_prereleases&label=release)](https://github.com/nycocado/doomlings-atlas/releases/latest)

[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin%20Multiplatform-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/docs/multiplatform.html)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-34A853?logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)

</div>

## About

Doomlings Atlas is a free and open-source companion app for the Doomlings card game. Look up every card of the Classic base game and its expansions, read their text in English, Portuguese or Spanish, and jump to the cards they mention. It works offline, with no ads, no account and no paid features.

## Features

- **Compendium:** every card of the Classic base game and its expansions, with its card image.
- **Search and filters:** find a card by name, or filter by color and by set, in each kind of card.
- **Card text in three languages:** as printed in English, or translated into Portuguese and Spanish, switched from any card.
- **Linked cards:** a card named in another card's text opens with a tap, and back returns to where you were.
- **Card groups:** cards that share a name, like the Kidneys, stack into one and open in place.
- **Day and Game night:** light and dark themes, and a layout for tablets and foldables.
- **Offline:** everything ships inside the app. Each time it starts, it asks GitHub whether there is a new version; updating itself is its only use of the network.

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="assets/doomlings/screenshots/compendium-dark.webp">
        <img alt="Compendium with color filters and card images" src="assets/doomlings/screenshots/compendium-light.webp" width="260">
      </picture>
    </td>
    <td align="center" width="33%">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="assets/doomlings/screenshots/card-dark.webp">
        <img alt="Card detail of Apex Predator in English" src="assets/doomlings/screenshots/card-light.webp" width="260">
      </picture>
    </td>
    <td align="center" width="33%">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="assets/doomlings/screenshots/translated-dark.webp">
        <img alt="Card detail of Denial in Portuguese, citing The Four Horsemen" src="assets/doomlings/screenshots/translated-light.webp" width="260">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">Compendium</td>
    <td align="center" width="33%">Card detail</td>
    <td align="center" width="33%">Card text in Portuguese</td>
  </tr>
</table>

## Download

Get the APK from the [latest release](https://github.com/nycocado/doomlings-atlas/releases/latest) and open it on your phone (Android 8.0 or newer). Since the app doesn't come from Google Play, Android asks once to allow installs from your browser or file manager. To check that an APK was built from this repository: `gh attestation verify doomlings-atlas-vX.Y.Z.apk --repo nycocado/doomlings-atlas` ([how](docs/development.md#releases)).

## Roadmap

Next come scoring a finished game, a card scanner and a tutorial. The plan and its progress are in [ROADMAP.md](ROADMAP.md).

## Contributing

You don't need to code to help: card data fixes, translations, bug reports and ideas all count. Start at [CONTRIBUTING.md](CONTRIBUTING.md).

## AI Use

Doomlings Atlas is also a study of how software engineering practices (tickets and specs, architecture decision records, code review, CI) fit into a workflow with AI coding agents. Agents write much of the code and draft the card translations; the maintainer decides what gets built, reviews every change and checks every translation before it ships. Card data and card art are never generated: they come from the printed cards and official material. How agents work here is in [AGENTS.md](AGENTS.md).

## Acknowledgements

- Jess and the Doomlings team, for allowing this project and for the high-resolution card images provided to the community.
- Ryeera, for the [Doomlings Tabletop Simulator mod](https://steamcommunity.com/sharedfiles/filedetails/?id=3151925153) the card images come from.

## License

The source code is licensed under the [GPL-3.0](LICENSE).

Doomlings card images, card text, card symbols (also as redrawn for the app), rulebook content and the Doomlings name are © Doomlings LLC, used with permission, and are **not** covered by this repository's open-source license.
