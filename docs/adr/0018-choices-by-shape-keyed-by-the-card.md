# 18. Choices by Shape, Keyed by the Card That Asks

- Status: accepted
- Date: 2026-12-29

## Context

Some cards have the player choose something at World's End that changes the score without moving a card. [ADR 0005](0005-scoring-rules-in-card-data.md) left those choices out of the scoring rules, as app input, and said nothing of how they are kept. The first ones got a field each, by the name of their Classic card, in the scoring model and in what a rule declares it needs. The Piles step has to ask for them, save them and flag the ones missing, and each expansion brings more: with a field per card, every one of them would change the model, the saved file and the screen.

0005's wording also no longer covers what its rules became. Faith, Prepper and Denial have a rule that scores nothing and only carries a choice; a catastrophe's World's End has a rule too; and a rule declares what it needs from the players.

## Decision

- A choice has one of six shapes, by its answer: a color, a color changed to another, one of the game's catastrophes, a trait, yes or no, and a count.
- A card's scoring function declares the shape it asks for. The card data names only the function, as before.
- An answer is kept by the id of the card that asks, in the scoring model and in the saved game, where it carries the name of its shape and any card in it is an id.
- One function in `shared` says what each player is asked, from every pile and from the catastrophe that ends the game. An answer in another shape, or whose card is gone, counts as none.
- The app draws a question by its shape, never by its card.
- In 0005, a scoring rule is also: one that scores nothing and only carries a choice, one on a catastrophe for its World's End, and what it declares it needs (the hand, the Gene Pool size, a choice). Which card a player discards at World's End is still no rule and no input: the table resolves it.

## Alternatives Considered

- **A field per card (`sentience`, `viral`):** type-checked by name. Rejected: each expansion's choice changes the model, the saved file, the conversion and the screen.
- **Keyed by the kind of question:** one color, one trait per player. Rejected: Sentience and Viral in one pile both ask for a color.
- **The shape in the card data, beside the function:** the data would say what to ask. Rejected: the function reads the answer, so a shape that doesn't match it would only fail while scoring.

## Consequences

- An expansion's card that asks in a known shape needs its scoring function and its data, with no change to the saved file or the screens.
- A new shape changes the model, the saved file and the Piles step.
- The names of the shapes and the card ids are in the players' saved games: renaming one loses the answer, or the game.
- A rule reads its answer by the card's id, so the compiler doesn't check that it reads the shape it declares; the tests of each rule do.
