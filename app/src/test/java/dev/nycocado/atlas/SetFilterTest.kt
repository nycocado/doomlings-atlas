package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardSet
import dev.nycocado.atlas.compendium.SetsSheet
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The sets are made up in TestCardRepositoryModule: Adorable is alone in "Test Expansion", Altruistic is in "Test Base".
@HiltAndroidTest
class SetFilterTest : AtlasBehaviorTest() {
    private val chosenChip get() = context.getString(R.string.sets_filter_chosen, 1)

    private fun setRow(name: String) = compose.onNode(isToggleable() and hasText(name))

    private fun chooseExpansion() {
        text(R.string.sets_filter).performClick()
        setRow(TEST_EXPANSION_SET).performClick()
        compose.waitForIdle()
    }

    @Test
    fun choosingASetNarrowsTheList() {
        launchPastNotice()
        card("Altruistic").assertIsDisplayed()

        chooseExpansion()

        setRow(TEST_EXPANSION_SET).assertIsOn()
        card("Adorable").assertExists()
        card("Altruistic").assertDoesNotExist()
        compose.onNodeWithText(chosenChip).assertExists()
    }

    @Test
    fun choosingASetWithNoCardOfTheOpenKindOpensTraits() {
        launchPastNotice()
        text(R.string.kind_ages).performClick()
        text(R.string.all_ages).assertExists()

        chooseExpansion()

        text(R.string.all_traits).assertExists()
        text(R.string.kind_ages).assertDoesNotExist()
        card("Adorable").assertExists()
    }

    @Test
    fun theChoiceSurvivesProcessDeath() {
        val scenario = launchPastNotice()
        chooseExpansion()

        killAndRestore(scenario)

        compose.onNodeWithText(chosenChip).assertExists()
        card("Adorable").assertExists()
        card("Altruistic").assertDoesNotExist()
    }

    @Test
    fun theChipSharesTheTitleRowAtItsEnd() {
        launchPastNotice()

        val title = text(R.string.all_traits).getBoundsInRoot()
        val chip = text(R.string.sets_filter).getBoundsInRoot()

        assertTrue(chip.top < title.bottom && title.top < chip.bottom)
        assertTrue(title.right < chip.left)
    }

    // Ten rows are taller than half of the test's window, where a partially expanded sheet would stop.
    @Test
    fun theSheetOpensTallEnoughToShowEverySet() {
        val sets = (1..10).map { CardSet("set-$it", "Test Set $it", 2024) }
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme { SetsSheet(sets, emptySet(), onToggle = {}, onDismiss = {}) }
            }
        }

        sets.forEach { setRow(it.name.orEmpty()).assertIsDisplayed() }
    }

    @Test
    fun theSheetAndTheCompendiumWithSetsChosenAreAccessible() {
        launchPastNotice()
        chooseExpansion()

        assertAccessible()
    }

    @Test
    fun theCardDetailShowsTheSetName() {
        launchPastNotice()

        card("Adorable").performClick()

        compose.onNodeWithText(TEST_EXPANSION_SET).assertIsDisplayed()
    }

    @Test
    fun aFlungSheetGoesOnAtTheFingersSpeed() {
        launchPastNotice()
        text(R.string.sets_filter).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        val handle = button(R.string.close_sets)
        val step = 40f

        handle.performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(0f, step), delayMillis = 16) }
        }
        compose.mainClock.advanceTimeByFrame()
        val lifted = handle.fetchSemanticsNode().positionInRoot.y
        handle.performTouchInput { up() }
        repeat(3) { compose.mainClock.advanceTimeByFrame() }

        val moved = handle.fetchSemanticsNode().positionInRoot.y - lifted
        assertTrue("moved $moved px in three frames, the finger $step in each", moved > 2 * step)
        // Out of sight, it is gone: it doesn't stay over the list taking its taps.
        compose.mainClock.advanceTimeBy(256)
        handle.assertDoesNotExist()
    }

    // Upright the filters are above a dock, on its side beside a rail: two places in the screen.
    @Test
    fun theSheetStaysOpenWhenThePhoneIsTurned() {
        val scenario = launchPastNotice()
        text(R.string.sets_filter).performClick()
        button(R.string.close_sets).assertIsDisplayed()

        turn(scenario, SIDEWAYS)
        button(R.string.close_sets).assertIsDisplayed()

        turn(scenario, UPRIGHT)
        button(R.string.close_sets).assertIsDisplayed()
    }

    @Test
    fun aSheetClosedOnItsSideStaysClosedUpright() {
        val scenario = launchPastNotice()
        text(R.string.sets_filter).performClick()
        turn(scenario, SIDEWAYS)
        button(R.string.close_sets).performClick()
        button(R.string.close_sets).assertDoesNotExist()

        turn(scenario, UPRIGHT)

        button(R.string.close_sets).assertDoesNotExist()
        card("Adorable").assertExists()
    }

    // Upright the open card covers the list, and the sheet with it.
    @Test
    @Config(qualifiers = SIDEWAYS)
    fun aSheetThatACardCoversIsClosedWhenTheCardCloses() {
        val scenario = openTheSheetBesideACard()

        turn(scenario, UPRIGHT)
        button(R.string.close_sets).assertDoesNotExist()
        button(R.string.back).performClick()

        text(R.string.sets_filter).assertIsDisplayed()
        button(R.string.close_sets).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun aSheetThatACardCoversIsClosedWhenThePhoneIsTurnedBack() {
        val scenario = openTheSheetBesideACard()

        turn(scenario, UPRIGHT)
        turn(scenario, SIDEWAYS)

        text(R.string.sets_filter).assertExists()
        detailOf("Adorable").assertExists()
        button(R.string.close_sets).assertDoesNotExist()
    }

    // The list can still take a tap while the card comes over it, or while a back gesture shows it.
    @Test
    fun aSheetOpenedUnderACardIsClosedWhenTheCardCloses() {
        launchPastNotice()
        card("Adorable").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        card("Adorable").performClick()
        compose.mainClock.advanceTimeBy(50)
        detailOf("Adorable").assertExists()
        text(R.string.sets_filter).performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        button(R.string.back).performClick()

        card("Adorable").assertIsDisplayed()
        button(R.string.close_sets).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w900dp-h1200dp-xhdpi")
    fun aSheetStaysOpenWhereTheCardIsStillBesideTheList() {
        val scenario = openTheSheetBesideACard()

        turn(scenario, "w1200dp-h900dp-xhdpi")

        button(R.string.close_sets).assertIsDisplayed()
    }

    private fun openTheSheetBesideACard(): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        text(R.string.sets_filter).performScrollTo().performClick()
        button(R.string.close_sets).assertIsDisplayed()
        return scenario
    }

    private fun turn(
        scenario: ActivityScenario<MainActivity>,
        qualifiers: String,
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        scenario.recreate()
        compose.waitForIdle()
    }
}

private const val UPRIGHT = "w411dp-h891dp-port-xxhdpi"
private const val SIDEWAYS = "w891dp-h411dp-land-xxhdpi"
