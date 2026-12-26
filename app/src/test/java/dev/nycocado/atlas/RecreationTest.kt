package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test

// Card names come from assets/doomlings/classic/cards.json, as in PhoneBrowsingTest.
@HiltAndroidTest
class RecreationTest : AtlasBehaviorTest() {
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
    fun processDeathBringsBackThePlaceInTheList() {
        val scenario = launchPastNotice()
        compose.onNode(green).performClick()
        scrollListTo(cardNamed("Woody Stems"))

        killAndRestore(scenario)

        card("Woody Stems").assertIsDisplayed()
        card("Appealing").assertDoesNotExist()
    }

    @Test
    fun processDeathWithACardOpenBringsBackThePlaceInTheList() {
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Woody Stems"))
        card("Woody Stems").performClick()

        val restored = killAndRestore(scenario)
        detailOf("Woody Stems").assertIsDisplayed()
        pressBack { restored.dispatchKeyEvent(it) }

        card("Woody Stems").assertIsDisplayed()
    }

    // The header closes before the list scrolls, so the list can be at its start under a closed header.
    @Test
    fun processDeathKeepsTheHeaderClosedOverTheStartOfTheList() {
        val title = compose.onNode(isHeading() and hasText(string(R.string.app_name)))
        val scenario = launchPastNotice()
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center.copy(y = center.y - 130.dp.toPx()), endVelocity = 0f, durationMillis = 300)
        }
        title.assertIsNotDisplayed()
        compose.onNode(green).assertIsDisplayed()

        killAndRestore(scenario) { title.assertIsNotDisplayed() }

        title.assertIsNotDisplayed()
        compose.onNode(green).assertIsDisplayed()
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

    @Test
    fun processDeathBringsBackTheOpenGroups() {
        val stack =
            hasContentDescription(context.resources.getQuantityString(R.plurals.card_group_collapsed, 6, "Kidney", 6))
        val scenario = launchPastNotice()
        scrollListTo(stack)
        compose.onNode(stack).performClick()

        killAndRestore(scenario)

        scrollListTo(
            hasContentDescription(context.resources.getQuantityString(R.plurals.card_group_open, 6, "Kidney", 6)),
        )
    }

    @Test
    fun processDeathBringsBackTheSetFilter() {
        val scenario = launchPastNotice()
        text(R.string.sets_filter).performClick()
        compose.onNode(isToggleable() and hasText(TEST_EXPANSION_SET)).performClick()

        killAndRestore(scenario)

        compose.onNodeWithText(context.getString(R.string.sets_filter_chosen, 1)).assertExists()
        card("Adorable").assertExists()
        card("Altruistic").assertDoesNotExist()
    }
}
