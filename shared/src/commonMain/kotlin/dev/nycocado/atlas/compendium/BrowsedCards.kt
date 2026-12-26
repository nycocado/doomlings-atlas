package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.CardsInLanguage

// What a filter leaves of the cards, to look through.
class BrowsedCards internal constructor(
    val filter: CompendiumFilter,
    private val entries: List<CompendiumEntry>,
    // The search found nothing, and would without the colors and sets chosen.
    val foundWithoutFilters: Boolean,
) {
    // The grid with the card groups of these names open. Opening another doesn't search again.
    fun cells(openGroups: Set<String>): List<GridCell> = entries.toGridCells(openGroups)
}

// null while the cards load. beforeEachCard can stop the search by throwing.
fun CardsInLanguage.browse(
    filter: CompendiumFilter,
    // The list with nothing chosen in it yet: its sets and colors are what the list is about, not filters to do without.
    whole: CompendiumFilter = CompendiumFilter(),
    beforeEachCard: () -> Unit = {},
): BrowsedCards? {
    val found = filterCompendium(filter, beforeEachCard) ?: return null
    val unfiltered = filter.copy(colors = whole.colors, sets = whole.sets)
    return BrowsedCards(
        filter,
        library.groupByName(found),
        foundWithoutFilters =
            found.isEmpty() && filter.query.isNotBlank() && filter != unfiltered &&
                !filterCompendium(unfiltered, beforeEachCard).isNullOrEmpty(),
    )
}
