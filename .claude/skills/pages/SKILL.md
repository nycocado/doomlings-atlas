---
name: pages
description: Make a page for the maintainer to look at, in the project's one template, from a small data file. Use when something is easier to judge on a page than in the chat - the before and after of a PR's screens, a mockup to approve, a report with findings, tables or diagrams - or when another skill asks for a page.
---

# Pages

A **page** is what the maintainer opens to judge something: what changed, what to approve, what was found. Its look is decided and lives in `template/`. You write **data**, `page.json`, and the commands draw the page from it: compare images, crop, number, place the marks, check. There is no HTML to write, and none to read afterwards.

Your time goes into looking and into the words.

Run `python3 tools/pages/pages.py` (`python` on Windows) without arguments for the commands. If something it needs is missing, it says so in one line: run its `setup`, once per machine. Everything happens in `~/.cache/atlas-pages/<page>/`, outside every worktree. A `<page>` is the number of the ticket or PR and its kind, such as `321-mockup`, `321-report` or `350-before-after`: each has its own folder and its own address, and making one never touches another.

| In the folder       | What it is                                                                     |
| ------------------- | ------------------------------------------------------------------------------ |
| `page.json`         | The data: all you write                                                        |
| `images/`, `look/`  | What `compare` and `look` leave for you to open; the next `compare` makes them again |
| `drawing/`          | For a mockup, what it was drawn from, published as it is                       |
| `page/`             | The finished page, which is what gets published; `build` makes it again        |

Nothing of a page goes into the repo.

## 1. Start

- **The before and after of a PR:** `compare <PR>`, open or merged, makes `<PR>-before-after`. It compares the saved images of the screenshot tests and lists every change, then starts `page.json` with an empty text for each.
- **A mockup or a report:** `new mockup <ticket>` or `new report <ticket>`. For a mockup, look at the ticket's Approved mockup first (below). A page about no ticket takes a name in its place, and `"source": {}`; a name that starts with a date, such as `2026-12-25-audit`, is not taken for a ticket.
- **A second page of the same kind:** put something after the number. `new mockup 321-2` makes `321-2-mockup`, still a page of #321.
- **Anything else:** start from the closest of the three. A kind is only a starting set of blocks: any page combines any of them ([BLOCKS.md](BLOCKS.md)), including a comparison inside a report. A page written by hand may leave out the comparison in its folder: `build` says so, and stops only at a text already written for it.

If the page is already there, go on with it when it is the one you were asked for: it is published at the same address.

**An approved mockup never changes.** Before starting or publishing a mockup, read Approved mockup in the ticket (`gh issue view <ticket>`): the folder may be gone, so the command can't tell. If it links an artifact, never publish to that one, whatever its title, and leave its folder as it is. The new design is `<ticket>-2`, or the first number after it that no mockup of the ticket has, in `~/.cache/atlas-pages` or in `list_artifacts` ([prototype](../prototype/UI.md#5-keep-it)).

## 2. Look

For a comparison, open **every** `look/<change>.png` and **every** image of a new screen, in each theme and at 200%, however many there are. The list tells where the pixels differ; only your eyes tell what it means and whether it is right. A screen under "nothing of their own" shares a change with one of those, and the page only names it: its files are listed too, for when the change may sit differently there, as at 200% or in another language. Where a crop isn't enough, open the whole image in `images/`, or enlarge a part with `look <page> images/<image>.png x,y,w,h`.

While looking, hunt for what looks **wrong**, asked for or not: text cut or overlapping, something off center or out of its box, a theme that lost its contrast, a stray line, a change the PR doesn't mention. The agent that built the screen often missed it. Each one goes on the page as a doubt (`"doubt": true`) and in your message.

This step is done when every change and every image of a new screen was opened, and you know what to say of each, or what you doubt.

## 3. Write

Fill in `page.json`. The fields, the blocks and how to point at a place are in [BLOCKS.md](BLOCKS.md): read it before the first page of a session.

- In the language of the chat, with its accents. `--lang en` when it isn't Brazilian Portuguese.
- `summary` is the conclusion, in one line, then what it rests on. `decision` is the question the maintainer has to answer, with your recommendation, and how to answer by number; without one, the page says there is nothing to decide.
- A change's text says what a player sees differently and why, not where the pixels are. The same change in several ids gets one text, under all the ids.
- Refer to anything numbered by its id, `[[id]]`: the build puts the number there, so numbers never go stale.
- What the images can't show (motion, a state without a saved image, what you didn't open) goes in the last note, each with its reason. A PR that changes such a thing and has no image of it says so there.
- Leave out secrets, account data and paths of this machine.

## 4. Build

`build <page>`. It stops at the first mistake and names its place, and it lists what still has no text: go on until it lists nothing. It prints the number each id got, for your message.

For the first page with a new diagram, or with marks you placed by hand, capture it and look. On Linux, and with the path of Chrome and a temporary folder of its own on another system:

```sh
google-chrome --headless --user-data-dir="$(mktemp -d)" --allow-file-access-from-files --hide-scrollbars \
  --window-size=1280,3000 --screenshot=<file>.png "file://$HOME/.cache/atlas-pages/<page>/page/index.html"
```

A comparison needs no capture: you have already seen its images.

## 5. Publish

Each page is a private artifact of its own:

1. **Find where it goes.**
   - **For a mockup, read Approved mockup in the ticket first.** The artifact it links is never published to, even when its title is the one of this page. If you drew a new design under that title, start `new mockup <ticket>-2` ([which number](#1-start)), move the drawing, the captures and the texts there, keeping the `name` the new `page.json` starts with, and build it.
   - `list_artifacts` of the `claude-artifacts` tools with `query: "#<number>"` lists every page of the ticket. If one has the title of this page, and isn't an approved mockup, publish to that one, with its `slug` and version, so the address stays the same.
   - If none has, create it, with the title `build` gave the page (`<title>` of `page/index.html`, such as "#298 antes e depois" or "#321 mockup 2").
2. `publish_files` with the files `build` lists under "To publish", which differ from the last publication, each with its path in `page/` as `as`, and those under "To remove" as `remove`. When `build` lists every file for a page that already exists, the folder is new: add `mode: "replace"`.
3. Run `published <page>`, so the next `build` knows what is up.
4. Check with `get_artifact` that `read` is `owner`. Never share it.

Without the artifact tools, or when `publish_files` refuses the folder because the session may not read it, hand over the path of `page/` instead: `index.html` opens by itself, and a session that can publishes it. That access is the maintainer's to give (`/add-dir ~/.cache/atlas-pages`): ask for it, and leave the page where it is.

## 6. Hand Over

Give the maintainer the link, the conclusion and the question, and name what looks wrong by its number. If you are a subagent, return the same to the session that started you.

After new commits, run `compare <PR>` again: it keeps your texts, and says which changes are new and which images were redrawn, to look at, and what is gone, with its texts to move. Then steps 2 to 5 for those.
