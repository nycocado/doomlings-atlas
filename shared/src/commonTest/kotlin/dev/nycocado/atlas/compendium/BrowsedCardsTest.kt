package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.CardText
import dev.nycocado.atlas.card.CardTranslations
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

    // Made-up names in Portuguese.
    private val inPortuguese =
        CardsInLanguage(
            CardLanguage.Portuguese,
            CardLibrary.of(
                listOf(
                    Catastrophe("ice", "classic", "", "Ice Age", emptyList(), -1),
                    Catastrophe("goo", "classic", "", "Grey Goo", emptyList(), -1),
                    Catastrophe("flare", "classic", "", "Solar Flare", emptyList(), -1),
                ),
            ),
            CardTranslations(
                mapOf(
                    CardLanguage.Portuguese to
                        mapOf("ice" to CardText(name = "Era Glacial"), "flare" to CardText(name = "Árvore")),
                ),
            ),
        )

    private fun names(
        query: String,
        namedInCardLanguage: Boolean,
    ) = inPortuguese
        .browse(CompendiumFilter(CardKind.Catastrophe, query), namedInCardLanguage = namedInCardLanguage)!!
        .cells(emptySet())
        .map { (it as GridCell.Single).shownName!!.text }

    @Test
    fun theNamesAndTheirOrderAreThePrintedOnesUnlessAskedInTheCardLanguage() {
        assertEquals(listOf("Grey Goo", "Ice Age", "Solar Flare"), names("", namedInCardLanguage = false))
        // Accents aside, and the printed name where there is no other.
        assertEquals(listOf("Árvore", "Era Glacial", "Grey Goo"), names("", namedInCardLanguage = true))
    }

    @Test
    fun eachNameSaysTheLanguageItIsWrittenIn() {
        fun languages(namedInCardLanguage: Boolean) =
            inPortuguese
                .browse(CompendiumFilter(CardKind.Catastrophe), namedInCardLanguage = namedInCardLanguage)!!
                .cells(emptySet())
                .map { (it as GridCell.Single).shownName!!.run { text to language } }

        assertEquals(
            listOf("Grey Goo", "Ice Age", "Solar Flare").map { it to CardLanguage.English },
            languages(namedInCardLanguage = false),
        )
        assertEquals(
            listOf(
                "Árvore" to CardLanguage.Portuguese,
                "Era Glacial" to CardLanguage.Portuguese,
                // Without a translation it keeps the printed name.
                "Grey Goo" to CardLanguage.English,
            ),
            languages(namedInCardLanguage = true),
        )
    }

    // "g" starts the name of Grey Goo, and only a word of "Era Glacial".
    @Test
    fun theBestMatchesStillComeFirstInTheCardLanguage() {
        assertEquals(listOf("Grey Goo", "Era Glacial"), names("g", namedInCardLanguage = true).take(2))
    }

    // Opening a group makes the cells again, on the main thread.
    @Test
    fun theCellsReadNoTranslation() {
        val kidneys = (1..2).map { trait("Kidney", "classic", CardColor.Red).copy(id = "kidney-$it") }
        var read = 0
        val portuguese =
            object : Map<String, CardText> by emptyMap() {
                override fun containsKey(key: String) = true

                override fun get(key: String): CardText {
                    read++
                    return CardText(name = "Rim")
                }
            }
        val cards =
            CardsInLanguage(
                CardLanguage.Portuguese,
                CardLibrary.of(kidneys),
                CardTranslations(mapOf(CardLanguage.Portuguese to portuguese)),
            )
        val browsed = cards.browse(CompendiumFilter(), namedInCardLanguage = true)!!
        val afterTheSearch = read

        val cells = browsed.cells(setOf("Kidney"))

        assertEquals(CardName("Rim", CardLanguage.Portuguese), (cells.last() as GridCell.Variant).shownName)
        assertEquals(afterTheSearch, read)
    }

    @Test
    fun aGroupShowsItsNameInTheCardLanguageAndOpensByThePrintedOne() {
        val kidneys = (1..2).map { trait("Kidney", "classic", CardColor.Red).copy(id = "kidney-$it") }
        val cards =
            CardsInLanguage(
                CardLanguage.Portuguese,
                CardLibrary.of(kidneys),
                CardTranslations(
                    mapOf(CardLanguage.Portuguese to kidneys.associate { it.id to CardText(name = "Rim") }),
                ),
            )
        val browsed = cards.browse(CompendiumFilter(), namedInCardLanguage = true)!!

        val name = CardName("Rim", CardLanguage.Portuguese)
        assertEquals(listOf<GridCell>(GridCell.Stack("Kidney", kidneys, 0, name)), browsed.cells(emptySet()))
        assertEquals(
            listOf(
                GridCell.Collapse("Kidney", 2, name),
                GridCell.Variant(kidneys[0], 1, 2, name),
                GridCell.Variant(kidneys[1], 2, 2, name),
            ),
            browsed.cells(setOf("Kidney")),
        )
    }
}
