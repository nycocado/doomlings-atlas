package dev.nycocado.atlas

import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.gameStarted
import dev.nycocado.atlas.ui.component.pointsText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private val GameStart =
    Instant.fromEpochMilliseconds(
        LocalDateTime
            .parse("2026-11-29T14:32:00")
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli(),
    )

// What the interface writes in the languages of a phone, in Android's order: the player's choice for the app, when there
// is one, comes before the phone's own. Expected texts are written out, not built from the code.
@HiltAndroidTest
class PhoneLanguagesTest : AtlasBehaviorTest() {
    // As ResourcesManager does when the system's configuration changes. RuntimeEnvironment.setQualifiers takes one language.
    private fun phoneLanguages(tags: String) {
        val configuration =
            Configuration(context.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(tags)) }
        val manager = Class.forName("android.app.ResourcesManager")
        manager.methods
            .first { it.name == "applyConfigurationToResources" && it.parameterCount == 2 }
            .invoke(manager.getMethod("getInstance").invoke(null), configuration, null)
        Resources.getSystem().run { updateConfiguration(configuration, displayMetrics) }
    }

    private fun launchIn(tags: String): ActivityScenario<MainActivity> {
        phoneLanguages(tags)
        return launchPastNotice()
    }

    private fun <T : Any> ActivityScenario<MainActivity>.read(what: (MainActivity) -> T): T {
        lateinit var result: T
        onActivity { result = what(it) }
        return result
    }

    private val SemanticsNodeInteraction.direction get() = fetchSemanticsNode().layoutInfo.layoutDirection

    private fun ActivityScenario<MainActivity>.assertWrites(
        language: String,
        onePoint: String,
        twoPoints: String,
        oneSet: String,
        started: String,
    ) {
        assertEquals(onePoint, read { it.resources.pointsText(1) })
        assertEquals(twoPoints, read { it.resources.pointsText(2) })
        assertEquals(oneSet, read { it.getString(R.string.sets_filter_chosen, 1) })
        assertEquals(started, read { gameStarted(it, GameStart, GameStart + 2.days) })
        assertEquals(LayoutDirection.Ltr, card("Altruistic").direction)
        assertEquals(
            language,
            read {
                it.resources.configuration.locales[0]
                    .toLanguageTag()
            },
        )
    }

    private fun ActivityScenario<MainActivity>.assertWritesEnglish(language: String = "en") =
        assertWrites(language, "1 point", "2 points", "Sets: 1", "11/29/26, 2:32 PM")

    private fun ActivityScenario<MainActivity>.assertWritesBrazilianPortuguese() =
        assertWrites("pt-BR", "1 ponto", "2 pontos", "Coleções: 1", "29/11/2026, 14:32")

    @Test
    fun arabicAloneIsEnglishThroughout() = launchIn("ar-EG").assertWritesEnglish()

    @Test
    fun arabicWithEnglishSecondIsThatEnglish() = launchIn("ar-EG,en-US").assertWritesEnglish("en-US")

    @Test
    fun hebrewAndPersianAreEnglishThroughout() {
        launchIn("he-IL").run {
            assertWritesEnglish()
            close()
        }
        launchIn("fa-IR").assertWritesEnglish()
    }

    @Test
    fun japaneseAloneIsEnglishThroughout() = launchIn("ja-JP").assertWritesEnglish()

    @Test
    fun severalLanguagesTheAppDoesNotHaveAreEnglishThroughout() = launchIn("ja-JP,ar-EG").assertWritesEnglish()

    @Test
    fun aCardWorthOnePointSaysSoOnAJapanesePhone() {
        launchIn("ja-JP")
        scrollListTo(cardNamed("Bad"))

        val said =
            card("Bad")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.ContentDescription)
                .orEmpty()
                .joinToString()
        assertEquals("1 point", said.substringAfterLast(", "))
    }

    @Test
    fun theNoticeAndASheetAreNotMirroredOnAnArabicPhone() {
        phoneLanguages("ar-EG")
        launch()
        assertEquals(LayoutDirection.Ltr, text(R.string.got_it).direction)

        text(R.string.got_it).performClick()
        text(R.string.sets_filter).performClick()
        assertEquals(LayoutDirection.Ltr, compose.onNodeWithText(TEST_EXPANSION_SET).direction)
    }

    @Test
    fun brazilianPortugueseStays() = launchIn("pt-BR").assertWritesBrazilianPortuguese()

    @Test
    fun europeanPortugueseStays() =
        launchIn("pt-PT").assertWrites("pt-PT", "1 ponto", "2 pontos", "Coleções: 1", "29/11/26, 14:32")

    @Test
    fun mexicanSpanishStays() =
        launchIn("es-MX").assertWrites("es-MX", "1 punto", "2 puntos", "Colecciones: 1", "29/11/26, 2:32\u202Fp.m.")

    @Test
    fun portugueseChosenForTheAppStaysOnAJapanesePhone() = launchIn("pt-BR,ja-JP").assertWritesBrazilianPortuguese()

    // The cards too: their language starts as the one Android gives the app (ADR 0008).
    @Test
    fun portugueseSecondIsUsedOnAJapanesePhone() {
        launchIn("ja-JP,pt-BR").assertWritesBrazilianPortuguese()

        card("Adorable").performClick()
        detailOf("Adorável").assertIsDisplayed()
    }

    @Test
    fun theInterfaceFollowsTheLanguageChangedWhileTheAppIsOpen() {
        val scenario = launchIn("ar-EG")
        scenario.assertWritesEnglish()

        phoneLanguages("pt-BR,ar-EG")
        scenario.recreate()
        scenario.assertWritesBrazilianPortuguese()

        phoneLanguages("ar-EG")
        scenario.recreate()
        scenario.assertWritesEnglish()
        card("Adorable").performClick()
        compose.onNode(isSelectable() and hasText("English")).assertIsSelected()
    }
}
