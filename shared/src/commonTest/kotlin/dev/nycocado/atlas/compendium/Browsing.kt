package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.NamedCard

// The questions of the tests about these cards, asked as the app asks them.
internal fun List<Card>.browse(
    filter: CompendiumFilter,
    translations: CardTranslations = CardTranslations(),
    language: CardLanguage = CardLanguage.English,
): BrowsedCards = checkNotNull(CardsInLanguage(language, CardLibrary.of(this), translations).browse(filter))

// The cards the filter leaves, in the order they show, with every card group open.
internal fun List<Card>.found(
    filter: CompendiumFilter,
    translations: CardTranslations = CardTranslations(),
    language: CardLanguage = CardLanguage.English,
): List<Card> =
    browse(filter, translations, language)
        .cells(filterIsInstance<NamedCard>().map { it.name }.toSet())
        .mapNotNull {
            when (it) {
                is GridCell.Single -> it.card
                is GridCell.Variant -> it.card
                is GridCell.Stack, is GridCell.Collapse -> null
            }
        }
