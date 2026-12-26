package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowsedCardsTest {
    private fun trait(
        name: String,
        set: String,
        color: CardColor,
    ) = Trait(name, set, "", name, null, emptyList(), null, 1, listOf(color), false, emptyList(), emptyList())

    private val cards =
        CardsInLanguage(
            CardLanguage.English,
            CardLibrary.of(
                listOf(
                    trait("Kidney", "classic", CardColor.Red),
                    trait("Bloom", "overlush", CardColor.Red),
                    Catastrophe("ice", "classic", "", "Ice Age", emptyList(), -1),
                    Catastrophe("sacrifice", "overlush", "", "Sacrifice", emptyList(), -1),
                ),
            ),
        )

    private fun foundWithoutFilters(
        filter: CompendiumFilter,
        whole: CompendiumFilter = CompendiumFilter(),
    ) = cards.browse(filter, whole)!!.also { check(it.cells(emptySet()).isEmpty()) }.foundWithoutFilters

    @Test
    fun thereIsNothingToBrowseWhileTheCardsLoad() {
        assertNull(CardsInLanguage(CardLanguage.English).browse(CompendiumFilter()))
    }

    @Test
    fun theCellsComeWithTheFilterTheyAnswer() {
        val filter = CompendiumFilter(query = "kidney")

        assertEquals(filter, cards.browse(filter)!!.filter)
    }

    @Test
    fun aSearchTheFiltersLeaveEmptySaysThatItFindsWithoutThem() {
        assertTrue(foundWithoutFilters(CompendiumFilter(query = "kidney", colors = setOf(CardColor.Blue))))
        assertTrue(foundWithoutFilters(CompendiumFilter(query = "kidney", sets = setOf("overlush"))))
        // In another kind, or with nothing typed, the filters aren't to blame.
        assertFalse(foundWithoutFilters(CompendiumFilter(query = "ice age", colors = setOf(CardColor.Blue))))
        assertFalse(foundWithoutFilters(CompendiumFilter(colors = setOf(CardColor.Blue))))
    }

    // A list of Classic's catastrophes alone has no filter to take away.
    @Test
    fun theSetsAListIsAboutAreNoFilter() {
        val classic = CompendiumFilter(CardKind.Catastrophe, sets = setOf("classic"))

        assertFalse(foundWithoutFilters(classic.copy(query = "sacrifice"), whole = classic))
    }
}
