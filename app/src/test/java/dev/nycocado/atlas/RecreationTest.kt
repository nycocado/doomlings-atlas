package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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
        closeTheHeader()
        title.assertIsNotDisplayed()
        compose.onNode(green).assertIsDisplayed()

        killAndRestore(scenario) { title.assertIsNotDisplayed() }

        title.assertIsNotDisplayed()
        compose.onNode(green).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun processDeathKeepsTheScoreTabsHeaderClosed() {
        val scenario = launchPastNotice()
        button(R.string.dock_score).performClick()
        keepsTheHeaderClosed(scenario, compose.onNode(isHeading() and hasText(string(R.string.score_title))))
    }

    @Test
    fun processDeathKeepsThePickersHeaderClosed() {
        val scenario = launchPastNotice()
        button(R.string.dock_score).performClick()
        button(R.string.new_game).performClick()
        compose
            .onNode(hasContentDescription(context.getString(R.string.catastrophe_slot, 1), substring = true))
            .performScrollTo()
            .performClick()
        val title = context.getString(R.string.nth_catastrophe, string(R.string.ordinal_1))
        keepsTheHeaderClosed(scenario, compose.onNode(isHeading() and hasText(title)))
    }

    private fun keepsTheHeaderClosed(
        scenario: ActivityScenario<MainActivity>,
        title: SemanticsNodeInteraction,
    ) {
        title.assertIsDisplayed()
        closeTheHeader()
        title.assertIsNotDisplayed()

        killAndRestore(scenario) { title.assertIsNotDisplayed() }

        title.assertIsNotDisplayed()
    }

    // Only as far as the header, which closes before the content scrolls.
    private fun closeTheHeader() {
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center.copy(y = center.y - 110.dp.toPx()), endVelocity = 0f, durationMillis = 300)
        }
    }

    // On its side with large text the filters are taller than the screen.
    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun scrollingTheFiltersWhileTheCardsLoadKeepsThem() {
        RuntimeEnvironment.setFontScale(2f)
        val data = CompletableDeferred<Unit>()
        cardDataHeld = data
        try {
            launchPastNotice()
            compose.onNode(scrollingList).performTouchInput {
                swipeWithVelocity(
                    center,
                    center.copy(y = center.y - 60.dp.toPx()),
                    endVelocity = 0f,
                    durationMillis = 300,
                )
            }

            val list = compose.onNode(scrollingList).fetchSemanticsNode()
            val scroll = list.config[SemanticsProperties.VerticalScrollAxisRange]
            check(scroll.value() > 0f) { "The filters didn't scroll" }
        } finally {
            cardDataHeld = null
            data.complete(Unit)
        }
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
