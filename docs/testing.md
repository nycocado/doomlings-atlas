# Testing

Which tests a change needs, where they live and how to check the running app. Commands and CI: [development.md](development.md).

## Kinds of Test

| Kind        | What it checks                                                         | Runs on                 | Lives in                                               |
| ----------- | ---------------------------------------------------------------------- | ----------------------- | ------------------------------------------------------ |
| Unit        | One function or class, pure logic                                      | JVM, no Android         | `shared/src/commonTest`, `app/src/test`                |
| Data        | The real card data and translations of every set in `assets/doomlings` | JVM                     | `shared/src/androidHostTest` (`CardDataIntegrityTest`) |
| Integration | Real parts together: a ViewModel with saved state, Android resources   | JVM with Robolectric    | `app/src/test`                                         |
| UI          | Compose screens: what shows, taps, navigation, accessibility           | JVM with Robolectric    | `app/src/test`                                         |
| Tools       | The commands in `tools/pages`, on small images made in the test        | Python                  | `tools/pages/tests`                                    |
| Screenshot  | How a preview looks, against a saved image                             | JVM (preview rendering) | `app/src/screenshotTest`                               |
| End to end  | The installed APK, as a player uses it                                 | Headless emulator only  | Not set up; checked by hand before a release           |

## Running Tests

None needs an emulator or device. All of them run on the JVM, but those of the pages, which run on Python ([setup](../tools/pages/README.md#lint-and-tests)).

| To run                         | Command                                                     |
| ------------------------------ | ----------------------------------------------------------- |
| Everything, before a PR        | `./gradlew spotlessApply check validateDebugScreenshotTest` |
| Unit, data, integration and UI | `./gradlew test` (`:app:testDebugUnitTest` for `app` only)  |
| One UI test class              | `./gradlew :app:testDebugUnitTest --tests '*NoticeTest'`    |
| Screenshot tests               | `./gradlew validateDebugScreenshotTest`                     |
| The commands of the pages      | `python -m unittest discover -s tools/pages/tests`          |
| Save new screenshot images     | `./gradlew updateDebugScreenshotTest`                       |

On every PR, CI also runs what a change rarely breaks. Run it here when you touch that part:

- `./gradlew assembleDebug`: the debug build, packaged.
- `./gradlew assembleRelease lintRelease`: the release build, and Lint on it, for `app/src/release`, R8 or a dependency.
- `python3 -m unittest discover -s .github/scripts`: the tests of the workflows' scripts.
- The commands of the pages, above: also for a change to their template, to `design/` or to the app's fonts, which they read.
- On Windows and macOS, the commands of the pages: `pages.yml` runs their tests there, as part of the PR.
- `uvx zizmor==1.31.1 .github/`: the audit of the workflows.

Two build errors that aren't the change's fault:

- **"Number of loaded files in snapshots differs":** delete `app/build/kspCaches` of that checkout.
- **"Could not initialize class ksp.com.intellij.ide.plugins.PluginEnabler":** the Gradle daemon is broken, and other builds may be using it. Leave it running and start another by giving different arguments: `./gradlew "-Dorg.gradle.jvmargs=-Xmx2049m -Dfile.encoding=UTF-8" <tasks>`. Every later command of that work needs the same argument, or it goes back to the broken one.

## UI Tests on Robolectric

Robolectric is set up in `app`. The UI tests in `app/src/test` run the real app: the real `MainActivity` with Hilt (`@HiltAndroidTest`, `HiltTestApplication`) and the Classic cards of the packaged data (`TestCardRepositoryModule`), so a new set doesn't move their card names and group sizes. They drive it like a player with Compose's test APIs and check what shows.

- Extend `AtlasBehaviorTest`: it sets the phone-sized window, Hilt and the Compose rule. Put `@HiltAndroidTest` on the test class itself, as Hilt requires.
- Open the app only through `launch()`, `launchPastNotice()` or `killAndRestore`: what they open is closed after each test. Compose keeps every attached screen in a static list, so one left open stays in memory until the test process runs out of it and hangs, without failing.
- For the Score tab and a game, extend `ScoreBehaviorTest`, which knows how to start a game, add players and pick catastrophes.
- Look text up by its string resource (`text(R.string.about)`, `button(R.string.back)`), never hard-coded (points with `pointsText`); take card names from the set's `cards.json` (`assets/doomlings/classic/cards.json`).
- A control is found by what TalkBack says of it, `described("Ice Age")`, whether the app gives it as a content description or as a text, which can say its language. `shown(text)` and `text(id)` leave out what the app has TalkBack read out as something opens, which is a text too: `announcementTexts()` gives that, and only what Android hands to TalkBack, as Compose keeps from it what another node covers.
- The notice's "seen" flag lives in the preferences named by `APP_PREFS` and `NOTICE_SEEN`: `launch()` starts as on first launch, `launchPastNotice()` after accepting it.
- Robolectric runs on Android 16 (SDK 36) with native graphics, set in `app/src/test/resources/robolectric.properties`: Espresso, which Compose tests idle through, can't inject input on Android 17 yet. Change `sdk` there once it can.
- What only an old Android does runs on that version, with `@Config(sdk = [26])` on the test class (see `FirstFocusTest`).
- Compose's built-in accessibility checks don't run on Robolectric: they report NOT_RUN, as they only evaluate Android views, not Compose content ("Composable content is not evaluated in this environment"). They are not set up here, and `assertAccessible()` replaces them for labels.
- `assertAccessible()` is the accessibility sweep that does work here: call it on every screen a test reaches (compendium, trait and catastrophe detail on a phone and beside the list, About, the notice); `AccessibilitySweepTest` proves it fails on a clickable without a label. It fails if any node with a click action has neither text nor a content description, skipping nodes scrolled out of the window. It also fails if Compose keeps one from TalkBack, as another node covers it, unless what covers it is another control. A link in a text has no label of its own, so it passes when the node itself or an ancestor has text. It doesn't check touch size (Compose widens every touch area to 48dp, which is what [docs/design.md](design.md#accessibility) asks for) nor contrast (the design tokens and a visual review cover that).
- `killAndRestore(scenario)` closes the app and brings it back as Android does when it needs the memory: new ViewModels, only the saved state, the card data and the game in progress read again by new owners, and card data that arrives after the first frames. Use it, not a rotation, to test what a screen keeps: `scenario.recreate()` keeps the ViewModels with their data, so it hides what a slow load loses. Rotate only to test the rotation itself. Its block looks at the screen while the data loads. For an app the player closed and opened again, close the scenario and call `process.restart()` before the next launch: without it the owners live on, and the test passes from memory. Other singletons, as the update check, live on in both; a new owner of saved data goes in `TestProcess`. `onCleared`, `onDispose` and `ON_DESTROY` run too, which Android skips when it kills the process.
- A card browser, as the compendium, filters its cards off the main thread. `waitForIdle()`, and every search for a node, waits for that too, through `CountingFilterDispatcher`; a ViewModel made in a test, without a screen, has to wait for its cells itself.
- `showBars(NavigationBarSide.Left)`, before `launch()`, gives the windows Android's status bar and its three navigation buttons, below or at a side; `assertClearOfBars()` then fails on each control or text under one. Call it on every screen whose layout a change touches, with the bar below and, on a phone on its side, at each side. What scrolls counts only at the end of its scroll: call it again after `scrollToEnd(last)`. You name the last thing on the screen, such as `hasText(...)`, because the end moves while content still loads; it fails when that never shows or nothing scrolls. The check covers screens and sheets. With a dialog open it fails, as Robolectric doesn't place dialogs where Android does: there, assert that the button is displayed, is at least 48dp tall and works (see `NoticeTest`), and check its place with the `verify-ui` skill. `AndroidBarsTest` proves it fails when it should.
- Wide windows: `@Config(qualifiers = "w1280dp-h800dp-xhdpi")` on the test class (see `WideWindowTest`). Use `pressBack(scenario)`, which lets the screen settle first, and `waitUntilDoesNotExist` while the card's pane fades out.

## What a Change Needs

- **Logic in `shared`** (cards, filter, rules, scoring): unit tests, written first. A scoring rule gets a test with a real pile and its expected score.
- **Card data** (`cards.json`, enabled sets or types): the data tests pass; a new kind of mistake they can't catch gets a check in `CardDataIntegrityTest`.
- **A component or screen:** a `@PreviewLightDark` preview, added to the screenshot tests, and the new images saved with `./gradlew updateDebugScreenshotTest` in the same PR. A screen, a sheet or a dialog also takes `@SmallWindowPreviews` there, which adds a small phone at 200% font scale in Portuguese and a phone on its side. Look at each new image: one that shows a problem still passes. Judge a focus ring, a color or a position by the pixels of the image, not by what the semantics say. A screen is also tested with text at 200% in a window 320dp wide (see `theHintShowsWholeInLargeTextOnASmallPhone` in `SearchFieldTest`), which finds what the 360dp of those previews hides. A new kind of control, or one in a place that could cut its focus ring, also gets an image with the focus in `FocusScreenshots.kt`.
- **Behavior on screen** (navigation, back, state after the app is restored, the unofficial notice): a UI test on Robolectric.
- **The commands of the pages** (`tools/pages`): unit tests, written first. For the template (`.claude/skills/pages/template`), which has no tests, captures of a page of each kind at 390, 720 and 1280 wide in both themes, all looked at.
- **Motion, wide windows and whatever else the images and Robolectric can't show:** look at it on an emulator, and describe what you saw in the PR. For a PR an agent wrote, the [screen check](agents/review.md#the-screen-check) does it.

Test behavior through public interfaces, not implementation details, and take expected values from an independent source (the rulesheet, a card, a worked example), never from the code under test.

## Checking the Running App

The maintainer tests on their own emulator and devices; nothing else may touch them. Agents use the `verify-ui` skill, which starts a separate headless emulator on port 5580 and installs only there. `installDebug` and `connectedAndroidTest` are off limits: they install on every connected device.
