# UI Mockup

Draw what a screen should look like, as pictures the maintainer can approve before anyone builds it in Compose. A mockup is drawn in HTML and captured at phone size in both themes; the maintainer sees the captures on a page made with the [`pages`](../pages/SKILL.md) skill. No Compose: a mockup built in the app gets kept as code.

If the question is about logic or state rather than looks, use [LOGIC.md](LOGIC.md).

## 1. Read What Is Already Agreed

- The ticket, and [docs/design.md](../../../docs/design.md) with [`design/tokens.json`](../../../design/tokens.json): colors, type, spacing and components come from there.
- [`design/screens/`](../../../design/screens): start from the prototype of the screen, if it has one. It is a reference, not an approved mockup.
- For a screen that exists, its images in `app/src/screenshotTest`: what the ticket doesn't change stays as it is.

Where the mockup leaves `docs/design.md`, say so when you show it. If it is approved, the ticket that builds it updates that file.

## 2. Draw It

- **A new screen:** 3 variants that differ in layout or in what comes first, not only in color or text. **A change to a screen:** one is enough, or 2 or 3 when there is a real choice.
- Every state the ticket names (empty, filled, a sheet open), with real card names and the longest text it must hold.
- The app's fonts, from `app/src/main/res/font`, and card art and symbols from `assets/doomlings`.
- The theme from the address, `?theme=light` or `?theme=dark`, and the variant and state the same way.

## 3. Capture It

Read Approved mockup in the ticket. If it is empty, start the page with `python3 tools/pages/pages.py new mockup <ticket>`; if it links an artifact, that design never changes, and yours is a new page, `new mockup <ticket>-2` ([which number](../pages/SKILL.md#1-start)). Work in the folder the command makes, such as `~/.cache/atlas-pages/<ticket>-mockup/`: a worktree may be removed with everything git doesn't see in it, and nothing of a mockup goes into the repo. If the folder is already there, the command says what to do.

Draw in its `drawing/`: `mockup.html`, with its styles and the fonts and art it uses copied beside it, all by relative path. That folder is published with the page, so that whoever builds the screen reads exact sizes and colors there instead of measuring the captures. From inside it:

```sh
google-chrome --headless --user-data-dir="$(mktemp -d)" --allow-file-access-from-files --hide-scrollbars \
  --window-size=390,844 --force-device-scale-factor=2 \
  --screenshot="$PWD/../<screen>-dark.png" "file://$PWD/mockup.html?theme=dark"
```

This gives the size of the images in `design/screens`. A longer screen takes a taller window. Lay the page out with CSS only: a script sees another window size while the page loads.

Look at each capture before showing it: nothing cut off, fonts and art loaded.

## 4. Get It Approved

1. Finish the page as the `pages` skill says (steps 3 to 5): an item for each variant and state, named, with its captures of both themes side by side, and points on what differs or needs explaining.
2. Give the maintainer the link, say what each variant does differently, and ask which one. "The header from 2 with the list from 3" is a normal answer: draw that and publish it to the same artifact.

Only the maintainer's words approve it, in the chat or in a comment of theirs on the artifact.

A subagent stops before asking: it returns the link and what differs, and the session that started it asks.

## 5. Keep It

Once the maintainer has chosen, leave only the approved version in `page.json` and in `drawing/`, in all its states, build, and publish to the same artifact, removing the files `build` says to remove: whoever builds or checks the screens must find one design there. If there was a single version and it was approved as it was, publish nothing.

Then put the artifact's link and the date under Approved mockup in the ticket, or in each ticket it covers. Nothing is published to that artifact after that, even when its folder is gone: a later design is a page and an artifact of its own, `<ticket>-2`, and the ticket's link changes when that one is approved.

To get the approved mockup back, always start from that link, never from the folder it was made in, which may be gone or hold something newer: `list_files`, then `read_file` with `paths`, which saves the files as they were published. One call takes 32 files and 4 MB at most.

- `drawing/mockup.html`, with its styles: the exact sizes, spacing and colors to build from.
- `img/`: the captures the maintainer approved, which the screens are compared with.
- `data.js`: what each capture is and what its points explain.
