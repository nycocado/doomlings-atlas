package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.CardAssets
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.decodeCards
import dev.nycocado.atlas.card.decodeTranslations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The search on the real cards and translations of every set. The expected names were read in the data files.
class SearchDataTest {
    private val cards = decodeCards(CardAssets.cardsJson)
    private val translations =
        CardTranslations(
            listOf(CardLanguage.Portuguese, CardLanguage.Spanish).associateWith { language ->
                CardAssets.translationFiles
                    .filter { it.nameWithoutExtension == language.code }
                    .map { decodeTranslations(it.readText()) }
                    .reduce { all, set -> all + set }
            },
        )

    private fun found(
        query: String,
        language: CardLanguage = CardLanguage.English,
        kind: CardKind = CardKind.Trait,
    ) = cards.filterCompendium(CompendiumFilter(kind, query), translations, language).map { it as NamedCard }

    // Each name once, as the compendium groups them.
    private fun names(
        query: String,
        language: CardLanguage = CardLanguage.English,
        kind: CardKind = CardKind.Trait,
    ) = found(query, language, kind).map { it.name }.distinct()

    // In Portuguese Faith is "Fé", Magic Beans "Feijões Mágicos", Ironwood "Pau-ferro" and Disbanded "Banda Desfeita".
    @Test
    fun aShortNameComesFirstThenTheNamesThatHoldItByWhere() {
        val whole = listOf("Faith")
        val start =
            listOf(
                "Fear",
                "Feared",
                "Fearful Symmetry",
                "Fecundity",
                "Feisty",
                "Feng Shui",
                "Fey",
                "Fierce",
                "Floofy",
                "Magic Beans",
                "Random Fertilization",
                "Smithy",
                "Sorcerer",
            )
        val wordStart = listOf("Big Feller", "Filter Feeder", "Ironwood", "Scratchy Feet", "Tube Feet")
        val inside =
            listOf(
                "Bottomfeeder",
                "Caffeinated",
                "Disbanded",
                "Effervescent",
                "Enchanted",
                "Ephemeral",
                "Fizzled",
                "Imperfect",
                "Infectious",
                "Protofeathers",
            )
        val inAName = whole + start + wordStart + inside

        val names = names("fé", CardLanguage.Portuguese)

        assertEquals(inAName, names.take(inAName.size))
        assertTrue(names.size > inAName.size, "no card has it only in its text")
    }

    @Test
    fun theFirstLettersOfALongNameBringItAboveTheTextsThatHaveThem() {
        val start =
            listOf("Procrastination", "Prolific", "Propagation", "Propeller Fins", "Protofeathers", "Prowler")
        val wordStart = listOf("Back Propagation", "Venomous Projection")

        assertEquals(start + wordStart, names("pro").take(8))
    }

    @Test
    fun aCompoundNameIsFoundTypedAsOneWord() {
        assertEquals("Hand-Wing", names("handwing").first())
        assertEquals("Snap-Trap", names("snaptrap").first())
        assertEquals("T.O.M. Four", names("tomfour", kind = CardKind.Trinket).first())
        // "Chifre Arco-Íris", "Queratina Arco-Íris", "Magia do Arco-Íris", "Placas Arco-Íris".
        assertEquals(
            listOf("Rainbow Horn", "Rainbow Keratin", "Rainbow Magic", "Rainbow Scutes"),
            names("arcoiris", CardLanguage.Portuguese),
        )
    }

    // "El Tercer Ojo" and "Placas Ósseas" hold them only across two words.
    @Test
    fun aWordIsNotFoundAcrossTwoWordsOfAName() {
        assertFalse("classic/traits/the-third-eye" in found("rojo", CardLanguage.Spanish).map { it.id })
        assertFalse("upgrade/traits/bony-plates" in found("caso", CardLanguage.Portuguese).map { it.id })
    }

    @Test
    fun aSubspeciesFindsAllItsTraits() {
        val dinolings = cards.filterIsInstance<Trait>().filter { "Dinoling" in it.subspecies }
        assertEquals(47, dinolings.size)

        assertEquals(emptySet(), dinolings.toSet() - found("Dinoling").toSet())
    }

    @Test
    fun aTranslatedNameIsFoundWithTheCardsInEnglish() {
        assertEquals("Mindful", names("atento", CardLanguage.Portuguese).first())
        assertEquals("Mindful", names("atento", CardLanguage.English).first())
    }
}
