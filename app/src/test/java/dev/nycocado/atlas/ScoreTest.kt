package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.width
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.SavedGame
import dev.nycocado.atlas.scoring.scoredSets
import dev.nycocado.atlas.ui.component.pointsText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

// The Score tab of the dock and the game's flow pushed over it. Catastrophe names from
// assets/doomlings/classic/cards.json; the Classic set is "Test Base" in the test data.
@HiltAndroidTest
class ScoreTest : AtlasBehaviorTest() {
    private fun openScore() = launchPastNotice().also { button(R.string.dock_score).performClick() }

    private fun startGame() = button(R.string.new_game).performClick()

    private fun token(name: String): SemanticsNodeInteraction = compose.onNodeWithContentDescription(name)

    private val nameField get() = compose.onNode(hasSetTextAction())

    private fun addPlayer(
        name: String,
        @StringRes color: Int,
    ) {
        button(R.string.add_player).performScrollTo().performClick()
        nameField.performTextInput(name)
        button(color).performClick()
        button(R.string.add).performClick()
    }

    private fun slot(n: Int) =
        compose.onNode(hasContentDescription(context.getString(R.string.catastrophe_slot, n), substring = true))

    private fun pickCatastrophe(
        n: Int,
        name: String,
    ) {
        slot(n).performScrollTo().performClick()
        // The picker's search, as the grid only holds the cards in sight.
        compose.onNode(hasSetTextAction()).performTextInput(name)
        compose.onNodeWithContentDescription(name).performClick()
    }

    @Test
    fun scoreIsADockTabThatInvitesToCountAGame() {
        openScore()

        button(R.string.dock_score).assertIsSelected()
        button(R.string.dock_cards).assertIsNotSelected()
        button(R.string.new_game).assertIsDisplayed()
        assertAccessible()

        button(R.string.dock_cards).performClick()
        button(R.string.dock_cards).assertIsSelected()
        card("Altruistic").assertIsDisplayed()
    }

    @Test
    fun backFromTheScoreTabGoesToTheCards() {
        val scenario = openScore()

        pressBack(scenario)

        button(R.string.dock_cards).assertIsSelected()
        card("Altruistic").assertIsDisplayed()
    }

    @Test
    fun quickTapsOnTheTabsEndOnTheLastOneTapped() {
        launchPastNotice()

        tapQuickly(R.string.dock_score, R.string.dock_cards)
        button(R.string.dock_cards).assertIsSelected()
        card("Altruistic").assertIsDisplayed()

        tapQuickly(R.string.dock_score, R.string.dock_cards, R.string.dock_score)
        button(R.string.dock_score).assertIsSelected()
        button(R.string.new_game).assertIsDisplayed()

        tapQuickly(R.string.dock_cards, R.string.dock_score)
        button(R.string.dock_score).assertIsSelected()
        button(R.string.new_game).assertIsDisplayed()
    }

    // Each tap lands while the screens still change for the one before.
    private fun tapQuickly(
        @StringRes vararg tabs: Int,
    ) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        tabs.forEach {
            // Both screens draw the dock at the same place while they change: the touch goes to the one on top.
            compose.onAllNodesWithContentDescription(string(it)).onFirst().performClick()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    fun aNewGameOpensTheMatchStep() {
        openScore()
        startGame()

        button(R.string.step_match).assertIsSelected()
        button(R.string.step_piles).assertIsDisplayed()
        button(R.string.step_result).assertIsDisplayed()
        button(R.string.add_player).assertIsDisplayed()
        // The flow is full screen: no dock.
        button(R.string.dock_score).assertDoesNotExist()
        assertAccessible()
    }

    @Test
    fun stepsCanBeTappedInAnyOrder() {
        openScore()
        startGame()

        button(R.string.step_result).performClick()
        button(R.string.step_result).assertIsSelected()
        button(R.string.step_match).performClick()
        button(R.string.step_match).assertIsSelected()
        button(R.string.build_piles).performClick()
        button(R.string.step_piles).assertIsSelected()
    }

    @Test
    fun theSummaryShowsEachTimeTheTabOpens() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)

        button(R.string.back).performClick()
        text(R.string.game_in_progress).assertIsDisplayed()
        token("Ana").assertIsDisplayed()
        assertAccessible()

        button(R.string.dock_cards).performClick()
        button(R.string.dock_score).performClick()
        text(R.string.game_in_progress).assertIsDisplayed()

        button(R.string.continue_game).performClick()
        button(R.string.step_match).assertIsSelected()
        pressBack(scenario)
        text(R.string.game_in_progress).assertIsDisplayed()
    }

    @Test
    fun aGameLeftWithoutPlayersOrCatastrophesIsNoGame() {
        openScore().use {
            startGame()
            button(R.string.back).performClick()

            button(R.string.new_game).assertIsDisplayed()
            text(R.string.game_in_progress).assertDoesNotExist()
            compose.waitForIdle()
        }
        process.restart()

        openScore()

        button(R.string.new_game).assertIsDisplayed()
        text(R.string.game_in_progress).assertDoesNotExist()
    }

    @Test
    fun endingTheGameAsksFirstThenStartsAnother() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        button(R.string.back).performClick()

        button(R.string.end_game).performClick()
        text(R.string.replace_game_question).assertIsDisplayed()
        assertAccessible()
        text(R.string.cancel).performClick()
        token("Ana").assertIsDisplayed()

        button(R.string.end_game).performClick()
        text(R.string.replace_game).performClick()
        button(R.string.step_match).assertIsSelected()
        token("Ana").assertDoesNotExist()
    }

    @Test
    fun playersAreAddedEditedAndRemovedInASheet() {
        openScore()
        startGame()

        button(R.string.add_player).performClick()
        text(R.string.new_player).assertIsDisplayed()
        nameField.assertIsFocused()
        button(R.string.add).assertIsNotEnabled()
        assertAccessible()
        nameField.performTextInput("Ana")
        button(R.string.gene_pool_blue).performClick()
        button(R.string.add).assertIsEnabled().performClick()
        addPlayer("Bruno", R.string.gene_pool_pink)

        token("Ana").assertIsDisplayed()
        token("Bruno").assertIsDisplayed()

        token("Ana").performClick()
        text(R.string.edit_player).assertIsDisplayed()
        nameField.assertIsNotFocused()
        button(R.string.gene_pool_blue).assertIsSelected()
        nameField.performTextClearance()
        nameField.performTextInput("Carla")
        button(R.string.save).performClick()
        token("Carla").assertIsDisplayed()
        token("Ana").assertDoesNotExist()

        token("Bruno").performClick()
        compose.onNode(hasText(context.getString(R.string.remove_player, "Bruno"))).performClick()
        token("Bruno").assertDoesNotExist()
        token("Carla").assertIsDisplayed()
    }

    @Test
    fun eachGenePoolCardGoesToOnePlayer() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)

        button(R.string.add_player).performClick()
        val taken = context.getString(R.string.gene_pool_taken, string(R.string.gene_pool_blue), "Ana")
        compose.onNodeWithContentDescription(taken).assertIsNotEnabled()
        button(R.string.gene_pool_black).assertIsEnabled()
    }

    @Test
    fun aGameHoldsTwoToSixPlayers() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        text(R.string.at_least_two_players).assertIsDisplayed()

        addPlayer("Bruno", R.string.gene_pool_black)
        text(R.string.at_least_two_players).assertDoesNotExist()
        addPlayer("Carla", R.string.gene_pool_rainbow)
        addPlayer("Davi", R.string.gene_pool_pink)
        addPlayer("Eva", R.string.gene_pool_green)
        addPlayer("Fábio", R.string.gene_pool_orange)

        button(R.string.add_player).assertDoesNotExist()
    }

    @Test
    fun threeCatastrophesArePickedInOrderAndTheThirdEndsTheGame() {
        openScore()
        startGame()
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        pickCatastrophe(3, "The Big One")

        slot(1).assertContentDescriptionContains("Ice Age")
        slot(2).assertContentDescriptionContains("Grey Goo")
        slot(3).assertContentDescriptionContains("The Big One")
        slot(3).assertContentDescriptionContains(string(R.string.worlds_end))
    }

    @Test
    fun thePickerMarksTheCardsOtherSlotsHave() {
        openScore()
        startGame()
        pickCatastrophe(1, "Ice Age")

        slot(2).performScrollTo().performClick()
        text(R.string.search_catastrophe).assertIsDisplayed()
        val first = string(R.string.ordinal_1)
        compose
            .onNodeWithContentDescription(context.getString(R.string.catastrophe_taken, "Ice Age", first))
            .assertIsNotEnabled()
        assertAccessible()

        // The slot's own card can be picked again.
        button(R.string.back).performClick()
        slot(1).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Ice Age").assertIsEnabled()
    }

    @Test
    fun theMatchStepShowsNoScores() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_pink)
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        pickCatastrophe(3, "The Big One")

        // The Big One would make it −8 each with empty piles.
        compose.onNode(hasText(context.resources.pointsText(-8), substring = true)).assertDoesNotExist()
        compose.onNode(hasContentDescription(context.resources.pointsText(-8), substring = true)).assertDoesNotExist()
    }

    @Test
    fun theGameSurvivesProcessDeath() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        pickCatastrophe(1, "Ice Age")

        killAndRestore(scenario)

        token("Ana").assertIsDisplayed()
        slot(1).assertContentDescriptionContains("Ice Age")
    }

    @Test
    fun theGameIsReadBackAfterTheAppRestarts() {
        openScore().use {
            startGame()
            addPlayer("Ana", R.string.gene_pool_blue)
            compose.waitForIdle()
        }
        process.restart()

        openScore()

        text(R.string.game_in_progress).assertIsDisplayed()
        token("Ana").assertIsDisplayed()
    }

    @Test
    fun theNoticeNamesTheSetsWhoseScoringIsDone() {
        openScore()
        compose.onNode(hasText(TEST_BASE_SET, substring = true)).assertIsDisplayed()
        startGame()

        // Classic is the only set scored so far, and the test data calls it Test Base.
        check(scoredSets == setOf("classic"))
        compose.onNode(hasText(TEST_BASE_SET, substring = true)).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(TEST_EXPANSION_SET, substring = true)).assertDoesNotExist()
    }

    @Test
    fun aPlayerWhoseCardLeftTheDataCanStillBeRemoved() {
        val game =
            SavedGame()
                .withPlayer("Ana", "classic/gene-pools/retired")
                .withPlayer("Bruno", "classic/gene-pools/blue")
        File(context.filesDir, "game.json").writeText(game.encode())
        openScore()
        button(R.string.continue_game).performClick()

        token("Ana").performClick()
        compose.onNode(hasText(context.getString(R.string.remove_player, "Ana"))).performClick()

        token("Ana").assertDoesNotExist()
        token("Bruno").assertIsDisplayed()
    }

    @Test
    fun catastrophesGoByTheirNameInTheCardLanguage() {
        useCardLanguage("pt")
        openScore()
        startGame()

        pickCatastrophe(1, "Era Glacial")

        slot(1).assertContentDescriptionContains("Era Glacial")
    }

    @Test
    fun aCancelledBackGestureOnANewGameKeepsIt() {
        val scenario = openScore()
        startGame()
        compose.waitForIdle()

        scenario.onActivity {
            val back = it.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0.1f, 0.5f, 0.2f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(0.3f, 0.5f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
        scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").assertIsDisplayed()
    }

    @Test
    fun theBackGestureMovesTheGameAsFarAsTheFinger() {
        val scenario = openScore()
        startGame()
        compose.waitForIdle()
        val title = text(R.string.game_title)
        val before = title.getBoundsInRoot().left

        scenario.onActivity {
            val back = it.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0f, 0.5f, 0f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(0.1f, 0.5f, 0.1f, BackEventCompat.EDGE_LEFT))
        }

        val moved = title.getBoundsInRoot().left - before
        val width = compose.onRoot().getBoundsInRoot().width
        assertEquals(0.1f, moved / width, 0.02f)
    }

    @Test
    fun thePickerFindsACardByItsPrintedNameAndWithoutAccents() {
        useCardLanguage("pt")
        openScore()
        startGame()
        slot(1).performClick()

        compose.onNode(hasSetTextAction()).performTextInput("Ice Age")
        compose.onNodeWithContentDescription("Era Glacial").assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("extincao")
        compose.onNodeWithContentDescription("Extinção em Massa").assertIsDisplayed()
    }

    @Test
    fun aQuickSecondTapInThePickerKeepsTheFirstPick() {
        openScore()
        startGame()
        slot(1).performClick()
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("AI Takeover").performClick()
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithContentDescription("Deus Ex Machina").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        slot(1).assertContentDescriptionContains("AI Takeover")
    }

    @Test
    fun thePickerSurvivesProcessDeath() {
        val scenario = openScore()
        startGame()
        slot(2).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Grey")
        compose.waitForIdle()

        killAndRestore(scenario)

        text(R.string.search_catastrophe).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertTextEquals("Grey")
        compose.onNodeWithContentDescription("Grey Goo").assertIsDisplayed()
    }

    @Test
    fun theOpenSheetSurvivesProcessDeath() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").performClick()
        nameField.performTextClearance()
        nameField.performTextInput("Anabel")
        button(R.string.gene_pool_green).performClick()
        compose.waitForIdle()

        killAndRestore(scenario)

        text(R.string.edit_player).assertIsDisplayed()
        nameField.assertTextEquals("Anabel")
        button(R.string.gene_pool_green).assertIsSelected()
        assertAccessible()
    }

    @Test
    fun theConfirmationSurvivesProcessDeath() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        button(R.string.back).performClick()
        button(R.string.end_game).performClick()

        killAndRestore(scenario)

        text(R.string.replace_game_question).assertIsDisplayed()
    }

    @Test
    fun theStepSurvivesProcessDeath() {
        val scenario = openScore()
        startGame()
        button(R.string.step_result).performClick()

        killAndRestore(scenario)

        button(R.string.step_result).assertIsSelected()
    }

    @Test
    fun theStepIsThereAfterThePlayerClosesTheApp() {
        openScore().use {
            startGame()
            addPlayer("Ana", R.string.gene_pool_blue)
            button(R.string.step_result).performClick()
            compose.waitForIdle()
        }
        process.restart()

        openScore()
        button(R.string.continue_game).performClick()

        button(R.string.step_result).assertIsSelected()
    }

    @Test
    fun aSaveThatFailsKeepsTheGameOnScreen() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        // Saving writes this file first: a folder in its place makes every save fail.
        File(context.filesDir, "game.json.new").mkdirs()

        addPlayer("Bruno", R.string.gene_pool_pink)
        token("Ana").performClick()
        compose.onNode(hasText(context.getString(R.string.remove_player, "Ana"))).performClick()

        token("Bruno").assertIsDisplayed()
        token("Ana").assertDoesNotExist()
    }

    @Test
    fun theCompendiumAndTheScoringScreensReadTheCardsOnce() {
        cardDecodings = 0
        val scenario = openScore()
        startGame()
        slot(1).performClick()
        compose.onNodeWithContentDescription("AI Takeover").assertIsDisplayed()

        scenario.recreate()
        compose.onNodeWithContentDescription("AI Takeover").assertIsDisplayed()

        assertEquals(1, cardDecodings)
    }

    @Test
    fun aFilledMatchIsAccessible() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_pink)
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        pickCatastrophe(3, "The Big One")

        assertAccessible()
        token("Bruno").performClick()
        text(R.string.edit_player).assertIsDisplayed()
        assertAccessible()
    }

    private fun SemanticsNodeInteraction.assertContentDescriptionContains(text: String) =
        assert(hasContentDescription(text, substring = true))
}
