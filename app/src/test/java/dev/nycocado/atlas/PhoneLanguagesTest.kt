package dev.nycocado.atlas

import android.content.res.Configuration
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.gameStarted
import dev.nycocado.atlas.ui.component.pointsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private const val EGYPTIAN = "29/11/2026, 2:32\u00A0PM"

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
@Config(shadows = [Android8TimePatterns::class])
class PhoneLanguagesTest : AtlasBehaviorTest() {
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

    // English words and digits, in the date and clock formats of the phone.
    private fun ActivityScenario<MainActivity>.assertWritesEnglish(
        started: String,
        language: String = "en",
    ) = assertWrites(language, "1 point", "2 points", "Sets: 1", started)

    private fun ActivityScenario<MainActivity>.assertWritesBrazilianPortuguese() =
        assertWrites("pt-BR", "1 ponto", "2 pontos", "Coleções: 1", "29/11/2026, 14:32")

    // The shade over the list, which TalkBack finds and a tap closes. Its words are the library's, for which a sheet is a
    // spreadsheet in Brazil and a sheet of paper in Portugal.
    private fun assertTheShadeOfASheetSays(words: String) {
        compose.onNode(hasClickAction() and hasText(string(R.string.sets_filter))).performClick()
        compose.onNodeWithContentDescription(words).assertExists().assertHasClickAction()
    }

    @Test
    fun aSheetIsClosedInBrazilianPortuguese() {
        launchIn("pt-BR")
        assertTheShadeOfASheetSays("Fechar")
    }

    @Test
    fun aSheetIsClosedInEuropeanPortuguese() {
        launchIn("pt-PT")
        assertTheShadeOfASheetSays("Fechar")
    }

    @Test
    @Config(sdk = [26, 36])
    fun arabicAloneIsEnglishThroughout() = launchIn("ar-EG").assertWritesEnglish(EGYPTIAN)

    @Test
    fun arabicThatAsksForItsOwnDigitsIsEnglishThroughout() =
        launchIn("ar-Arab-EG-u-nu-arab").assertWritesEnglish(EGYPTIAN)

    @Test
    fun arabicWithEnglishSecondIsThatEnglish() =
        launchIn("ar-EG,en-US").assertWritesEnglish("11/29/26, 2:32\u00A0PM", "en-US")

    @Test
    fun hebrewAndPersianAreEnglishThroughout() {
        launchIn("he-IL").run {
            assertWritesEnglish("29.11.2026, 14:32")
            close()
        }
        launchIn("fa-IR").assertWritesEnglish("2026/11/29, 14:32")
    }

    @Test
    @Config(sdk = [26, 36])
    fun japaneseAloneIsEnglishThroughout() = launchIn("ja-JP").assertWritesEnglish("2026/11/29, 14:32")

    @Test
    fun severalLanguagesTheAppDoesNotHaveAreEnglishThroughout() =
        launchIn("ja-JP,ar-EG").assertWritesEnglish("2026/11/29, 14:32")

    @Test
    @Config(sdk = [26, 36])
    fun frenchAloneIsEnglishThroughout() = launchIn("fr-FR").assertWritesEnglish("29/11/2026, 14:32")

    @Test
    @Config(sdk = [26, 36])
    fun germanAloneIsEnglishThroughout() = launchIn("de-DE").assertWritesEnglish("29.11.26, 14:32")

    // Their own clocks have words of theirs in the format: "PM2:32" and "14:32 น." with only the digits and AM and PM in
    // English.
    @Test
    @Config(sdk = [26, 36])
    fun taiwaneseChineseAloneIsEnglishThroughout() =
        launchIn("zh-Hant-TW").assertWritesEnglish("2026/11/29, 2:32\u00A0PM")

    @Test
    @Config(sdk = [26, 36])
    fun thaiAloneIsEnglishThroughout() = launchIn("th-TH").assertWritesEnglish("29/11/26, 14:32")

    @Test
    fun theRestOfThePhonesSettingsStillReachTheApp() {
        val scenario = launchIn("ar-EG")

        phoneConfiguration {
            fontScale = 1.5f
            uiMode = Configuration.UI_MODE_TYPE_NORMAL or Configuration.UI_MODE_NIGHT_YES
        }

        val (font, night) = scenario.read { it.resources.configuration.run { fontScale to isNightModeActive } }
        assertEquals(1.5f, font)
        assertTrue(night)
        scenario.assertWritesEnglish(EGYPTIAN)
    }

    @Test
    fun aCardWorthOnePointSaysSoOnAJapanesePhone() {
        launchIn("ja-JP")
        scrollListTo(cardNamed("Bad"))

        val said =
            card("Bad")
                .fetchSemanticsNode()
                .description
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

    // The dates and the cards too: the cards' language starts as the one Android gives the app (ADR 0008).
    @Test
    fun portugueseSecondIsUsedOnAJapanesePhone() {
        launchIn("ja-JP,pt-BR").assertWritesBrazilianPortuguese()

        card("Adorable").performClick()
        detailOf("Adorável").assertIsDisplayed()
    }

    @Test
    fun theInterfaceFollowsTheLanguageChangedWhileTheAppIsOpen() {
        val scenario = launchIn("ar-EG")
        scenario.assertWritesEnglish(EGYPTIAN)

        phoneLanguages("pt-BR,ar-EG")
        scenario.recreate()
        scenario.assertWritesBrazilianPortuguese()

        phoneLanguages("ar-EG")
        scenario.recreate()
        scenario.assertWritesEnglish(EGYPTIAN)
        card("Adorable").performClick()
        compose.onNode(isSelectable() and hasText("English")).assertIsSelected()
    }
}
