package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.GameStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.NavigationBarSide

// What the player sees of a game that can't be saved, or read back.
@HiltAndroidTest
class SaveFailureTest : ScoreBehaviorTest() {
    private val message get() = text(R.string.game_not_saved)

    // Longer than a message stays.
    private fun waitForTheMessageToLeave() {
        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
        message.assertDoesNotExist()
    }

    private val savedNames get() = GameStore(gameFile).load()?.players?.map { it.name }

    @Test
    fun aFailedSaveIsSaidOnceUntilASaveWorksAgain() {
        openScore()
        startGame()
        blockedSave.mkdirs()

        addPlayer("Ana", R.string.gene_pool_blue)
        message.assertIsDisplayed()
        waitForTheMessageToLeave()

        addPlayer("Bruno", R.string.gene_pool_pink)
        compose.waitForIdle()
        message.assertDoesNotExist()

        // The next change saves the whole game.
        blockedSave.delete()
        addPlayer("Carla", R.string.gene_pool_green)
        compose.waitForIdle()
        assertEquals(listOf("Ana", "Bruno", "Carla"), savedNames)
        message.assertDoesNotExist()

        blockedSave.mkdirs()
        addPlayer("Davi", R.string.gene_pool_black)
        message.assertIsDisplayed()
    }

    @Test
    fun aGameThatCantBeSavedFromTheStartSaysSoOverItsOwnScreen() {
        openScore()
        blockedSave.mkdirs()

        startGame()

        button(R.string.step_match).assertIsSelected()
        message.assertIsDisplayed()
        val button = button(R.string.build_piles).getBoundsInRoot()
        assertTrue(message.getBoundsInRoot().bottom < button.top)
    }

    @Test
    fun aPickThatCantBeSavedIsSaidBackInTheGame() {
        openScore()
        startGame()
        blockedSave.mkdirs()

        pickCatastrophe(1, "Ice Age")

        slot(1).assertContentDescriptionContains("Ice Age")
        message.assertIsDisplayed()
    }

    @Test
    fun aMessageCutShortByLeavingTheGameIsSaidOnTheScoreTab() {
        showBars(NavigationBarSide.Below)
        openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        message.assertIsDisplayed()
        assertClearOfBars()

        button(R.string.back).performClick()

        text(R.string.game_in_progress).assertIsDisplayed()
        message.assertIsDisplayed()
        assertTrue(message.getBoundsInRoot().bottom < button(R.string.dock_score).getBoundsInRoot().top)
        assertClearOfBars()
        waitForTheMessageToLeave()

        button(R.string.continue_game).performClick()
        compose.waitForIdle()
        message.assertDoesNotExist()
    }

    @Test
    fun aTapOnTheMessageOnlyClosesItAndItCountsAsTold() {
        val scenario = openScore()
        startGame()
        pickCatastrophe(1, "Ice Age")
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)

        message.performTouchInput { click() }
        compose.waitForIdle()

        message.assertDoesNotExist()
        // Neither the picker nor a sheet opened from what was under it.
        nameField.assertDoesNotExist()
        button(R.string.step_match).assertIsSelected()
        pressBack(scenario)
        text(R.string.game_in_progress).assertIsDisplayed()
        message.assertDoesNotExist()
    }

    @Test
    fun aMessageBehindASheetWaitsUntilItCloses() {
        val scenario = openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        message.assertIsDisplayed()

        token("Ana").performClick()
        compose.waitForIdle()
        waitForTheMessageToLeave()
        pressBack(scenario)

        message.assertIsDisplayed()
        waitForTheMessageToLeave()
    }

    @Test
    fun aMessageBehindAQuestionWaitsUntilItIsAnswered() {
        openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        button(R.string.back).performClick()
        message.assertIsDisplayed()

        button(R.string.end_game).performClick()
        compose.waitForIdle()
        waitForTheMessageToLeave()
        text(R.string.cancel).performClick()

        message.assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h560dp-xxhdpi")
    fun theScoreTabsPageEndsClearOfTheMessage() {
        openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        button(R.string.back).performClick()
        message.assertIsDisplayed()

        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }

        val end = button(R.string.end_game).getBoundsInRoot()
        assertTrue(end.bottom < message.getBoundsInRoot().top)
    }

    @Test
    fun aGameThatNoLongerReadsLeadsBackToTheScoreTab() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        compose.waitForIdle()
        gameFile.writeText("not a game")

        val restored = killAndRestore(scenario)

        button(R.string.new_game).assertIsDisplayed()
        button(R.string.dock_score).assertIsSelected()
        pressBack { restored.dispatchKeyEvent(it) }
        button(R.string.dock_cards).assertIsSelected()
    }

    @Test
    fun aGameThatNoLongerReadsLeadsBackFromThePickerToo() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        openPicker(2)
        compose.waitForIdle()
        gameFile.delete()

        killAndRestore(scenario)

        button(R.string.new_game).assertIsDisplayed()
    }
}
