# Glossary

The words this project uses for its concepts, in code, docs, issues and chat. Game terms follow [docs/rules](docs/rules/README.md), which follows the official rulesheet; when they disagree, the rulesheet wins. How each word is translated is in [docs/glossary](docs/glossary), one file per language.

## The Game

- **Trait**: the cards players play into their trait pile. Each has a face value and a color, or none.
- **Color**: blue, green, purple or red. A trait with two colors counts as both. _Avoid_: suit.
- **Colorless**: a trait with no color (gray border). It doesn't count for color effects; in the compendium filter it is a choice of its own.
- **Dominant**: a trait with a gold border and star. Once played it can't leave its pile, and each player plays only 2 ([one exception](docs/rules/classic.md#dominant-traits)).
- **Face value**: the number printed at the bottom of a trait. Bonuses are counted apart from it. _Avoid_: points (for the printed number), score.
- **Compass star**: a trait whose value "is equal to" something in the game; it has no fixed face value (`points: null` in the data).
- **Effect**: a section of the text at the bottom of a card. A card has one or more, each with an optional **kind** (when it applies, or a label such as Rush); words printed in small type are marked inside its text. A trait without any is **effectless**.
- **Token**: an inline icon in an effect's text, written in braces (`{action}`).
- **Ink**: the color an effect's text is printed in: a trait color, colorless, rainbow, yellow or wonder (the orange-to-blue gradient of Age of Wonder). A span gets it from **ink marks** in brackets (`[red]red[/red]`); a whole effect gets it from its kind (a Catastrophe's World's End and a Trinket's Pocket Objective are yellow), and a span's ink wins over its effect's.
- **Value**: a Trinket's points, kept apart from its effects.
- **Citation**: a card name printed in another card's effect. It stays as printed in every translation (#91), and in the card detail it opens that card; a name its variants share opens the first of them.
- **Action**, **Play When**, **World's End**, **Drop of Life**: the icons that say when a trait's effect applies ([docs/rules/classic.md](docs/rules/classic.md#icons)).
- **Age**: the card flipped at the start of each round; its effect lasts that round.
- **Catastrophe**: a card of the age deck that ends an era and changes every Gene Pool; the third one ends the game. Its **World's End** effect counts only then.
- **The Birth of Life**: the card that starts the game, on top of the age deck.
- **Era**: the rounds up to and including a catastrophe. A game has 3.
- **Gene Pool**: each player's card setting their hand size, between 1 and 8.
- **Trait pile**: the traits a player has played, face up in front of them. _Avoid_: board, tableau.
- **Hand**: the traits a player holds.
- **Stabilize**: drawing or discarding at the end of a turn until the hand matches the Gene Pool.
- **Score**: a player's final total: face values plus bonuses, World's End effects and the manual adjustment ([docs/rules/classic.md](docs/rules/classic.md#scoring)).

## Scoring

- **Finished game**: the final state of a game the app scores, `FinishedGame` in `shared`: 2 to 6 players and the 3 catastrophes in order, after the table resolved every World's End that moves cards.
- **Saved game** (game in progress): the one game being entered in the app, `SavedGame` in `shared`: its players in the order they sit, clockwise, the catastrophes picked so far and the step it was left on, kept in a file until another game replaces it. Unlike a finished game, it can be incomplete. A player in it has an id, never used again in the same game.
- **Entered game**: the saved game with its cards in place of their ids, `EnteredGame` in `shared`: each player's cards, what they are asked and what is missing, and the finished game once it is complete. A card it no longer finds in the data counts as not there.
- **Seat**: a player's place around the table, their place in the saved game's list: the next one is to their left. The last and the first are side by side.
- **Player**: one player of a finished game, `Player`: a name, a trait pile, a hand, a Gene Pool size (1 to 8, or none while not given), a manual adjustment and their choices.
- **Scoring rule**: a card's `scoring` entry in the card data, a call to a named Kotlin function (`fn`) with its parameters ([ADR 0005](docs/adr/0005-scoring-rules-in-card-data.md)), `ScoringRule` in code (`WorldsEndRule` on a catastrophe). A card without one scores its face value. Each rule declares its **needs** (`PlayerInput`): what it reads from a player beyond the trait piles, the hand or the Gene Pool size. It also declares the choice its card asks for, if any.
- **Counted**: what a scoring rule counted, its number and what of (2 Kidneys, the Gene Pool size), kept as data so the app writes it in the interface language.
- **Breakdown**: where each point of a score comes from: the World's End of the catastrophe the game ends on, with what it counted, the face values (one total with the number of traits, a compass star 0), each scoring rule's value by card with what it counted, the rules of other players' cards that score on this player (Viral), and the manual adjustment. It sums to the score.
- **Choices**: what a player answered to the cards that ask at World's End for something that changes the score without moving cards, `choices` on a player, by the id of the card that asks: the color for Sentience and for Viral, Faith's change of one color to another, the catastrophe Prepper chose to end on, whether Denial ignored the 3rd catastrophe, and the trait drawn for Deus Ex Machina. One whose card isn't in the player's pile, or isn't the catastrophe that ends the game, is ignored.
- **Question**: a choice a card in play asks of a player, `Question` in code, with its **shape** (`ChoiceShape`): a color, a color change, a catastrophe of the game, a trait, yes or no, or a count ([ADR 0018](docs/adr/0018-choices-by-shape-keyed-by-the-card.md)). It is **missing** until answered, except Faith's change and Denial, where no answer means no; so is a Gene Pool size a card needs, but never a hand. While its answer is missing, a card's rule counts nothing and its face value still does, and a Prepper leaves the game on the 3rd catastrophe.
- **Manual adjustment**: a signed number added to a player's score, for cards missing from the data and house rules.
- **Ranking**: the players by score, tied players together. The table breaks a tie its own way (a drawn trait, a coin toss) and the app takes only the order it chose among the tied players (`tieOrder`), adding no points; without it, the tie stays.
- **Scored sets**: the sets whose scoring is done (`scoredSets`), the only sets a game's cards come from. Today, Classic.
- **Score tab**: the dock's tab for scoring a game. It starts a game or sums up the one in progress, and opens its three steps.
- **Match step**: the first step of entering a game: its players and its 3 catastrophes. _Avoid_: match, for the game itself.
- **Piles step**: the second step: each player's trait pile, the hand, Gene Pool size and choices their cards ask for, and their manual adjustment.
- **Missing answer**: a question on the Piles step that a card asks and the player hasn't answered. The score so far counts without it, and nobody is stopped from going on.
- **Trait picker**: the card browser over the scored sets' traits, where a player's pile or hand is built, or the trait they drew is picked. The **catastrophe picker** is the one the Match step's slots open.
- **Card's sheet**: what a card does, in a sheet over the step or the picker it was opened from (`CardSheet` in code), with the one thing to do with it there. _Avoid_: card detail, which is the compendium's screen of one card.
- **Result step**: the last step: the ranking and each player's breakdown.
- **Player token**: the round picture of a player, with the creature of their Gene Pool card and their name below. _Avoid_: token alone, which is the icon in an effect's text.

## Expansion Card Types

Each is explained by the rulesheet of its set, in [`assets/doomlings/rules`](assets/doomlings/rules), and summarized in the set's file in [docs/rules](docs/rules/README.md).

- **Meaning of Life**: a hidden objective card of Upgrade ("SIGN" on almost every card, MoL in the rulesheet): each player keeps one secretly, and its bonus counts at the end of the game if they met it. [Rulesheet](assets/doomlings/rules/upgrade.pdf) ([text](assets/doomlings/rules/upgrade.md)).
- **Treasure**: a hidden one-use card of Legends of Enderas, held apart from the hand. Each effect says when it can be used. [Rulesheet](assets/doomlings/rules/legends-of-enderas.pdf) ([text](assets/doomlings/rules/legends-of-enderas.md)).
- **Merchant**: one of the four merchants of Imaginary Ends (several copies each), which work like ages and interact with trinkets. [Rulesheet](assets/doomlings/rules/imaginary-ends.pdf) ([text](assets/doomlings/rules/imaginary-ends.md)).
- **Trinket**: a card of Imaginary Ends with an objective and a power that works while it is face up; meeting the objective keeps its points for World's End. [Rulesheet](assets/doomlings/rules/imaginary-ends.pdf) ([text](assets/doomlings/rules/imaginary-ends.md)).

## Card Data

- **Set**: the product a card comes from (Classic, Overlush…), the `set` field and folder in `assets/doomlings`. _Avoid_: edition, for this.
- **Edition**: only the printing of the base game. The app targets Classic (2nd edition).
- **Card type**: the `type` field of a card in `cards.json` (`trait`, `age`, `catastrophe`, `birth-of-life`, `gene-pool` and others); one Kotlin class each in `Card.kt`.
- **Enabled sets** and **enabled types**: the sets and types packaged into the app (`atlas.enabledSets` and `atlas.enabledTypes` in `gradle.properties`). Today, every set and every type.
- **Card kind**: a segment of the compendium (Traits, Ages, Catastrophes, Gene Pools, Meanings of Life, Treasures, Trinkets, Merchants), `CardKind` in code. Every card type has one; The Birth of Life is in Ages.
- **Card library**: the decoded cards of the enabled sets, `CardLibrary` in `shared`. A lookup by id finds the card, misses it (the data no longer has it) or is still loading.
- **Printed text**: a card's name and text as printed on it, in English.
- **Translation**: a card's name and text in another language, written by the project and unofficial, in one regional variant per language, declared in its glossary (pt-BR, es-419). A card may have none in a given language. _Avoid_: localization, for card text.

## The Scanner

- **Scanner**: the dock's tab that finds a card with the camera or in a photo ([ADR 0017](docs/adr/0017-card-recognition-by-image-with-trained-models.md)). _Avoid_: camera search, for the tab.
- **Main card**: the card a photo is of, the one the scanner looks for, whatever others show beside it.
- **Pointing**: looking for a card in one image of the camera after another, with nothing to tap, as opposed to a single photo.
- **Detector**: the model that finds the corners of the main card. It looks twice: at a **view** of the whole photo, then at one of the card alone, closer.
- **Corners**: the 4 corners of the main card in the photo, clockwise. They make no card when the shape they draw is crossed, bent inwards, the wrong way around, or too thin, too square or too crooked for a card seen in perspective.
- **Straightened card**: the main card as if seen from the front, cut out of the photo by its corners.
- **Way up**: which short side of the straightened card is on top. The photo doesn't tell, so both are compared and the better one stays.
- **Image model**: the model that turns a picture of a card into its **embedding**, a list of numbers that is alike for pictures of the same card.
- **Card image**: the picture of a card that ships with the app. Their embeddings are made on a computer and come in one file, `CardEmbeddings` in `shared`.
- **Similarity**: how alike the embeddings of the straightened card and of a card image are, from -1 to 1. _Avoid_: score, certainty.
- **Margin**: how far the first card's similarity has to be ahead of the second's for the app to be sure of it.
- **Similarity floor**: the similarity under which the app is never sure of the first card, however far ahead it is.
- **Recognized**: what a card is when the answer to an image is **this card**, `Recognition` in code. The other two answers are the 5 **likely cards**, among which a card isn't recognized, and **no card**, when the photo has no corners or theirs isn't the shape of a card.
- **Agreement**: two images in a row that recognize the same card while pointing, which opens it, `ImageAgreement` in code.
- **Held back**: what the last card opened is while pointing, so that it doesn't open again by itself: until it has gone 2 seconds, and at least three images, without being recognized.

## The App

- **Compendium**: the screen listing the cards, with search and filters.
- **Card browser**: the part of a screen where the player looks through cards, `CardBrowser` in code: the search, the grid with its card groups, the place in it and what it says when nothing is found. The compendium is one over every card. _Avoid_: card list, card grid, for the whole of it.
- **Card language**: the language card text is shown in: the printed text or one translation. The search reads every language, and puts the cards found only in another one last ([ADR 0016](docs/adr/0016-search-in-every-translation.md)). Chosen apart from the interface language, and the device's language until the player picks one ([ADR 0008](docs/adr/0008-card-language-defaults-to-the-device.md); [ADR 0007](docs/adr/0007-card-language-apart-from-interface.md)).
- **Language selector**: the control in the card detail that switches the card language among the languages the card has.
- **Card detail**: the screen of one card. Opened from the compendium on a wide window, it goes **beside the list**, in the **card pane**; opened from any other screen, it has the whole window.
- **Card group**: the cards of a kind that share a name, from any set; the compendium shows it as a **stack** that opens in place into a collapse cell followed by its variants. A name no other card shares stays a single card. Grouping comes after the filter, so a group holds only what the filter leaves.
- **Variant**: a card of a card group. Variants of a name count as the same card name, a Kidney as a Kidney from any set, and may differ in color, subspecies or class, not only in art and flavor.
- **Header**: the dark top of a screen, with the title, the sunset band and, on some, a search or the steps of a game. It **collapses** as the content scrolls, leaving only the search or the steps, and **expands** back at the top, or by itself over content that fits under it. _Avoid_: fold, for this.
- **Title header**: the header of the screens with a title other than the compendium (the Score tab, a game's steps, the pickers, About), `TitleHeader` in code: the title, a back button where there is one, what the screen keeps below them, such as the steps, and the sunset band.
- **Fold**: only the hinge of a foldable device.
- **Frame**: what holds a screen with a dark header together, `ScreenFrame` in code: the header, the content and, on the tabs, the dock, all clear of Android's bars.
- **Dock**: the app's floating bar; in the rail layout it becomes the **rail**. _Avoid_: navigation bar, tab bar.
- **Rail layout**: the compendium when it is 600dp wide or more, by its own width, not the window's: the header in one row, which doesn't collapse, and the dock as the rail beside the list.
- **Stacked layout**: the compendium when narrower: the header stacked, title above the search, and the dock as a bar below the list. _Avoid_: phone layout, for this.
- **Navigation bar**: Android's system bar at the bottom of the screen, or at a side on a phone on its side with three-button navigation, never the app's.
- **List-detail layout**: what the window and the open card decide together: list and card side by side or not, whether a card sits beside the list, and what follows (the compendium centered, who sets the status bar icons, the scene's panes and animation). Decided once; the screens read it.
- **Wide window**: 840dp wide or more (tablets, unfolded foldables, phones on their side), where the list and a card can share the screen.
- **Sticker**: the look of every control and card: thick outline, hard shadow, rounded corners ([docs/design.md](docs/design.md)).
- **Sunset band**: the four color blocks under a header.
- **Tilt**: the small rotation of a card on the table.
- **Points badge**: the round yellow sticker with a trait's face value.
- **Unofficial notice**: "Unofficial, not affiliated with or endorsed by Doomlings LLC", on first launch and on About. Required by Doomlings' permission.
