package dev.nycocado.atlas

import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.GameStore
import dev.nycocado.atlas.ui.theme.Shadow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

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

        slot(1).assertDescriptionContains("Ice Age")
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

    // With no button at the bottom, as the match step has, for it to sit on.
    @Test
    fun onAnotherStepTheMessageIsClearOfAndroidsBar() {
        showBars(NavigationBarSide.Below)
        openScore()
        startGame()
        blockedSave.mkdirs()

        button(R.string.step_piles).performClick()
        compose.waitForIdle()

        button(R.string.step_piles).assertIsSelected()
        message.assertIsDisplayed()
        assertClearOfBars()
    }

    // Its fade cuts off whatever is drawn outside its bounds, which on this step was all of it.
    @Test
    fun theMessageIsDrawnInItsPlaceAlsoOnItsWayOut() {
        openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        compose.waitForIdle()
        val there = message.getBoundsInRoot()

        compose.mainClock.autoAdvance = false
        message.performClick()
        compose.mainClock.advanceTimeBy(100)

        val leaving = message.getBoundsInRoot()
        assertTrue(leaving.top > there.top && leaving.bottom < button(R.string.build_piles).getBoundsInRoot().top)
        // The message is dark on a light screen: its edge above the text, across the middle.
        val screen = compose.onRoot().captureToImage().toPixelMap()
        val y = with(compose.density) { (leaving.top + 7.dp).roundToPx() }
        val row = (screen.width / 4 until screen.width * 3 / 4).map { screen[it, y].luminance() }
        assertTrue("The message is as light as the screen: ${row.average()}", row.average() < 0.4)
    }

    // Frame by frame, as long as the message takes to come in or to leave.
    private fun staysOver(below: SemanticsNodeInteraction) {
        var seen = 0
        repeat(80) {
            compose.mainClock.advanceTimeByFrame()
            if (compose.onAllNodesWithText(string(R.string.game_not_saved)).fetchSemanticsNodes().isNotEmpty()) {
                seen++
                // With its shadow.
                val end = message.getBoundsInRoot().bottom + Shadow.sticker
                assertTrue("Frame $it: the message ends at $end", end <= below.getBoundsInRoot().top)
            }
        }
        assertTrue(seen > 5)
    }

    @Test
    fun theMessageNeverPassesOverTheButtonNorTheDock() {
        openScore()
        startGame()
        blockedSave.mkdirs()
        button(R.string.add_player).performClick()
        nameField.performTextInput("Ana")
        button(R.string.gene_pool_blue).performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        button(R.string.add).performClick()
        staysOver(button(R.string.build_piles))
        compose.mainClock.autoAdvance = true

        button(R.string.back).performClick()
        message.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        message.performClick()
        staysOver(button(R.string.dock_score))
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        message.assertDoesNotExist()
    }

    @Test
    fun aMessageCutShortByARotationIsSaidAgainAndOneToldIsNot() {
        val scenario = openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        message.assertIsDisplayed()

        scenario.recreate()
        message.assertIsDisplayed()
        waitForTheMessageToLeave()

        scenario.recreate()
        compose.waitForIdle()
        message.assertDoesNotExist()
    }

    @Test
    fun theMessageStaysAsLongAsAndroidsSettingAsksFor() {
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).setNonInteractiveUiTimeout(30_000)
        openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)

        compose.mainClock.advanceTimeBy(25_000)
        message.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(10_000)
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

    // With the largest text on a small phone, where it takes all the room under the open header.
    @Test
    fun theHeaderGivesItsRoomToAMessageThatWouldCoverWhoPlayed() {
        listOf("en", "pt", "es").forEach { language ->
            listOf(320, 360).forEach { width ->
                RuntimeEnvironment.setQualifiers("+$language-w${width}dp-h640dp-xhdpi")
                RuntimeEnvironment.setFontScale(2f)
                val scenario = openScore()
                button(R.string.new_game).performScrollTo()
                blockedSave.mkdirs()
                startGame()
                val title = text(R.string.who_played)

                val end = title.assertIsDisplayed().getBoundsInRoot().bottom
                val top = message.assertIsDisplayed().getBoundsInRoot().top
                assertTrue("$language $width: the title ends at $end, under the message at $top", end < top)

                waitForTheMessageToLeave()
                title.assertIsDisplayed()
                button(R.string.back).assertIsDisplayed()
                scenario.close()
                process.restart()
                gameFile.delete()
                blockedSave.delete()
            }
        }
    }

    // Here the message covers nothing, so it has no say in the header.
    @Test
    fun aHeaderThePlayerClosedStaysClosedAsTheMessageLeaves() {
        openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        message.assertIsDisplayed()
        val open = text(R.string.who_played).getBoundsInRoot().top
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, 200f), endVelocity = 50f, durationMillis = 600)
        }
        val closed = text(R.string.who_played).getBoundsInRoot().top
        assertTrue("$closed isn't above $open", closed < open)

        waitForTheMessageToLeave()

        assertEquals(closed, text(R.string.who_played).getBoundsInRoot().top)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f)
    fun aHeaderThePlayerOpenedAndClosedUnderTheMessageStaysClosed() {
        openScore()
        button(R.string.new_game).performScrollTo()
        blockedSave.mkdirs()
        startGame()
        button(R.string.back).assertIsNotDisplayed()

        dragThePageBy(260f)
        button(R.string.back).assertIsDisplayed()
        dragThePageBy(-200f)
        button(R.string.back).assertIsNotDisplayed()
        waitForTheMessageToLeave()

        button(R.string.back).assertIsNotDisplayed()
    }

    // Beside the title, clear of the message.
    private fun dragThePageBy(pixels: Float) {
        val title = text(R.string.who_played).fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            val from = Offset(12f, if (pixels > 0) title.center.y else title.top - 6f)
            val to = Offset(from.x, (from.y + pixels).coerceIn(1f, height - 1f))
            swipeWithVelocity(from, to, endVelocity = 50f, durationMillis = 600)
        }
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 2f)
    fun theHeaderOpensAgainAlsoWhenTheMessageLeavesWithThePhoneTurned() {
        val scenario = openScore()
        button(R.string.new_game).performScrollTo()
        blockedSave.mkdirs()
        startGame()
        button(R.string.back).assertIsNotDisplayed()

        RuntimeEnvironment.setQualifiers("+w640dp-h320dp")
        scenario.recreate()
        waitForTheMessageToLeave()
        RuntimeEnvironment.setQualifiers("+w320dp-h640dp")
        scenario.recreate()

        button(R.string.back).assertIsDisplayed()
    }

    @Test
    fun theHeaderStaysOpenOverAMessageThatCoversNothingOfWhoPlayed() {
        openScore()
        blockedSave.mkdirs()

        startGame()

        message.assertIsDisplayed()
        button(R.string.back).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h560dp-xxhdpi")
    fun theMatchListEndsClearOfTheMessage() {
        openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        message.assertIsDisplayed()

        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }

        assertTrue(slot(3).getBoundsInRoot().bottom < message.getBoundsInRoot().top)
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
