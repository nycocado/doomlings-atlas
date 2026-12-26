package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test

// Card names come from assets/doomlings/classic/cards.json, as in PhoneBrowsingTest.
@HiltAndroidTest
class RecreationTest : AtlasBehaviorTest() {
    @Test
    fun rotatingKeepsTheOpenCard() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()

        scenario.recreate()

        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun processDeathBringsBackTheTypedSearch() {
        val scenario = launchPastNotice()
        compose.onNode(hasSetTextAction()).performTextInput("Adorable")

        killAndRestore(scenario)

        compose.onNode(hasSetTextAction()).assertTextEquals("Adorable")
        card("Adorable").assertIsDisplayed()
        card("Altruistic").assertDoesNotExist()
    }

    // "Zumbido" is only in Altruistic's Portuguese: without the translations the search finds nothing.
    @Test
    fun theListWaitsForTheTranslationsWhenAndroidBringsTheAppBack() {
        useCardLanguage("pt")
        val scenario = launchPastNotice()
        compose.onNode(hasSetTextAction()).performTextInput("Zumbido")
        card("Altruistic").assertIsDisplayed()
        val translations = CompletableDeferred<Unit>()
        translationsHeld = translations

        try {
            killAndRestore(scenario)

            text(R.string.no_results).assertDoesNotExist()
            card("Altruistic").assertDoesNotExist()
        } finally {
            translationsHeld = null
            translations.complete(Unit)
        }
        compose.waitForIdle()

        card("Altruistic").assertIsDisplayed()
    }

    @Test
    fun recreatingKeepsTheFilterAndTheListPosition() {
        val scenario = launchPastNotice()
        compose.onNode(green).performClick()
        scrollListTo(cardNamed("Woody Stems"))

        scenario.recreate()

        card("Woody Stems").assertIsDisplayed()
        card("Appealing").assertDoesNotExist()
        scrollListTo(green)
        compose.onNode(green).assertIsSelected()
    }

    @Test
    fun processDeathBringsBackTheOpenCardAndTheFilter() {
        val scenario = launchPastNotice()
        compose.onNode(green).performClick()
        card("Appealing").performClick()

        killAndRestore(scenario) { detailOf("Appealing").assertDoesNotExist() }

        detailOf("Appealing").assertIsDisplayed()
        button(R.string.back).performClick()
        compose.onNode(green).assertIsSelected()
        card("Adorable").assertDoesNotExist()
    }

    @Test
    fun aRestoredCardTheDataDoesNotHaveLandsOnTheList() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        cardsLeftOutOfTheData += "classic/traits/adorable"

        try {
            killAndRestore(scenario)

            text(R.string.search_placeholder).assertIsDisplayed()
            card("Altruistic").assertIsDisplayed()
            card("Adorable").assertDoesNotExist()
        } finally {
            cardsLeftOutOfTheData.clear()
        }
    }
}
