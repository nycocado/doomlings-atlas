# 16. Search in Every Translation

- Status: accepted
- Date: 2026-12-26

## Context

[ADR 0008](0008-card-language-defaults-to-the-device.md) decided that the compendium search uses the card language, so it reads the printed text and one translation. The card language is one choice for the whole app, made in the card detail. A player who finds a card by its Portuguese name and switches it to English, to compare it with the printed card, comes back to an empty list: the search no longer reads the text that found the card. The translations of every language are already in memory.

## Decision

The compendium search reads the printed text and every translation, whatever the card language is. The words typed must still all match in one language. The printed text and the translation in the card language count the same, and the cards found only through another language come after all the others. Everything else in ADR 0008 stands: how the card language is chosen, and the language a card's text shows in.

## Alternatives Considered

- **Search only the card language (ADR 0008):** the shortest lists, with nothing from a language the player doesn't read. Rejected: switching a card's language, which is what the selector is for, empties the search the player came from.
- **Every language the same:** one order for all the matches. Rejected: a word of one language is often a piece of a word in another, so cards the player can't tell why they were found would sit among the ones they look for.

## Consequences

- Switching the card language can change the order of a search, but no longer empties it.
- A search can end with cards whose shown text doesn't have what was typed.
- A search with few results reads up to three texts per card instead of one or two, and each language added makes it read one more.
- A new translation is searched as soon as it is packaged, with nothing else to change.
