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
- The app's fonts, from `app/src/main/res/font`, and card art and symbols from `assets/doomlings`.
- The theme from the address, `?theme=light` or `?theme=dark`, and the variant and state the same way.

## 3. Capture It

Work in `design/mockups/<ticket>/` of your worktree. Git ignores it: nothing of a mockup goes into the repo. The mockup's own page is `mockup.html`, and the fonts and art it uses are copied beside it.

```sh
google-chrome --headless --user-data-dir="$(mktemp -d)" --allow-file-access-from-files --hide-scrollbars \
  --window-size=390,844 --force-device-scale-factor=2 \
  --screenshot="$PWD/<screen>-dark.png" "file://$PWD/mockup.html?theme=dark"
```

This gives the size of the images in `design/screens`. A longer screen takes a taller window. Lay the page out with CSS only: a script sees another window size while the page loads.

Look at each capture before showing it: nothing cut off, fonts and art loaded.

## 4. Get It Approved

1. Write `index.html`, the page the maintainer approves: every variant and state, named, with its captures of both themes side by side. It uses the captures because an artifact's page doesn't receive `?theme=`.
2. Publish the whole folder as an artifact, with `publish_files` of the `claude-artifacts` tools and a title that names the ticket. Check with `get_artifact` that `read` is `owner`, and never share it: only the maintainer sees mockups.
3. Give the maintainer the link, say what each variant does differently, and ask which one. "The header from B with the list from C" is a normal answer: draw that and publish it to the same artifact.

Only the maintainer's words approve it, in the chat or in a comment of theirs on the artifact.

A subagent stops after step 2: it returns the link and what differs, and the session that started it asks. Without the artifact tools, it returns the folder's path, and the session publishes it.

## 5. Keep It

Once the maintainer has chosen, publish to the same artifact only the approved version, in all its states, and remove the files of the others (`mode: "replace"`): whoever builds or checks the screens must find one design there. If there was a single version and it was approved as it was, publish nothing.

Then put the artifact's link and the date under Approved mockup in the ticket, or in each ticket it covers. The artifact doesn't change after that: a later design is a new one, and the ticket's link changes when that one is approved.

To get the files back from the link, use `list_files`, then `read_file` with `paths`, which saves them as they were published. One call takes 32 files and 4 MB at most.
