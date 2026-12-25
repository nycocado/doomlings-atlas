---
name: verify-ui
description: Check the running app on a separate headless emulator, without touching the maintainer's devices. Use when a UI change needs more than the screenshot tests, such as animations frame by frame, layout switches, wide windows, back handling; or to compare a PR's screens with the approved mockup.
---

# Verify UI on a Headless Emulator

The maintainer keeps their own emulator and devices connected and tests on them. This procedure starts a second, windowless emulator and talks only to it.

## Rules

- Only `emulator-5580`. Every `adb` call takes `-s emulator-5580`, every `android` call `--device emulator-5580`. The `android` CLI picks the only connected device on its own, which may be the maintainer's.
- Never `./gradlew installDebug`, `connectedAndroidTest` or `connectedDebugAndroidTest`: they install on every connected device. Build the APKs and install them with `adb -s`.
- One emulator, and one agent on it, at a time. If `adb devices` already lists `emulator-5580`, never kill it: tell the session that started you. The session knows if one of its own agents is on it, and waits for that one; if none is, it asks the maintainer, because another session's agent may be using it. Kill yours when done: `adb -s emulator-5580 emu kill`.
- A probe test (below) is never committed.

## Start the Emulator

```sh
"$ANDROID_HOME/emulator/emulator" -list-avds
"$ANDROID_HOME/emulator/emulator" -avd <phone AVD> -read-only -no-window -no-audio -no-boot-anim -no-snapshot \
  -camera-back none -camera-front none -gpu host -port 5580 &
adb -s emulator-5580 wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done'
```

- Pick a phone AVD that is not the one the maintainer has open (theirs runs on `emulator-5554`). `-read-only` lets it share an AVD with a running instance.
- `-gpu swiftshader_indirect` segfaults at startup on the maintainer's machine; use `-gpu host`.
- `adb -s emulator-5580 shell wm density 240` gives a 720dp-wide screen, enough for the rail layout (600dp+); `wm density reset` goes back.

## Look at the App

```sh
./gradlew assembleDebug
adb -s emulator-5580 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5580 shell am start -n dev.nycocado.atlas/.MainActivity
android screen capture --device emulator-5580 -o <file>.png
android layout --device emulator-5580 --pretty
```

Read the PNG to see the screen; `android layout` gives the UI tree with bounds for `android input tap`.

## Compare the Screens with the Mockup

The screen check of [docs/agents/review.md](../../../docs/agents/review.md#the-screen-check). You didn't build these screens, and you change no code.

1. Build the PR's last commit in a worktree of your own, and get the captures from the artifact under Approved mockup in the ticket ([how](../prototype/UI.md#5-keep-it)). If you don't have the artifact tools, ask the session that started you for the files: never compare from memory or skip the check. If the artifact still holds more than one version, ask that session which one was approved. If the ticket needed no mockup, compare with what that section says; for a screen as it is on the PR's base, build and capture the base too.
2. Bring the app to each state the mockup shows, with the same content where you can, and capture it in both themes and at 200% font scale:

   ```sh
   adb -s emulator-5580 shell cmd uimode night yes   # or no
   adb -s emulator-5580 shell settings put system font_scale 2.0   # back to 1.0
   ```

3. Look at each capture beside its mockup: what is there, order, sizes, spacing, alignment, colors, type, outline and shadow, tilt. The mockup shows no 200%: there, nothing may be cut off, overlap or be out of reach, following [docs/design.md](../../../docs/design.md).
4. Report every difference, small ones too: the screen, theme and font scale, what the mockup shows, what the app shows, and both images. Name the states you couldn't reach. Whether a difference may stay isn't yours to decide.
5. Make the PR's before and after with the [`pages`](../pages/SKILL.md) skill, and return its link with your report.

The language, sample names and the system bars may differ.

## Probe an Animation Frame by Frame

For motion the screenshot tests can't see (header collapse, list and card panes moving), write a temporary instrumented test in a copy of the checkout, so its build changes never reach the branch:

```sh
rsync -a --exclude build --exclude .gradle ./ "$TMPDIR/atlas-probe/"
```

In the copy:

- `app/build.gradle.kts`: `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`, `androidTestImplementation` of the Compose BOM `ui-test-junit4`, androidx.test `runner` 1.7.0, `ext:junit` 1.3.0 and `espresso-core` 3.7.0, plus `debugImplementation` of `ui-test-manifest`. Older Espresso fails on the API 37 image (`InputManager.getInstance` is missing).
- The test uses `createAndroidComposeRule<MainActivity>()`, sets `mainClock.autoAdvance = false` and steps with `mainClock.advanceTimeByFrame()`, logging the `positionInRoot` of the moving parts (`Log.d("Probe", ...)`) and using `captureToImage()` where a pixel check helps. Drag in irregular steps: a part that trails by a frame stands out.
- The emulator runs the app in Portuguese (per-app language): look labels up with `getString(R.string...)` and format numbers with `Locale.ROOT`. The search field matches `hasSetTextAction()`.

Run it on the headless emulator only:

```sh
./gradlew assembleDebug assembleDebugAndroidTest
adb -s emulator-5580 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5580 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5580 shell am instrument -w dev.nycocado.atlas.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5580 logcat -d -s Probe
```

Report what the frames show; if the finding should stay checked, turn it into a Robolectric or screenshot test ([docs/testing.md](../../../docs/testing.md)).
