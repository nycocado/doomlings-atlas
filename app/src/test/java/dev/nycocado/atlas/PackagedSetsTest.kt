package dev.nycocado.atlas

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.NamedCard
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// The real repository and the real packaged files, unlike the UI tests' made-up sets.
@RunWith(RobolectricTestRunner::class)
class PackagedSetsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theEnabledSetsDecodeWithAName() {
        val library = runBlocking { CardRepository(context).library() }

        assertEquals(
            listOf(
                "Classic",
                "Overlush",
                "Upgrade",
                "Imaginary Ends",
                "Castle Glass",
                "Legends of Enderas",
                "Mokoko Village",
                "Nightflower Island",
                "Shadow Puppets",
                "Special Edition",
            ),
            library.setsToChoose.map { it.name },
        )
        assertTrue(library.cards!!.all { library.setName(it) != null })
    }

    @Test
    fun everyNamedCardHasItsPackagedPortugueseAndSpanish() {
        val repository = CardRepository(context)
        val library = runBlocking { repository.library() }
        val translations = runBlocking { repository.translations() }
        val named = library.cards!!.filterIsInstance<NamedCard>()

        assertEquals(896, named.size)
        for (language in listOf(CardLanguage.Portuguese, CardLanguage.Spanish)) {
            assertEquals(
                emptyList<String>(),
                named.filter { translations.translatedFace(it, language) == null }.map { it.id },
            )
        }
    }

    // With the type first the decoder reads each card once, instead of once to find it and again for the rest.
    @Test
    fun everyPackagedCardStartsWithItsType() {
        val cards =
            JSONArray(
                context.assets
                    .open("cards/cards.json")
                    .bufferedReader()
                    .use { it.readText() },
            )

        val firstKeys = (0 until cards.length()).map { cards.getJSONObject(it).keys().next() }

        assertEquals(setOf("type"), firstKeys.toSet())
    }

    @Test
    fun everyCardOfEverySetIsPackaged() {
        val library = runBlocking { CardRepository(context).library() }

        assertEquals(902, library.cards!!.size)
    }
}
