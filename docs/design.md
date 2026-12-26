# Design

The app's visual design: a game table at sunset, with **stickers** (thick outline, hard shadow, everything rounded like the doomlings) and **cards lying on the table**, slightly tilted. Built in Compose on our own design system ([ADR 0006](adr/0006-own-design-system.md)).

This file covers the look only. Screen flows, scoring steps and game rules are decided per feature, following [ROADMAP.md](../ROADMAP.md) and [docs/rules](rules/README.md).

## Files

- [`design/tokens.json`](../design/tokens.json): colors for both themes, type, spacing, radii, strokes and shadows. Source of truth for the Compose theme.
- [`design/brand/`](../design/brand): app logo, interface icons, trait color glyphs, the adaptive app icon layers and the README banner (light and dark).
- [`design/screens/`](../design/screens): prototype screens in both themes, with placeholder cards. A visual reference only: their content, steps and rules are suggestions, not decisions.
- [`assets/doomlings/symbols/`](../assets/doomlings/symbols): card symbols, redrawn from Doomlings originals. Doomlings material, see its [notice](../assets/doomlings/NOTICE.md).

## Principles

- **Sticker, not Material.** Every control and card is a sticker: `surface-sticker` fill, `outline` border at `stroke-sticker` (2.5) and, when tappable or emphasized, `shadow-sticker` (hard offset shadow, no blur). No soft elevation, no gradients (except the rainbow and wonder inks in card text and the paint of a trait of several colors, below).
- **The table at sunset.** Floor is `surface` (peach paper by day, purple night in the dark theme). Headers and the dock use `inverse-surface`, and every header has the **sunset band** below: `sunset-red`, `sunset-orange`, `sunset-yellow`, `sunset-sea`, in four equal blocks. Every header's title row is as tall as a round button (48dp), whether one is there or not, so all headers share their metrics. On scrolling screens the header title and band collapse as the content scrolls and come back at the top; the search stays.
- **Cards are objects.** Cards have an outline and a hard shadow (`shadow-sticker` for a thumbnail, `shadow-sticker-lg` for the big card of the card detail), tilted between −3° and +2.5°: a thumbnail's tilt is fixed by its position, the big card's is picked when it opens (never random per render). Never cropped, nothing drawn over the art.
- **Color is data.** The five trait colors (`trait-blue`, `trait-green`, `trait-purple`, `trait-red`, `trait-colorless`) appear only where they mean a card's color. Sunset tones decorate and player colors identify players, after their Gene Pool card; neither ever means a trait color.
- **Unofficial, and saying so.** The notice "Unofficial, not affiliated with or endorsed by Doomlings LLC" shows on first launch and stays one tap away, on About. No Doomlings logo, nothing imitating its lettering.
- **Motion follows the hand.** Layout changes happen at once: the panes as a card opens or closes, the rail and stacked layouts switching, the info button coming and going; only the card's pane fades. Animation is kept for what the player moves directly: the header collapsing with the list, the filters, opening and closing a Treasure's story, and switching the card language: the text crossfades, the bubbles resize and the selector's highlight slides, once the card is open (never as it opens). In scoring: switching dock tabs crossfades the screens under the dock while its highlight slides; a flow (the game, the catastrophe picker) slides in over the screen it starts from and back out; the game's steps slide toward the step tapped; player tokens grow in and fade out as players come and go, the others sliding into place; a catastrophe slot crossfades to its card; the player sheet slides up. All in 350ms with `FastOutSlowInEasing`.

## Tone

- Playful and direct, second person ("Which doomling are you looking for?").
- In English, game terms stay as printed: Trait, Dominant, World's End. Which ones the other languages translate is in [CONTRIBUTING.md](../CONTRIBUTING.md#translations).
- Sentence case in titles and buttons. Uppercase only on sticker labels (`label-sm`: "WORLD'S END", "DOMINANT").
- No emoji. Signed numbers use the typographic minus (−1, +3) and tabular figures.

## Color

Two themes: `light` ("Day", default) and `dark` ("Game night"). No Android dynamic color.

- `on-surface` on `surface` / `surface-sticker*`: main text. `on-surface-variant`: secondary (≥6:1).
- `inverse-surface` + `on-inverse-surface`: headers, dock.
- `primary` / `on-primary`: filled action and active segment (ink by day, yellow at night).
- `highlight` / `on-highlight`: what is selected now (active dock item, chosen option, current step, points badge, dominant).
- `sunset-*` with `on-sunset`: the sunset band and forward buttons in flows.
- Player: each player's colors come from their Gene Pool card (blue, black, rainbow, pink, green, orange in Classic), the same in both themes: `player-<card>-frame-<n>` (the card's colors as blocks), `player-<card>-center`, and `player-<card>` with `on-player-<card>` for the name (≥6:1). Not trait colors: a player's blue never means a blue trait.
- Trait: `trait-<color>` (exact card color, same in both themes) with `on-trait-<color>` on top; a trait of several colors paints them as a smooth diagonal gradient, top-left to bottom-right, with evenly spaced stops in the order of its data, and what is drawn over it takes the `on-trait-<color>` with the most contrast across the whole gradient, ≥3:1, so it carries glyphs and dots but no text; `trait-<color>-ink` for glyphs, names and inked words of card text on surfaces; `trait-<color>-container` for soft backgrounds.
- Borders and shadows use `outline`: ink by day, light lilac at night. That keeps stickers readable in the dark.
- `tag` with `on-tag`, `tag-curious` and `tag-exotic`: the printed-tag pills, the same in both themes. A Curious or Exotic trait's coral, fish or shell and its qualifier are one pill, the qualifier word in its color wherever the language puts it, the rest of the label and the glyph in `on-tag`. Both words are capitalized ("Curious Coral", "Coral Curioso"), as on the printed tag, an exception to sentence case. Dragon is the same pill without a qualifier. The usual `outline` border keeps the edge on the dark theme.
- `yellow-ink`: the yellow ink, for the heading and text of the blocks a card prints in yellow (a Catastrophe's World's End and a Trinket's Pocket Objective) and for yellow spans of card text (a darker gold by day, yellow at night, ≥5.5:1 on `surface-sticker`). A trait's World's End stays in `on-surface`.
- `wonder-ink-orange`, `wonder-ink-teal`, `wonder-ink-blue`: the stops of the wonder ink, the orange-to-blue gradient of Age of Wonder's text (the card's colors at night, darker by day, ≥5.2:1 on `surface-sticker`). Decoration, not a trait color.

## Typography

- **Fredoka** (`display`) for titles, card names and numbers; **Atkinson Hyperlegible Next** (`sans`) for body, card text and labels. Both are OFL on Google Fonts and ship in the app for offline use.
- Scale (sp): `display` 36, `headline` 30, `title-lg` 22, `title-md` 16, `numeral-xl` 64, `numeral-lg` 32, `numeral` 28, `body-lg` 18 (card effects, weight 600), `body-md` 15, `body-sm` 13, `label-lg` 15, `label-sm` 12. Test at 200% font scale.

## Shape and Space

- 4dp grid: `space-1` 4 · `space-2` 8 · `space-3` 12 · `space-4` 16 · `space-5` 20 · `space-6` 24.
- Radii: `radius-card-sm` 10 and `radius-card-lg` 16 (cards), `radius-md` 22 (stickers), `radius-lg` 32 (header base and panels), `radius-full` (pills, discs, dock).
- Strokes: `stroke-thin` 2, `stroke-sticker` 2.5, `stroke-strong` 3. Shadows: `shadow-sticker` 3 and `shadow-sticker-lg` 5, always offset down and right.
- Minimum touch target: 48dp.

## Logo and App Icon

- The logo is the **trait compass rose**: four points in the exact card colors (north blue, east green, south red, west purple), a colorless disc in the center, sticker outline and shadow. The name is Fredoka 700 converted to curves.
- `mark.svg` on light backgrounds, `mark-dark.svg` on `inverse-surface`, `mark-flat.svg` below 32px, `mark-mono.svg` for single-color uses. Lockups pair the mark with the name. Clear space: half the mark's height. Minimum size: 16px (flat), 120px wide for the horizontal lockup.
- Never recolor or rotate the points, never set the name in another font, never place it near the official game logo.
- The adaptive app icon is `mark-dark` on a plain `inverse-surface` background. Layers in `design/brand/app-icon/` (108dp grid, foreground within the 66dp safe zone), plus a monochrome layer for Android 13+ themed icons. No text, nothing from the official logo.

## Icons

- **Trait glyphs:** drop = blue, leaf = green, hexagon = purple, flame = red, dashed ring = colorless. 24dp alone and the height of the text beside a name (16dp on the thumbnail, 18dp on a pill), one ink, tinted with `trait-<color>-ink`. Always next to the color name or in `contentDescription`.
- **Interface icons** for game concepts: Gene Pool, catastrophe, age, trait, Meaning of Life, trait pile, hand, face value, scanner, swap, steal. 24 grid, 2.2 stroke, round caps and joins, tinted with `on-surface`.
- **Card symbols** (action, play when, spell, suppress, attachment, World's End, drop of life, dominant, compass star, subspecies, tags): redrawn in the sticker style, recognizable next to the printed card. They are the only version of these symbols, both inside card text and in the interface. Inside text: 1.3em high (action 1.15em), centered on the line, always with `contentDescription`.
- Generic icons (back, search, more): Material Symbols Rounded at a matching weight.
- In the app, SVGs become vector drawables with colors bound to theme tokens (one drawable per symbol, not per theme).

## Components

Visual specs only; content and behavior are defined with each screen.

- **Card thumbnail:** card image with `outline` border at `stroke-sticker`, `radius-card-sm`, `shadow-sticker` and a tilt between −2.5° and +2.5°. Name below in `title-md` with the trait glyph. No badges over the art. The one exception is the catastrophe picker: a card another slot of the game has is faded to 40%, with an `inverse-surface` chip ("already the 1st") at its top left.
- **Card stack:** a card group, drawn as a card thumbnail of the first variant with two `surface-sticker` silhouettes behind it (same outline and shadow, offset 3dp and tilted 2.5° either way). The name line carries the count ("Kidney ×6"). Still nothing over the art. Tapping it opens the group.
- **Open card group:** the stack's cell is replaced in place by a collapse cell and then the variants, all ordinary cells of the grid that wrap from row to row, with the next cards right after the last variant. The collapse cell is as wide as a card but holds only a 48dp round `surface-sticker` button (`outline` border, `shadow-sticker`, chevron up) with the group's name and count under it ("Kidney ×6", `title-md`), both centered in a cell the size of a card's art; it never covers a card. Nothing is drawn behind the cells.
- **Card detail:** top panel in `trait-<color>` with a dot pattern in `on-trait-<color>` (every card that isn't a trait in `surface-sunk` with dots in `outline-soft`), base radius 40dp, large card tilted at a random angle between −3° and −1.5° or +1.5° and +2.5° (never near straight), picked when it opens and kept while it stays open, with `stroke-strong` and `shadow-sticker-lg`, large points badge stuck on the panel edge. Name in `display`; pills for color (glyph + name), type and keywords. Effect text in a `surface-sticker` bubble (`radius-md`, `shadow-sticker-lg`) in `body-lg`. A Treasure's story is its own bubble above the effects, in the flavor's style (`body-md` italic in `on-surface-variant`), with a blank line between paragraphs; it opens collapsed to its first 4 lines, ending in an ellipsis, with a text button below them, "Read more" or "Read less" in `label-lg` `on-surface`, 48dp tall to touch, only when the story has more to show. TalkBack reads it as a button with the story's state (collapsed or expanded), and the story opens and closes with the 350ms crossfade and resize of the other text changes. A small-type span is drawn in `body-md` size, in the same block and weight, and its symbols scale with it. An inked span of the text is in its color's `trait-<color>-ink` (`trait-colorless-ink` for colorless), in both themes; a rainbow span is a horizontal gradient of the four trait inks, red, green, blue, purple, across the span, and a wonder span (Age of Wonder's text) one of `wonder-ink-orange`, `wonder-ink-teal` and `wonder-ink-blue`: the only gradients in text, as the cards print them. A card's name keeps `display` even where the card prints it in color. A cited name inside an inked span keeps its citation style, and TalkBack reads the words only. A card name cited in the effect or World's End is in the cited trait's `trait-<color>-ink` (`trait-colorless-ink` for a colorless trait, `on-surface` for any card that isn't a trait), with no underline, followed by a diagonal arrow 0.8em high in the same color, drawn like Material Symbols Rounded `arrow_outward` at the weight of the other generic icons (not `open_in_new`, which means leaving the app); the name and its arrow never break across lines. It opens that card, and back returns to the card that cited it; TalkBack reads the name only, as a link. Round 48dp back button with `shadow-sticker`.
- **Color disc filter:** 48dp disc filled with `trait-<color>`, glyph in `on-trait-<color>`, label below. Selected: double ring (`surface` + `outline`, 3 each); glyph and label stay. Several can be marked at once, each with its double ring.
- **Set filter:** a "Sets" pill in `surface-sticker` with `shadow-sticker` at the end of the title row, right-aligned and absent while the cards load (when the row can't fit the title, the color hint and the pill, the hint wraps below the title), in `highlight` with the count ("Sets: 2") once sets are chosen. It opens a Material 3 sheet in `surface`, as tall as its content needs and scrolling when that doesn't fit, with one row per set in release order: a 24dp checkbox (`primary` with a check when on) and the set's name in `title-md`.
- **Segmented selector:** `surface-sticker` track with outline; active segment in `primary` / `on-primary`. When it scrolls, as the row of kinds does, the content fades out at an edge only while there is more that way.
- **Language selector:** `inverse-surface` track, fully rounded, 3dp padding and 4dp gap, hanging on the top-right edge of the first text bubble (18dp above it, 14dp in); on a card without a text bubble, on its own row aligned right. Options 30dp tall, at least 44dp wide, with the language code (EN, PT, ES) in `label-sm`: the `highlight` slides to the tapped option and its code is `on-highlight`, inactive codes are `on-inverse-surface`. A first text bubble the selector hangs on has `Space.s2` more space above it, so the selector clears the pills. Touch target 48dp. Accessibility names are the languages in themselves (English, Português, Español).
- **Search field:** 52dp `surface-sticker` pill with `outline` border, placeholder in `on-surface-variant`, inside the dark header.
- **Points badge:** round `highlight` sticker with the value in `numeral` (`numeral-lg` at 68) and `outline` border. Sizes 28, 40 and 68 (detail, tilted +8° with `shadow-sticker`). Same yellow regardless of card color.
- **Dominant badge:** `highlight` pill with star and "DOMINANT" in `label-sm`, or the star alone in a 22dp disc. Icon-only always has `contentDescription`.
- **Player token:** round token with the creature of the player's Gene Pool card (`assets/doomlings/classic/gene-pools/creatures/`) and the name below; the name always shows. The creature is the protagonist: the disc is `player-<card>-center` out to 0.86 of the radius inside the outline, the card's frame colors only a thin ring around it as hard-edged blocks, clockwise from the top-left on the card's diagonal, in equal shares (black: 50, 20 and 30%), with the sticker `outline` (`stroke-sticker`) and `shadow-sticker`. The creature spans 1.04 of the diameter, a little left and low, over the disc and its outline (never clipped), with a 2dp shadow of ink at 35% below it. Sizes: 72 on the Match step and in the player sheet, 54 in the game summary, 78 in the empty Score tab. Editing: double ring (`surface` + `outline`, 3 each) outside the disc, which keeps its size, with the disc's shadow, as the color disc filter's selection and a chosen Gene Pool card in the player sheet. A Gene Pool card another player has: the disc at 35% and grayed, its name at 50%, and the owner's name on an `inverse-surface` chip at its top right. Done: check seal in `primary`. Add: dashed disc. In tabs it becomes a pill: a 24dp chip of the creature (its frame two halves on the diagonal, the first two blocks, rainbow's first and fourth so its yellow half doesn't run into its center, and the center from 0.70 of the radius) and the name in `on-player-<card>` on `player-<card>`, inside the frame's blocks as 45° bands 19% of the pill's height thick, in the token's shares; the active pill is marked with the double ring, as the token's editing state.
- **Step header:** steps in the dark header, below the title, centered and joined by short `on-inverse-surface-variant` lines. Each step can be tapped at any time. Done: `on-inverse-surface` disc with check. Current: `highlight` disc with the number, bold label. Upcoming: outline only. When the header collapses the steps stay, as the compendium's search does.
- **Catastrophe slot:** a `surface-sticker` row (`radius-md`, `shadow-sticker-lg`), the three of a game equal in height: the number in a `primary` disc, the card's thumbnail (52×72, `outline` border), its name and first effect in the card language (two lines at most) and a pencil; empty, a dashed place with a plus and "Pick a catastrophe". The third wears the World's End label tilted over its top edge, outside the layout, so the three rows and their gaps stay the same.
- **Score breakdown:** `surface-sticker` card with rows (icon, title, explanation, signed tabular value in `numeral` 24) split by dashed `outline-soft`. Manual adjustments are marked with a pencil. A color summary of five `trait-<color>` blocks with glyph and points is read-only.
- **Dock:** floating `inverse-surface` pill, active item in `highlight` with its label; the highlight slides to the tab tapped while the label opens beside the icon. On wide windows it becomes a vertical rail on the left, below the header, with icons only (labels go to accessibility). The Score tab's dock is a rail exactly when the compendium's is, so the dock the two share never changes shape between them.
- **Round button:** 48dp sticker disc with a 22dp icon, sinking into its shadow while pressed. On a surface or panel it uses `outline`; on a dark header, a `surface-sticker` disc with `on-inverse-surface-variant` outline and shadow (back on About), or a quiet `inverse-surface` disc with the icon in `on-inverse-surface` for secondary actions (info on the compendium).
- **Update sticker:** a `surface-sticker` sticker (`radius-md`, `shadow-sticker`), the same on the compendium and on About. On top, "Version X.Y.Z is out" in `title-md` and an underlined link to the Release notes ("What's new", `body-md` in `on-surface-variant`) at the other end of a 48dp row; where the two don't fit side by side, the link goes below the title. Under them, a `primary` pill across the whole sticker downloads and installs, and says the size ("Download and install · 47 MB") when the Release gives it. In the compendium the sticker is a banner above the filters, as wide as them (`MaxWidth.content`), that scrolls away with the list; a `clear` icon alone, with no disc, 48dp to touch, hides it. On About it sits below the version and can't be hidden.
  - **Downloading:** the pill is a progress bar of the same size that takes no taps: `surface-sunk`, filled from the left in `highlight` with a straight edge, the `outline` over both and no shadow. Its text says how far it is ("Downloading… 23 of 47 MB") in `on-highlight` over the filled part and `on-surface` over the rest, cut at the edge even inside a letter.
  - **Checking:** while the app looks for the APK on the phone, or checks the one that arrived, the bar is full and says "Checking…".
  - **With no network:** the bar stays where it was and says "Waiting for the internet…".
  - **After a failure:** a line in `body-sm`, `error`, 8dp above the pill, says what happened, until the player tries again: the download failed, it came through damaged, there is no room for it, or the version doesn't run on this phone. A download the player cancels leaves no line.
  - **TalkBack** reads out as they happen, on any screen and with the sticker out of sight or hidden: the check, the download starting, the wait for the network, and the failure. The steps of the progress are only in the pill, for whoever goes to it. The pill keeps the focus while it is a bar, as a disabled button.
- **Unofficial notice:** footer in `body-sm`, `on-surface-variant`, centered and underlined, at the end of the card detail; tapping it opens About. The compendium has no footer: an info button in its header opens About. On first launch and About: a sticker with an "Unofficial" label in `highlight`, the sentence in bold and a short explanation. Never hidden behind a tap, never near the game logo.

## Wide Windows

From 840dp wide (tablets, unfolded foldables, phones on their side):

- **Compendium:** with at least 600dp of its own (alone on the screen, or beside a card on a large tablet), the header is a single row that doesn't collapse: logo and title in the left corner, info button in the right corner, search in the middle of the screen (up to 480dp), narrowing toward the end when there isn't room. The dock becomes the rail. Color discs and type segments center on the screen; the section title stays in line with the first column of cards.
- **List and card:** the list fills the screen until a card opens. Then the list and the card share the width half and half; another card replaces the open one. The list jumps to its new width and the cards to their new places; the card's pane fades in and out.
- **Narrower compendium** (beside a card on a foldable or a small tablet): the stacked layout, with the stacked header and the dock at the bottom.
- **Card beside the list:** a sheet hanging from the top of the screen, a sticker on its other sides (`outline` border, `shadow-sticker-lg`, `radius-lg` bottom corners). The info button and its space go to the search, since the card has its own way to About.
- **Status bar:** its icons stay light, as the list's dark header sits under them; a 20% black shade behind the bar keeps them readable over light card panels. On phones, the card detail picks the icon color that the design puts on its panel.

## Accessibility

- Text ≥4.5:1 against its background in both themes; borders, glyphs and focus ring ≥3:1.
- Trait color is never the only cue: glyph + name, double ring on selection, color in `contentDescription`.
- Focus: `focus-ring` of 3 with a 3 gap.
- Card tilts are static; nothing moves without user action.
