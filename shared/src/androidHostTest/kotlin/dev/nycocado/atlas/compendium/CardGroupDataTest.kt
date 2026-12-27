package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardAssets
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.decodeCards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

private val Card.name: String get() = (this as NamedCard).name

// Grouping on the real card data of assets/doomlings: Classic has 6 Kidneys and 5 Swarms (all red and all green), and
// the other sets repeat both names.
class CardGroupDataTest {
    private val all = decodeCards(CardAssets.cardsJson)
    private val classic = all.filter { it.set == "classic" }

    private fun cells(
        filter: CompendiumFilter = CompendiumFilter(),
        from: List<Card> = classic,
    ) = from.browse(filter).cells(emptySet())

    private fun List<GridCell>.group(name: String) = filterIsInstance<GridCell.Stack>().single { it.name == name }

    @Test
    fun classicKidneyFormsAGroupOfSixAndSwarmOfFive() {
        val cells = cells()

        assertEquals(6, cells.group("Kidney").variants.size)
        assertEquals(5, cells.group("Swarm").variants.size)
    }

    @Test
    fun aTraitWithAUniqueNameStaysSingle() {
        val adorable = cells().filterIsInstance<GridCell.Single>().single { it.card.name == "Adorable" }

        assertEquals("classic/traits/adorable", adorable.card.id)
    }

    // Of all the Kidneys, only one of Legends of Enderas is purple.
    @Test
    fun aFilterLeavingOneKidneyShowsItAsASingleCard() {
        val kidneys = cells(CompendiumFilter(colors = setOf(CardColor.Purple)), all).filter { it.name() == "Kidney" }

        assertEquals("legends-of-enderas/traits/kidney-2", assertIs<GridCell.Single>(kidneys.single()).card.id)
    }

    @Test
    fun blueAndGreenShowExactlyTheTraitsWithBoth() {
        val both = setOf(CardColor.Blue, CardColor.Green)
        val expected =
            setOf(
                "castle-glass/traits/black-and-blue",
                "castle-glass/traits/luminous",
                "castle-glass/traits/resplendent",
                "imaginary-ends/traits/awesome",
                "imaginary-ends/traits/rainbow-magic",
                "imaginary-ends/traits/scintillant",
                "legends-of-enderas/traits/animatronic",
                "nightflower-island/traits/disbanded",
                "overlush/traits/lily-pad",
                "overlush/traits/swampy",
                "overlush/traits/sweet",
                "shadow-puppets/traits/wasahmbo",
                "special/traits/amatoxins",
                "upgrade/traits/bloom",
                "upgrade/traits/wild",
            )

        assertEquals(15, expected.size)
        assertEquals(expected, all.found(CompendiumFilter(colors = both)).map { it.id }.toSet())
    }

    @Test
    fun aSearchMatchingNoVariantShowsNoGroup() {
        assertEquals(emptyList(), cells(CompendiumFilter(query = "no card says this")))
    }

    @Test
    fun theSameNameFromSeveralSetsFormsOneGroup() {
        val kidney = cells(from = all).group("Kidney")

        assertEquals(15, kidney.variants.size)
        assertTrue(setOf("classic", "overlush", "legends-of-enderas").all { it in kidney.variants.map { v -> v.set } })
    }

    private fun GridCell.name() = if (this is GridCell.Stack) name else (this as GridCell.Single).card.name
}
