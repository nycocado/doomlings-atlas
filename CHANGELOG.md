# Changelog

Notable changes in each release of Doomlings Atlas, generated from the commit history by [git-cliff](https://git-cliff.org).

## 0.6.0 (2027-01-01)

### Features

- Recognize a card from a photo's pixels ([#461](https://github.com/nycocado/doomlings-atlas/pull/461))
- The Piles step, with each player's pile, hand and choices ([#462](https://github.com/nycocado/doomlings-atlas/pull/462))
- Train the image model with bad photos and covered cards ([#466](https://github.com/nycocado/doomlings-atlas/pull/466))
- A card opens from any screen, and the dock takes a list of tabs ([#460](https://github.com/nycocado/doomlings-atlas/pull/460))
- A card has the whole window, with its text beside it on wide ones ([#467](https://github.com/nycocado/doomlings-atlas/pull/467))

## 0.5.0 (2026-12-29)

### Features

- Scoring core and compass stars ([#285](https://github.com/nycocado/doomlings-atlas/pull/285))
- Gene Pool creatures and player colors ([#287](https://github.com/nycocado/doomlings-atlas/pull/287))
- Drop of Life bonuses and trait World's End choices ([#290](https://github.com/nycocado/doomlings-atlas/pull/290))
- Catastrophes' World's End and full Classic games ([#295](https://github.com/nycocado/doomlings-atlas/pull/295))
- Synthetic photo generator in tools/synth ([#296](https://github.com/nycocado/doomlings-atlas/pull/296))
- Render synthetic photos on any device and Blender install ([#297](https://github.com/nycocado/doomlings-atlas/pull/297))
- Label check, lint and cleanup for the synthetic photo generator ([#299](https://github.com/nycocado/doomlings-atlas/pull/299))
- Recognition test without training in tools/recognition ([#304](https://github.com/nycocado/doomlings-atlas/pull/304))
- Score tab with the Match step, player sheet and catastrophe picker ([#298](https://github.com/nycocado/doomlings-atlas/pull/298))
- Image variations and gallery sizes in the recognition test ([#310](https://github.com/nycocado/doomlings-atlas/pull/310))
- Card name reading as an identification signal ([#320](https://github.com/nycocado/doomlings-atlas/pull/320))
- Points circle and frame color as identification signals ([#322](https://github.com/nycocado/doomlings-atlas/pull/322))
- Combined identification signals against the image alone ([#334](https://github.com/nycocado/doomlings-atlas/pull/334))
- Corner detection without training and corner error tolerance ([#337](https://github.com/nycocado/doomlings-atlas/pull/337))
- Score tab shown as coming soon in release builds ([#349](https://github.com/nycocado/doomlings-atlas/pull/349))
- One template for the pages agents make ([#350](https://github.com/nycocado/doomlings-atlas/pull/350))
- Search by name first, in every language and off the main thread ([#395](https://github.com/nycocado/doomlings-atlas/pull/395))
- Players around a table, and a game that says when it isn't saved ([#399](https://github.com/nycocado/doomlings-atlas/pull/399))
- Update with its size, progress and failures, and one owner for its download ([#398](https://github.com/nycocado/doomlings-atlas/pull/398))
- Look through cards the same way in the compendium and the catastrophe picker ([#403](https://github.com/nycocado/doomlings-atlas/pull/403))
- Recognition measured again on the corrected photos ([#352](https://github.com/nycocado/doomlings-atlas/pull/352))
- Trained corner detector and the way from photo to card ([#410](https://github.com/nycocado/doomlings-atlas/pull/410))
- Trained card recognition, measured on sets it never saw ([#413](https://github.com/nycocado/doomlings-atlas/pull/413))
- Lists in facts, webp images, the index on top and pages by hand in the pages tool ([#418](https://github.com/nycocado/doomlings-atlas/pull/418))
- Recognition models converted to LiteRT, measured on the computer and a phone ([#422](https://github.com/nycocado/doomlings-atlas/pull/422))
- One folder for everything the recognition tools write ([#433](https://github.com/nycocado/doomlings-atlas/pull/433))
- Recognition tools on Windows and macOS ([#434](https://github.com/nycocado/doomlings-atlas/pull/434))
- The Score tab uses the whole width of tablets and phones on their side ([#440](https://github.com/nycocado/doomlings-atlas/pull/440))
- Change a player's seat, and notes that stay beside their titles ([#445](https://github.com/nycocado/doomlings-atlas/pull/445))
- Cards end without the unofficial link, and the info button always shows ([#446](https://github.com/nycocado/doomlings-atlas/pull/446))
- The list fades from how it was as a card opens or closes beside it ([#448](https://github.com/nycocado/doomlings-atlas/pull/448))

### Fixes

- Cards, light and decks of the synthetic photos ([#351](https://github.com/nycocado/doomlings-atlas/pull/351))
- Update crashes and Android's backup ([#386](https://github.com/nycocado/doomlings-atlas/pull/386))
- Card data that differs from the printed cards ([#390](https://github.com/nycocado/doomlings-atlas/pull/390))
- First notice, header, taps after back and Android 8 keyboard ([#389](https://github.com/nycocado/doomlings-atlas/pull/389))
- A Viral without a color says so, and tests for decided scoring rules ([#394](https://github.com/nycocado/doomlings-atlas/pull/394))
- Header open over short lists, and the list's place kept ([#397](https://github.com/nycocado/doomlings-atlas/pull/397))
- Clearer interface texts, and a search that says where it looked ([#401](https://github.com/nycocado/doomlings-atlas/pull/401))
- One owner for the back stack, so a leaving screen no longer acts on taps ([#402](https://github.com/nycocado/doomlings-atlas/pull/402))
- Status bar icons that always read, and licenses that keep their place ([#404](https://github.com/nycocado/doomlings-atlas/pull/404))
- Phones in other languages get whole English, and back shows its preview ([#406](https://github.com/nycocado/doomlings-atlas/pull/406))
- Controls clear of Android's bars on every side, and a rail that holds its icons ([#407](https://github.com/nycocado/doomlings-atlas/pull/407))
- Large text and narrow windows keep names, labels and buttons whole ([#411](https://github.com/nycocado/doomlings-atlas/pull/411))
- A focus ring that always shows, and TalkBack that says what opens and in which language ([#412](https://github.com/nycocado/doomlings-atlas/pull/412))
- A path that isn't UTF-8 no longer stops a recognition script ([#438](https://github.com/nycocado/doomlings-atlas/pull/438))
- Small things left by the review, in text, focus and quick taps ([#421](https://github.com/nycocado/doomlings-atlas/pull/421))
- Closed screens finish their move, and the one below takes the taps ([#429](https://github.com/nycocado/doomlings-atlas/pull/429))
- The row of kinds slides whole, and fades that grow with what is hidden ([#437](https://github.com/nycocado/doomlings-atlas/pull/437))
- TalkBack reads every player and catastrophe of the Match step ([#444](https://github.com/nycocado/doomlings-atlas/pull/444))
- Back closes the keyboard before a sheet, and then the sheet at once ([#449](https://github.com/nycocado/doomlings-atlas/pull/449))

### Refactoring

- One owner of the game in progress and of the card data ([#393](https://github.com/nycocado/doomlings-atlas/pull/393))

### Documentation

- A PR per ticket, specs without a ticket limit ([#266](https://github.com/nycocado/doomlings-atlas/pull/266))
- PR body from the repo's template ([#286](https://github.com/nycocado/doomlings-atlas/pull/286))
- Card scanner steps in the roadmap ([#303](https://github.com/nycocado/doomlings-atlas/pull/303))
- Navigation skills from Google, others up to date ([#330](https://github.com/nycocado/doomlings-atlas/pull/330))
- Bug review of every PR and of the fixes made after it ([#329](https://github.com/nycocado/doomlings-atlas/pull/329))
- Own implement skill and copied skills instead of the plugin ([#331](https://github.com/nycocado/doomlings-atlas/pull/331))
- Architecture before the tickets and mockups before the UI ([#333](https://github.com/nycocado/doomlings-atlas/pull/333))
- Scanner release before tests on real cards ([#340](https://github.com/nycocado/doomlings-atlas/pull/340))
- ADR 0015 on scanner photos sent by players ([#343](https://github.com/nycocado/doomlings-atlas/pull/343))
- Docs that match the app, the cards and the repository ([#392](https://github.com/nycocado/doomlings-atlas/pull/392))
- ADR 0017 on card recognition with trained models ([#416](https://github.com/nycocado/doomlings-atlas/pull/416))

### Tooling

- Bump actions/setup-java from 6.2.0 to 6.3.0 in the actions group ([#263](https://github.com/nycocado/doomlings-atlas/pull/263))
- Bump the gradle group with 6 updates ([#264](https://github.com/nycocado/doomlings-atlas/pull/264))
- Bump actions/dependency-review-action from 5.0.0 to 5.0.1 in the actions group ([#288](https://github.com/nycocado/doomlings-atlas/pull/288))
- Bump the gradle group with 6 updates ([#289](https://github.com/nycocado/doomlings-atlas/pull/289))
- Bump transformers from 5.24.1 to 5.25.0 in /tools/recognition ([#316](https://github.com/nycocado/doomlings-atlas/pull/316))
- Bump the actions group across 1 directory with 4 updates ([#314](https://github.com/nycocado/doomlings-atlas/pull/314))
- Bump the gradle group across 1 directory with 8 updates ([#315](https://github.com/nycocado/doomlings-atlas/pull/315))
- Release notes kept out of the signed build's checkout ([#385](https://github.com/nycocado/doomlings-atlas/pull/385))
- Untagged releases caught, readable crashes, lint on release code ([#387](https://github.com/nycocado/doomlings-atlas/pull/387))
- Tests and review lines for the bugs that keep coming back ([#391](https://github.com/nycocado/doomlings-atlas/pull/391))
- The changelog and the dependency graph are made without write access ([#417](https://github.com/nycocado/doomlings-atlas/pull/417))
- Recognition tests on card data changes, converted models in the roadmap ([#427](https://github.com/nycocado/doomlings-atlas/pull/427))
- The pages tool in Python, on Linux, macOS and Windows ([#423](https://github.com/nycocado/doomlings-atlas/pull/423))
- Agents of our own, fewer waits and lighter reviews ([#431](https://github.com/nycocado/doomlings-atlas/pull/431))
- Fix what Android Studio's analysis of the whole project found ([#450](https://github.com/nycocado/doomlings-atlas/pull/450))
- A stale workflow name and an unquoted agent description ([#451](https://github.com/nycocado/doomlings-atlas/pull/451))

## 0.4.1 (2026-11-20)

### Fixes

- Balanced quotes in four flavors ([#260](https://github.com/nycocado/doomlings-atlas/pull/260))
- Release PR merge found when GitHub links it late ([#261](https://github.com/nycocado/doomlings-atlas/pull/261))

## 0.4.0 (2026-11-19)

### Features

- Small type marked inside the effect ([#247](https://github.com/nycocado/doomlings-atlas/pull/247))
- Subspecies symbol on its pill ([#252](https://github.com/nycocado/doomlings-atlas/pull/252))
- Color filter shows traits with every marked color ([#254](https://github.com/nycocado/doomlings-atlas/pull/254))
- Merchants' flavor, transcribed and translated ([#255](https://github.com/nycocado/doomlings-atlas/pull/255))
- Treasures' story, transcribed and translated ([#257](https://github.com/nycocado/doomlings-atlas/pull/257))

### Fixes

- World's End of Hollow Bones as its own effect ([#246](https://github.com/nycocado/doomlings-atlas/pull/246))
- Line breaks where the printed card breaks ([#248](https://github.com/nycocado/doomlings-atlas/pull/248))
- Card text as printed: icons, case and words ([#253](https://github.com/nycocado/doomlings-atlas/pull/253))

### Tooling

- Bump the actions group with 2 updates ([#242](https://github.com/nycocado/doomlings-atlas/pull/242))
- Bump the gradle group with 2 updates ([#243](https://github.com/nycocado/doomlings-atlas/pull/243))

## 0.3.0 (2026-11-08)

### Features

- Every set in the compendium ([#230](https://github.com/nycocado/doomlings-atlas/pull/230))

### Fixes

- Dependency review only after the PR's graph is indexed ([#224](https://github.com/nycocado/doomlings-atlas/pull/224))
- One line break where card text has a blank line ([#234](https://github.com/nycocado/doomlings-atlas/pull/234))

### Documentation

- Equal screenshot widths in the README table ([#229](https://github.com/nycocado/doomlings-atlas/pull/229))
- Release environment without required reviewers ([#236](https://github.com/nycocado/doomlings-atlas/pull/236))
- README, ROADMAP and notes up to date for v0.3.0 ([#238](https://github.com/nycocado/doomlings-atlas/pull/238))

### Tooling

- Release APK attestation, zizmor on every PR, dependency review for forks ([#221](https://github.com/nycocado/doomlings-atlas/pull/221))
- Bump the actions group with 3 updates ([#226](https://github.com/nycocado/doomlings-atlas/pull/226))
- Bump the gradle group with 3 updates ([#227](https://github.com/nycocado/doomlings-atlas/pull/227))

## 0.2.0 (2026-11-01)

### Features

- Card text translation ([#121](https://github.com/nycocado/doomlings-atlas/pull/121))
- Interface in spanish ([#126](https://github.com/nycocado/doomlings-atlas/pull/126))
- Special set card translations ([#130](https://github.com/nycocado/doomlings-atlas/pull/130))
- Castle-glass set card translations ([#131](https://github.com/nycocado/doomlings-atlas/pull/131))
- Nightflower-island set card translations ([#132](https://github.com/nycocado/doomlings-atlas/pull/132))
- Shadow-puppets set card translations ([#133](https://github.com/nycocado/doomlings-atlas/pull/133))
- Mokoko-village set card translations ([#134](https://github.com/nycocado/doomlings-atlas/pull/134))
- Legends-of-enderas set card translations ([#135](https://github.com/nycocado/doomlings-atlas/pull/135))
- Upgrade set card translations ([#136](https://github.com/nycocado/doomlings-atlas/pull/136))
- Imaginary-ends set card translations ([#137](https://github.com/nycocado/doomlings-atlas/pull/137))
- Overlush set card translations ([#138](https://github.com/nycocado/doomlings-atlas/pull/138))
- The birth of life card translations ([#140](https://github.com/nycocado/doomlings-atlas/pull/140))
- Card groups: cards that share a name stack and open in place ([#143](https://github.com/nycocado/doomlings-atlas/pull/143))
- Card names cited in card text open that card ([#156](https://github.com/nycocado/doomlings-atlas/pull/156))
- Compendium search tolerates typos ([#166](https://github.com/nycocado/doomlings-atlas/pull/166))
- Card data in effects, with Gene Pool and Value as numbers ([#167](https://github.com/nycocado/doomlings-atlas/pull/167))
- Card translations in effects ([#188](https://github.com/nycocado/doomlings-atlas/pull/188))
- Creature symbols and the missing tag banners ([#189](https://github.com/nycocado/doomlings-atlas/pull/189))
- Card detail shows each effect as its own block ([#190](https://github.com/nycocado/doomlings-atlas/pull/190))
- Ink marks in effect text ([#197](https://github.com/nycocado/doomlings-atlas/pull/197))
- Ink in the card data and translations ([#200](https://github.com/nycocado/doomlings-atlas/pull/200))
- Card detail draws ink ([#199](https://github.com/nycocado/doomlings-atlas/pull/199))
- Catastrophe World's End and Pocket Objective in yellow ([#198](https://github.com/nycocado/doomlings-atlas/pull/198))
- Age of Wonder and The Birth of Life in their printed colors ([#202](https://github.com/nycocado/doomlings-atlas/pull/202))
- Shared reads the latest Release into an update or none ([#215](https://github.com/nycocado/doomlings-atlas/pull/215))
- Update check on cold start, with a banner and About ([#216](https://github.com/nycocado/doomlings-atlas/pull/216))
- Cited card names in their ink with an arrow ([#218](https://github.com/nycocado/doomlings-atlas/pull/218))
- Download and install an update from its Release ([#219](https://github.com/nycocado/doomlings-atlas/pull/219))

### Fixes

- Layout switch without the two-frame flash ([#46](https://github.com/nycocado/doomlings-atlas/pull/46))
- Card pane slides out with the card beside the list ([#48](https://github.com/nycocado/doomlings-atlas/pull/48))
- List grows as the card beside it closes ([#49](https://github.com/nycocado/doomlings-atlas/pull/49))
- Main guard reads the branch where the command runs ([#51](https://github.com/nycocado/doomlings-atlas/pull/51))
- Compendium labels whole at 200% font scale ([#81](https://github.com/nycocado/doomlings-atlas/pull/81))
- Header follows the list after leaving the rail layout ([#82](https://github.com/nycocado/doomlings-atlas/pull/82))
- Search field no longer takes focus on its own in a wide window ([#85](https://github.com/nycocado/doomlings-atlas/pull/85))
- Gene pool images in webp like the other cards ([#154](https://github.com/nycocado/doomlings-atlas/pull/154))
- Card images off the standard size ([#158](https://github.com/nycocado/doomlings-atlas/pull/158))
- Card text errors from the source data ([#160](https://github.com/nycocado/doomlings-atlas/pull/160))
- Tapping back quickly crashes the app ([#169](https://github.com/nycocado/doomlings-atlas/pull/169))
- Search test expects a token's text to stay unmatched ([#174](https://github.com/nycocado/doomlings-atlas/pull/174))
- Number search, translation tokens and docs from the shared review ([#186](https://github.com/nycocado/doomlings-atlas/pull/186))
- Status bar, card language, search field and About from the app review ([#184](https://github.com/nycocado/doomlings-atlas/pull/184))

### Refactoring

- Header collapse outside the lookahead scope ([#44](https://github.com/nycocado/doomlings-atlas/pull/44))
- Compendium header and filters in their own files ([#45](https://github.com/nycocado/doomlings-atlas/pull/45))
- Side by side decided once, from the pane directive ([#47](https://github.com/nycocado/doomlings-atlas/pull/47))
- Card pane and list-detail layout, each in one module ([#65](https://github.com/nycocado/doomlings-atlas/pull/65))
- Header collapse in one module ([#74](https://github.com/nycocado/doomlings-atlas/pull/74))
- Layout changes in wide windows happen at once ([#87](https://github.com/nycocado/doomlings-atlas/pull/87))
- Comments only for what the code can't say ([#119](https://github.com/nycocado/doomlings-atlas/pull/119))
- Android studio inspection cleanup ([#120](https://github.com/nycocado/doomlings-atlas/pull/120))
- About's license list apart from reading assets ([#127](https://github.com/nycocado/doomlings-atlas/pull/127))
- Card face decided in shared ([#129](https://github.com/nycocado/doomlings-atlas/pull/129))
- Card library in shared for decoding and lookup by id ([#139](https://github.com/nycocado/doomlings-atlas/pull/139))
- Card data and translations in one file per set ([#144](https://github.com/nycocado/doomlings-atlas/pull/144))
- Card face resolved per card language ([#176](https://github.com/nycocado/doomlings-atlas/pull/176))
- Card names resolved in one place ([#175](https://github.com/nycocado/doomlings-atlas/pull/175))
- Card face hands over the card detail's blocks ([#178](https://github.com/nycocado/doomlings-atlas/pull/178))
- Compendium grid cells built in shared ([#177](https://github.com/nycocado/doomlings-atlas/pull/177))
- Card detail split and one round button ([#183](https://github.com/nycocado/doomlings-atlas/pull/183))
- Card kind lives in the card model ([#185](https://github.com/nycocado/doomlings-atlas/pull/185))
- Ink review follow-ups ([#201](https://github.com/nycocado/doomlings-atlas/pull/201))

### Documentation

- Header screenshot and update check in phase 2 ([#42](https://github.com/nycocado/doomlings-atlas/pull/42))
- Going public in phase 2 ([#43](https://github.com/nycocado/doomlings-atlas/pull/43))
- Agent rules for working with the maintainer ([#50](https://github.com/nycocado/doomlings-atlas/pull/50))
- Agent workflow, specs and documentation map ([#52](https://github.com/nycocado/doomlings-atlas/pull/52))
- Lean tickets in place of long specs ([#84](https://github.com/nycocado/doomlings-atlas/pull/84))
- Phase 2 plan: card language terms and Going Public order ([#117](https://github.com/nycocado/doomlings-atlas/pull/117))
- Card translation guidance for agents ([#125](https://github.com/nycocado/doomlings-atlas/pull/125))
- Glossary variant and style in contributing ([#128](https://github.com/nycocado/doomlings-atlas/pull/128))
- Every set phase before scoring ([#152](https://github.com/nycocado/doomlings-atlas/pull/152))
- Expansion rulesheets and glossary for their card types ([#155](https://github.com/nycocado/doomlings-atlas/pull/155))
- ADR 0012: update check amends offline without backend ([#203](https://github.com/nycocado/doomlings-atlas/pull/203))
- Security policy, no code of conduct ([#213](https://github.com/nycocado/doomlings-atlas/pull/213))
- README for players, with banner, screenshots and download ([#214](https://github.com/nycocado/doomlings-atlas/pull/214))
- Repository settings now that it is public ([#220](https://github.com/nycocado/doomlings-atlas/pull/220))

### Tooling

- Subagents on sonnet and their worktrees ignored ([#64](https://github.com/nycocado/doomlings-atlas/pull/64))
- Unit and data tests for card data and the compendium filter ([#66](https://github.com/nycocado/doomlings-atlas/pull/66))
- Ui and integration tests on robolectric ([#78](https://github.com/nycocado/doomlings-atlas/pull/78))
- Agent workflow fixes from the first pilots ([#80](https://github.com/nycocado/doomlings-atlas/pull/80))
- Codegraph index per worktree ([#123](https://github.com/nycocado/doomlings-atlas/pull/123))
- Integrity checks for the per-set card data and translations ([#153](https://github.com/nycocado/doomlings-atlas/pull/153))
- CI builds the release APK and reviews dependencies, workflows pass zizmor ([#204](https://github.com/nycocado/doomlings-atlas/pull/204))
- A vX.Y.Z tag builds the signed APK and opens a draft Release ([#207](https://github.com/nycocado/doomlings-atlas/pull/207))
- Release PR that tags the release when merged ([#209](https://github.com/nycocado/doomlings-atlas/pull/209))
- Conventional commits, with a breaking change bumping the major ([#212](https://github.com/nycocado/doomlings-atlas/pull/212))

## 0.1.0 (2026-10-21)

### Features

- Card data model ([#8](https://github.com/nycocado/doomlings-atlas/pull/8))
- Package only enabled sets into the apk ([#9](https://github.com/nycocado/doomlings-atlas/pull/9))
- Atlas theme foundation ([#10](https://github.com/nycocado/doomlings-atlas/pull/10))
- Compendium filter by kind, color and search ([#12](https://github.com/nycocado/doomlings-atlas/pull/12))
- Compendium state with hilt ([#14](https://github.com/nycocado/doomlings-atlas/pull/14))
- Compendium screen ([#16](https://github.com/nycocado/doomlings-atlas/pull/16))
- Focus ring for keyboard and switch navigation ([#17](https://github.com/nycocado/doomlings-atlas/pull/17))
- Card detail ([#18](https://github.com/nycocado/doomlings-atlas/pull/18))
- Unofficial notice on first launch and about screen ([#21](https://github.com/nycocado/doomlings-atlas/pull/21))
- Card symbols in the detail pills ([#22](https://github.com/nycocado/doomlings-atlas/pull/22))
- About button in the header and text sizes from the type scale ([#25](https://github.com/nycocado/doomlings-atlas/pull/25))
- Portuguese interface and translation glossary ([#27](https://github.com/nycocado/doomlings-atlas/pull/27))
- Tablet and foldable layout ([#28](https://github.com/nycocado/doomlings-atlas/pull/28))
- Release build signing and card types in the apk ([#38](https://github.com/nycocado/doomlings-atlas/pull/38))

### Fixes

- Seam between stickers and their shadows ([#24](https://github.com/nycocado/doomlings-atlas/pull/24))
- Header buttons and status bar contrast on dark headers ([#26](https://github.com/nycocado/doomlings-atlas/pull/26))
- Card move animation and clipping in the compendium ([#29](https://github.com/nycocado/doomlings-atlas/pull/29))
- Window background in the dark theme ([#30](https://github.com/nycocado/doomlings-atlas/pull/30))
- Text containers growing with the font size ([#31](https://github.com/nycocado/doomlings-atlas/pull/31))
- Compendium filter and missing card after process restore ([#32](https://github.com/nycocado/doomlings-atlas/pull/32))
- Header collapse and about button animations ([#35](https://github.com/nycocado/doomlings-atlas/pull/35))
- Back button above a dragged card ([#37](https://github.com/nycocado/doomlings-atlas/pull/37))
- Accessibility of touch targets, headings and choices ([#40](https://github.com/nycocado/doomlings-atlas/pull/40))

### Media

- Card images and data
- Playmats from the tabletop simulator mod
- App icon without the sunset band ([#19](https://github.com/nycocado/doomlings-atlas/pull/19))

### Refactoring

- Ready-made apis over hand-written code ([#13](https://github.com/nycocado/doomlings-atlas/pull/13))
- Remove hardcoded couplings and duplicates ([#23](https://github.com/nycocado/doomlings-atlas/pull/23))
- Rail and theme names in the app ([#36](https://github.com/nycocado/doomlings-atlas/pull/36))

### Documentation

- Readme with unofficial notice and licensing
- Agent guidelines with asset licensing and commit conventions
- Contributing guidelines, agents file narrowed to agent-only rules
- Contributing ways to help, licensing, issue and pr guides
- Roadmap, architecture decision records and adr guidelines
- Classic edition and card sources, acknowledgements
- Scoring rules in card data, supersedes adr 0003
- Official classic rules and summary
- Design system and development workflow ([#1](https://github.com/nycocado/doomlings-atlas/pull/1))
- Review fixes: adr amendment, set terminology, planned release ([#6](https://github.com/nycocado/doomlings-atlas/pull/6))
- Translation before manual scoring in the roadmap ([#11](https://github.com/nycocado/doomlings-atlas/pull/11))
- Phase 1 leftovers in not planned yet ([#34](https://github.com/nycocado/doomlings-atlas/pull/34))

### Tooling

- Gpl-3.0 license
- Kmp project scaffold and ci ([#2](https://github.com/nycocado/doomlings-atlas/pull/2))
- Gradle wrapper 9.8.1 ([#3](https://github.com/nycocado/doomlings-atlas/pull/3))
- Dependabot coverage for ktlint and gradle alerts ([#4](https://github.com/nycocado/doomlings-atlas/pull/4))
- Drop android studio template leftovers ([#5](https://github.com/nycocado/doomlings-atlas/pull/5))
- Gitattributes and editorconfig for line endings and whitespace ([#7](https://github.com/nycocado/doomlings-atlas/pull/7))
- Inspection fixes ([#15](https://github.com/nycocado/doomlings-atlas/pull/15))
- Drop unused points medals and dark symbol variants ([#20](https://github.com/nycocado/doomlings-atlas/pull/20))
- Screenshot tests in ci ([#33](https://github.com/nycocado/doomlings-atlas/pull/33))
- Changelog generation with git-cliff ([#39](https://github.com/nycocado/doomlings-atlas/pull/39))

