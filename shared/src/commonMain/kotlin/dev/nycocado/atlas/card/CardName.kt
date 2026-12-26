package dev.nycocado.atlas.card

// A card's name with the language it is written in, which can be neither the interface's nor the card language: the
// compendium goes by the printed names, and a card without a translation keeps its own.
data class CardName(
    val text: String,
    val language: CardLanguage,
)

val NamedCard.printedName: CardName get() = CardName(name, CardLanguage.English)
