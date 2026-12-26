# Architecture

A map of the code at the level of modules and data flow. The decisions behind it are in [docs/adr](adr); names of things are in [GLOSSARY.md](../GLOSSARY.md).

## Modules

- **`shared/`** (Kotlin Multiplatform, Android its only target for now, [ADR 0001](adr/0001-kotlin-multiplatform-android-first.md)): the card model (`card/Card.kt`), decoding (`card/CardDecoding.kt`), the library of loaded cards (`card/CardLibrary.kt`), card translations (`card/CardTranslation.kt`), the card face (`card/CardFace.kt`: what a card shows, its pills in order, its text blocks and its searchable text) and the compendium filter (`compendium/CompendiumFilter.kt`) and the card groups that follow it (`compendium/CardGroup.kt`: cards that share a name) and the grid cells of the compendium (`compendium/GridCells.kt`), and scoring (`scoring/`: the saved game, a finished game, its scores with their breakdown, the ranking and the scoring rules of card data). Game rules go here too. No Android or Compose code; platform bits are `expect`/`actual` (accent stripping).
- **`app/`** (Android, Jetpack Compose, Hilt): screens, navigation, the theme and the build tasks that package card data.
- **`assets/doomlings/`**: card data and images, © Doomlings LLC ([NOTICE](../assets/doomlings/NOTICE.md)). Outside both modules on purpose.
- **`design/`**: design tokens, brand assets and prototype screens ([docs/design.md](design.md)).
- **`tools/pages/`** (Kotlin, JVM only): the commands of the [`pages`](../.claude/skills/pages/SKILL.md) skill, which make the pages agents show the maintainer. No app code uses it.

## Card Data, from File to Screen

1. Each set folder holds its cards as printed in `cards.json` (`assets/doomlings/classic/cards.json`, ...), beside the set's images and translations. A card's text is a list of effects, each with an optional kind, plus its Gene Pool and Value as numbers ([ADR 0009](adr/0009-card-text-as-a-list-of-effects.md)).
2. At build time, `PackageCards` (`app/build.gradle.kts`) joins only the **enabled sets** and **enabled types** (`atlas.enabledSets`, `atlas.enabledTypes` in `gradle.properties`, which `shared`'s data tests read too) into one `cards.json` and one file per language, and copies them, with their images, into the APK's `assets/cards/`. Today: every set and every type.
3. `CardRepository` reads `assets/cards/cards.json`, off the main thread, and `CardLibrary` (in `shared`) decodes it into `Card` objects. The library looks a card up by id as found, missing, or still loading. Decoding is strict: a missing field, unknown key or unknown value fails instead of being skipped. Images load from `file:///android_asset/cards/` with Coil.
   Translations are one file per language code beside each set's `cards.json` (`assets/doomlings/classic/pt.json`, `es.json`), keyed by card id, holding the card's `name` and the text fields it has (`effects`, one text per effect of the card in its order, `flavor`, and `story`, one text per paragraph of a Treasure's story; kinds, Gene Pool and Value stay on the card, ADR 0009). `PackageCards` keeps only the entries of the packaged cards, `CardRepository.translations()` reads them into `CardTranslations`, which gives a card's languages and its face in a card language, the printed text when it has no translation in it ([ADR 0007](adr/0007-card-language-apart-from-interface.md)).
   Each set folder also has a `set.json` with the set's name and year, from its cards or confirmed by the maintainer; the year is `null` where neither gives it. `PackageCards` joins the enabled sets' into `sets.json`, and `CardLibrary` gives the sets of the set filter in release order and a card's set name.
4. `CardSource`, one per process, is where every screen gets its cards: it asks the repository once and hands out one value, `CardsInLanguage` (in `shared`: the library, its translations and the card language). The data arrives whole, so no screen has the cards without their translations. It also owns the card language: the player's pick, stored in the preferences, or the device's language until there is one ([ADR 0008](adr/0008-card-language-defaults-to-the-device.md)), both read again when the activity starts.
5. The card detail, the compendium's card thumb and its search read a card's face (`CardTranslations.face`, or `NamedCard.face` for the printed text); the app only maps it to strings, glyphs and colors.
6. `CompendiumViewModel` holds the `CompendiumFilter`, saved in `SavedStateHandle` so it survives process death. The filtered, sorted list comes from `filterCompendium` in `shared`, grouped by name with `groupByName`; the ViewModel also keeps the names of the open card groups in the saved state, and exposes the grid cells (`toGridCells` in `shared`: a card, a stack, a collapse cell or a variant with its position), which the screen only draws, together with the search they answer: the list goes to its start when the results of a new search arrive.
7. `AtlasApp` assembles the screens with Navigation 3 (`NavDisplay`) in a list-detail scene: the compendium, the card detail (beside the list on a wide window), the scoring screens and About. The **card pane** (`cardpane/CardPane.kt`) owns which card is open (read from the back stack), opening, swapping and closing cards, acting on the library's lookup (going back when the card is missing), and the sheet beside the list; the card detail only receives the card. The **list-detail layout** (`cardpane/ListDetailLayout.kt`) is decided once from the window and the open card, and the screens read it.

## The Saved Game, from File to Screen

1. `SavedGame` (`scoring/SavedGame.kt` in `shared`) is the game in progress as the players entered it: the players, the 3 catastrophes, when it started and the step it was left on, with cards kept by id. Its changes keep the game's rules, and one that would break them leaves the game as it is. Each player has an id, never used again in the same game, and whatever refers to a player does it by that id, not by their place in the list or their Gene Pool card, which can change.
2. `GameStore` (`app`) keeps it as JSON in one file, `game.json` in the app's private storage. Decoding is strict, and a file that doesn't read or breaks the rules counts as no game. A file from before a field existed still reads: the field has a default, and players without ids get theirs in order.
3. `GameInProgress`, one per process, is the game's only owner: it reads the file once, and every change goes through it and is saved on the spot. It says when there is no game to show (`game` is null) and when the last save failed (`saveFailed`), with the game kept in memory. It also drops a game nobody touched; a screen only says when. Whether the player has been told of the failed save (`failureUntold`) is kept there too, so the screens tell it once between them, until a save works again.
4. `GameViewModel` keeps nothing of its own: it passes the game and the cards on to the scoring screens, so a screen can have one scoped to it and still show the same game.
5. The screens (`scoring/` in `app`): the dock's Score tab (`ScoreHomeScreen`) starts a game or sums up the one in progress. Over it opens the game's flow (`GameScreen`), with its steps Match, Piles and Result (the last two still to come), and over the flow the catastrophe picker (`CatastrophePickerScreen`). With no game to show, as when its file no longer reads, both give way to the tab. The tab is off in release builds until it is finished ([Unfinished Features](development.md#unfinished-features)).
6. The **scored sets** (`scoredSets`, `scoring/ScoredSets.kt` in `shared`) are the gate on a game's cards: the Gene Pool cards and catastrophes the scoring screens offer come only from them, and so will the traits of the Piles step. The notice of which sets score reads the same list. A set joins it once its scoring rules are done: `CardDataIntegrityTest` fails if one of its compass stars, Drop of Life traits or World's End traits has no scoring rule, unless the test lists it as a World's End that scores nothing.

## Screens and UI

- Screens live in feature packages (`compendium/`, `carddetail/`, `scoring/`, `about/`, `update/`), with the card pane and the list-detail layout in `cardpane/`; shared components in `ui/component/`; the theme (`AtlasTheme`, colors, type, dimensions, stickers) in `ui/theme/`, following `design/tokens.json`.
- Components are the project's own, on Compose Foundation; Material 3 only for the bottom sheets and the list-detail scene ([ADR 0006](adr/0006-own-design-system.md)).
- The unofficial notice shows once, on first launch; whether it was seen is a `SharedPreferences` flag.
- The update check (`update/`): `UpdateCheck`, one per process, asks once per cold start for the latest Release through `LatestRelease`, which each build type provides (`app/src/debug` never asks, `app/src/release` uses `HttpURLConnection`), and hands the body to `availableUpdate` in `shared`. Google Play installs never ask. `UpdateViewModel` keeps the banner's dismissal with the activity. The button starts `UpdateDownload`, one per process: DownloadManager fetches the APK, `keepIfIntact` checks its SHA-256 against the Release's digest and deletes it on a mismatch, and `InstallUpdate`, while the activity is started, hands it through a FileProvider (`app/src/release`) to the system installer, after sending the player to the setting that lets the app install unknown apps when it can't yet.

## Invariants

- The app works offline ([ADR 0002](adr/0002-offline-without-backend.md)); its only network access is the update check ([ADR 0012](adr/0012-update-check-from-github-releases.md)). Its permissions (the update check's and those libraries add) are listed in `app/permissions-allowlist.txt`.
- Card data is never guessed: everything in `cards.json` comes from a source ([CONTRIBUTING.md](../CONTRIBUTING.md#doomlings-assets)).
- Scoring rules live in card data, as calls to named Kotlin functions ([ADR 0005](adr/0005-scoring-rules-in-card-data.md)).
- Card text language is chosen apart from the interface language ([ADR 0007](adr/0007-card-language-apart-from-interface.md)).

## Build Checks

Custom tasks in `app/build.gradle.kts` ([docs/development.md](development.md)):

- `PackageCards`, in every build: fails if an enabled set has no cards.
- `CheckPermissions`, in `./gradlew check`: fails if the merged manifest asks for a permission missing from `app/permissions-allowlist.txt`.
- `CheckGlossary`, in `./gradlew check`: fails if a translation, in the interface strings or in the language's card translation file in `assets/doomlings`, uses a word its glossary in `docs/glossary` rules out.
