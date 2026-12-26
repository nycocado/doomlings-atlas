package dev.nycocado.atlas.card

import dev.nycocado.atlas.compendium.SearchTexts

// The cards as the player reads them: the library, its translations and the card language, in one value so that no
// screen gets some of it without the rest. Until the data loads only the language is known.
data class CardsInLanguage(
    val language: CardLanguage,
    val library: CardLibrary = CardLibrary.loading,
    val translations: CardTranslations = CardTranslations(),
    // Made from the two above, and kept when only the language changes: new cards need a new value, not a copy.
    val searchTexts: SearchTexts = SearchTexts(library.cards.orEmpty(), translations),
) {
    val loading: Boolean get() = library.cards == null

    // The printed text when the card has no translation in the language.
    fun face(card: Card): CardFace = translations.face(card, language)

    fun name(card: NamedCard): CardName =
        translations.translatedFace(card, language)?.name?.let { CardName(it, language) } ?: card.printedName
}
