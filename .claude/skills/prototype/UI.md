# UI Mockup

Draw what a screen should look like, as pictures the maintainer can approve before anyone builds it in Compose. A mockup is one HTML page, captured at phone size in both themes. No Compose: a mockup built in the app gets kept as code.

If the question is about logic or state rather than looks, use [LOGIC.md](LOGIC.md).

## 1. Read What Is Already Agreed

- The ticket, and [docs/design.md](../../../docs/design.md) with [`design/tokens.json`](../../../design/tokens.json): colors, type, spacing and components come from there.
- [`design/screens/`](../../../design/screens): start from the prototype of the screen, if it has one. It is a reference, not an approved mockup.
- For a screen that exists, its images in `app/src/screenshotTest`: what the ticket doesn't change stays as it is.

Where the mockup leaves `docs/design.md`, say so when you show it. If it is approved, the ticket that builds it updates that file.

## 2. Draw It

- **A new screen:** 3 variants that differ in layout or in what comes first, not only in color or text. **A change to a screen:** one is enough, or 2 or 3 when there is a real choice.
- Every state the ticket names (empty, filled, a sheet open), with real card names and the longest text it must hold.
- The app's fonts, from `app/src/main/res/font`, and card art and symbols from `assets/doomlings`, by relative path.
- The theme from the address, `?theme=light` or `?theme=dark`, and the variant and state the same way.

## 3. Capture It

Work in a worktree, on a branch `mockup/<ticket>` from `origin/main`, with everything in `assets/doomlings/mockups/<ticket>/`: the captures show Doomlings art, which only that folder may hold.

```sh
google-chrome --headless --user-data-dir="$(mktemp -d)" --allow-file-access-from-files --hide-scrollbars \
  --window-size=390,844 --force-device-scale-factor=2 \
  --screenshot="$PWD/<screen>-dark.png" "file://$PWD/index.html?theme=dark"
```

This gives the size of the images in `design/screens`. A longer screen takes a taller window. Lay the page out with CSS only: a script sees another window size while the page loads.

Look at each capture before showing it: nothing cut off, fonts and art loaded.

## 4. Get It Approved

Show the maintainer the captures of both themes, say what each variant does differently, and ask which one. "The header from B with the list from C" is a normal answer: draw that and show it again.

A subagent stops before this step: it returns the paths of the captures and what differs, and the session that started it asks.

## 5. Keep It

1. Commit the page and the captures of the approved version, and push the branch. It never gets a PR, is never merged and is never deleted.
2. Link the folder in the ticket's Notes, as "Approved mockup", by commit and not by branch, so later changes don't alter what was approved: `https://github.com/nycocado/doomlings-atlas/tree/<commit>/assets/doomlings/mockups/<ticket>`.

A mockup approved for several tickets of a spec has one branch, named after the spec, and a link in each ticket.
