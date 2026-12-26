package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.printedName

// What a card browser's grid draws, in order. `index` is the cell's place among the entries, which the app turns into
// the card's tilt; a variant restarts at its group, so it carries its 1-based `position` instead. `shownName` is the name
// in the language the browser shows them in; a group's `name` is the printed one, which it is opened by.
sealed interface GridCell {
    data class Single(
        val card: Card,
        val index: Int,
        // null for a Gene Pool, which prints no name.
        val shownName: CardName? = (card as? NamedCard)?.printedName,
    ) : GridCell

    data class Stack(
        val name: String,
        val variants: List<NamedCard>,
        val index: Int,
        val shownName: CardName = variants.first().printedName,
    ) : GridCell

    data class Collapse(
        val name: String,
        val count: Int,
        val shownName: CardName,
    ) : GridCell

    data class Variant(
        val card: NamedCard,
        val position: Int,
        val count: Int,
        val shownName: CardName = card.printedName,
    ) : GridCell
}

// The app asks BrowsedCards for its cells; this is only public for previews and tests, which draw cards of their own.
// A name in `open` that no group has (a single card, or a group the filter hides) is ignored but stays in `open`, so
// the group opens again when the filter shows it.
fun List<CompendiumEntry>.toGridCells(
    open: Set<String>,
    shownName: (NamedCard) -> CardName = NamedCard::printedName,
): List<GridCell> =
    flatMapIndexed { index, entry ->
        when (entry) {
            is CompendiumEntry.Single -> {
                listOf(GridCell.Single(entry.card, index, (entry.card as? NamedCard)?.let(shownName)))
            }

            is CompendiumEntry.Group -> {
                val groupName = shownName(entry.variants.first())
                if (entry.name in open) {
                    listOf(GridCell.Collapse(entry.name, entry.variants.size, groupName)) +
                        entry.variants.mapIndexed { i, variant ->
                            GridCell.Variant(variant, i + 1, entry.variants.size, shownName(variant))
                        }
                } else {
                    listOf(GridCell.Stack(entry.name, entry.variants, index, groupName))
                }
            }
        }
    }
