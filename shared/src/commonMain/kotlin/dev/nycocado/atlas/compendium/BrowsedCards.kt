package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.printedName

// What a filter leaves of the cards, to look through.
class BrowsedCards internal constructor(
    val filter: CompendiumFilter,
    private val entries: List<CompendiumEntry>,
    // The search found nothing, and would without the colors and sets chosen.
    val foundWithoutFilters: Boolean,
    // By card id, made with the search, which runs off the main thread; the cells are made on it.
    private val shownNames: Map<String, CardName>,
) {
    // The grid with the card groups of these names open. Opening another doesn't search again.
    fun cells(openGroups: Set<String>): List<GridCell> = entries.toGridCells(openGroups) { shownNames.getValue(it.id) }
}

// null while the cards load. beforeEachCard can stop the search by throwing.
fun CardsInLanguage.browse(
    filter: CompendiumFilter,
    // The list with nothing chosen in it yet: its sets and colors are what the list is about, not filters to do without.
    whole: CompendiumFilter = CompendiumFilter(),
    // Names, and the order they give the list, in the card language, for a list that doesn't go by the printed ones.
    namedInCardLanguage: Boolean = false,
    beforeEachCard: () -> Unit = {},
): BrowsedCards? {
    val namesIn = if (namedInCardLanguage) language else CardLanguage.English
    val found = filterCompendium(filter, namesIn, beforeEachCard) ?: return null
    val unfiltered = filter.copy(colors = whole.colors, sets = whole.sets)
    return BrowsedCards(
        filter,
        library.groupByName(found),
        foundWithoutFilters =
            found.isEmpty() && filter.query.isNotBlank() && filter != unfiltered &&
                !filterCompendium(unfiltered, namesIn, beforeEachCard).isNullOrEmpty(),
        shownNames =
            found
                .filterIsInstance<NamedCard>()
                .associate { it.id to if (namedInCardLanguage) name(it) else it.printedName },
    )
}
