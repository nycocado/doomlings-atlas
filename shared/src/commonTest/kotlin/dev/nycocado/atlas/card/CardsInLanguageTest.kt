package dev.nycocado.atlas.card

import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.GridCell
import dev.nycocado.atlas.compendium.browse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class CardsInLanguageTest {
    private val card = Age("age", "classic", "a.webp", "Ice", listOf(Effect(text = "Draw 1.")))
    private val loaded =
        CardsInLanguage(
            CardLanguage.English,
            CardLibrary.of(listOf(card)),
            CardTranslations(mapOf(CardLanguage.Portuguese to mapOf("age" to CardText("Gelo", listOf("Compre 1."))))),
        )

    private fun CardsInLanguage.found(query: String) =
        browse(CompendiumFilter(CardKind.Age, query))?.cells(emptySet())?.map { (it as GridCell.Single).card }

    @Test
    fun theSearchReadsTheLoadedCardsAndTranslations() {
        assertEquals(listOf(card), loaded.found("ice"))
        assertEquals(listOf(card), loaded.found("gelo"))
    }

    @Test
    fun thereIsNothingToFilterWhileTheCardsLoad() {
        assertNull(CardsInLanguage(CardLanguage.English).browse(CompendiumFilter()))
    }

    @Test
    fun aSearchAfterThePreparationMakesNoText() {
        var read = 0
        val portuguese =
            object : Map<String, CardText> by mapOf("age" to CardText("Gelo", listOf("Compre 1."))) {
                override fun get(key: String): CardText {
                    read++
                    return CardText("Gelo", listOf("Compre 1."))
                }
            }
        val cards =
            CardsInLanguage(
                CardLanguage.English,
                CardLibrary.of(listOf(card)),
                CardTranslations(mapOf(CardLanguage.Portuguese to portuguese)),
            )

        cards.searchTexts.prepare()
        assertEquals(1, read)

        assertEquals(listOf(card), cards.found("gelo"))
        assertEquals(1, read)
    }

    @Test
    fun changingTheLanguageKeepsWhatTheSearchReads() {
        assertSame(loaded.searchTexts, loaded.copy(language = CardLanguage.Portuguese).searchTexts)
    }
}
