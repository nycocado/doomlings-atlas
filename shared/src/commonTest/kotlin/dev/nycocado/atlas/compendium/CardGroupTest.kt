package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardColor.Blue
import dev.nycocado.atlas.card.CardColor.Green
import dev.nycocado.atlas.card.CardColor.Red
import dev.nycocado.atlas.card.Effect
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private val Card.name: String get() = (this as NamedCard).name

// Counts from the Classic card list: 6 Kidneys and 5 Swarms.
class CardGroupTest {
    private fun trait(
        name: String,
        set: String,
        number: Int,
        vararg colors: CardColor,
    ) = Trait(
        "$set/traits/${name.lowercase()}-$number",
        set,
        "$name$number.webp",
        name,
        null,
        emptyList(),
        null,
        1,
        colors.toList(),
        false,
        emptyList(),
        emptyList(),
    )

    private fun variants(
        name: String,
        count: Int,
        set: String = "classic",
        color: CardColor = Red,
    ) = (1..count).map { trait(name, set, it, color) }

    private val cards: List<NamedCard> =
        variants("Kidney", 6) + variants("Swarm", 5, color = Green) + trait("Adorable", "classic", 1, Blue)

    private fun List<GridCell>.groups() = filterIsInstance<GridCell.Stack>()

    private fun cells(
        cards: List<NamedCard>,
        filter: CompendiumFilter = CompendiumFilter(),
    ) = cards.browse(filter).cells(emptySet())

    @Test
    fun cardsSharingANameFormOneGroupOfAllTheirVariants() {
        val groups = cells(cards).groups()

        assertEquals(listOf("Kidney", "Swarm"), groups.map { it.name })
        assertEquals(listOf(6, 5), groups.map { it.variants.size })
    }

    @Test
    fun aUniqueNameStaysASingleCard() {
        val adorable = cells(cards).first()

        assertIs<GridCell.Single>(adorable)
        assertEquals("Adorable", adorable.card.name)
    }

    @Test
    fun aFilterLeavingOneVariantShowsItAsASingleCard() {
        val mixed = variants("Kidney", 5) + trait("Kidney", "classic", 6, Blue)

        val result = cells(mixed, CompendiumFilter(colors = setOf(Blue)))

        assertEquals("classic/traits/kidney-6", assertIs<GridCell.Single>(result.single()).card.id)
    }

    @Test
    fun aFilterKeepsOnlyTheVariantsThatMatch() {
        val mixed = variants("Kidney", 4) + variants("Kidney", 2, color = Blue).map { it.copy(id = "${it.id}-b") }

        val group = cells(mixed, CompendiumFilter(colors = setOf(Blue))).groups().single()

        assertEquals(2, group.variants.size)
    }

    @Test
    fun aSearchMatchingNoVariantShowsNoGroup() {
        assertEquals(emptyList(), cells(cards, CompendiumFilter(query = "zzz")))
    }

    @Test
    fun cardsWithTheSameNameFromTwoSetsFormOneGroup() {
        val twoSets = variants("Kidney", 6) + variants("Kidney", 3, set = "overlush")

        val group = cells(twoSets).groups().single()

        assertEquals(9, group.variants.size)
        assertEquals(setOf("classic", "overlush"), group.variants.map { it.set }.toSet())
    }

    @Test
    fun variantsKeepTheirOrder() {
        val group = cells(cards).groups().first()

        assertEquals((1..6).map { "classic/traits/kidney-$it" }, group.variants.map { it.id })
    }

    // Best matches first: the group stands where its best variant would, and its variants keep the search's order.
    @Test
    fun aSearchOrdersTheGroupsAndTheirVariantsByTheirMatches() {
        fun saying(
            text: String,
            card: Trait,
        ) = card.copy(effects = listOf(Effect(text = text)))
        val typo = saying("Steel 1 card.", trait("Kidney", "classic", 1, Red))
        val exact = saying("Steal 1 card.", trait("Kidney", "classic", 2, Red))
        val adorable = saying("Steel 1 card.", trait("Adorable", "classic", 1, Blue))

        val cells = cells(listOf(adorable, typo, exact), CompendiumFilter(query = "steal"))

        assertEquals(listOf("Kidney", "Adorable"), cells.map { if (it is GridCell.Stack) it.name else "Adorable" })
        assertEquals(listOf(exact, typo), cells.groups().single().variants)
    }
}
