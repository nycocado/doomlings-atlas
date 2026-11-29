package dev.nycocado.atlas

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.SavedGame
import dev.nycocado.atlas.scoring.SavedPlayer
import dev.nycocado.atlas.scoring.scoredSets
import dev.nycocado.atlas.ui.component.pointsText
import org.junit.Test
import java.io.File

// Catastrophe names from assets/doomlings/classic/cards.json; the Classic set is "Test Base" in the test data.
@HiltAndroidTest
class GameMatchTest : AtlasBehaviorTest() {
    private fun openScore() = launchPastNotice().also { button(R.string.dock_score).performClick() }

    private fun startGame() = text(R.string.start_game).performClick()

    private fun token(name: String): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription("$name,", substring = true))

    private fun genePool(
        @StringRes color: Int,
    ) = button(color)

    private fun addPlayer(
        name: String,
        @StringRes color: Int,
    ) {
        button(R.string.add_player).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput(name)
        genePool(color).performClick()
        text(R.string.save).performClick()
    }

    private fun slot(n: Int) =
        compose.onNode(hasContentDescription(context.getString(R.string.catastrophe_slot, n), substring = true))

    private fun pickCatastrophe(
        n: Int,
        name: String,
    ) {
        slot(n).performScrollTo().performClick()
        compose.onNodeWithText(name).performClick()
    }

    @Test
    fun withNoGameItOffersToStartOne() {
        openScore()

        text(R.string.start_game).assertIsDisplayed()
        assertAccessible()
    }

    @Test
    fun startingAGameShowsTheMatchStep() {
        openScore()
        startGame()

        button(R.string.step_match).assertIsSelected()
        button(R.string.step_piles).assertIsDisplayed()
        button(R.string.step_result).assertIsDisplayed()
        button(R.string.add_player).assertIsDisplayed()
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
    }

    @Test
    fun playersAreAddedRenamedAndRemoved() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_pink)

        token("Ana").assertIsDisplayed()
        token("Bruno").assertIsDisplayed()

        token("Ana").performClick()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("Carla")
        text(R.string.save).performClick()
        token("Carla").assertIsDisplayed()
        token("Ana").assertDoesNotExist()

        token("Bruno").performClick()
        text(R.string.remove_player).performClick()
        token("Bruno").assertDoesNotExist()
        assertAccessible()
    }

    @Test
    fun eachGenePoolCardGoesToOnePlayer() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)

        button(R.string.add_player).performClick()
        genePool(R.string.gene_pool_blue).assertDoesNotExist()
        genePool(R.string.gene_pool_black).assertIsDisplayed()
        text(R.string.cancel).performClick()

        token("Ana").performClick()
        genePool(R.string.gene_pool_blue).assertIsSelected()
        genePool(R.string.gene_pool_green).performClick()
        text(R.string.save).performClick()

        button(R.string.add_player).performClick()
        genePool(R.string.gene_pool_blue).assertIsDisplayed()
        genePool(R.string.gene_pool_green).assertDoesNotExist()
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

        // A catastrophe comes up once in a game.
        slot(1).performClick()
        compose.onNodeWithText("Grey Goo").assertDoesNotExist()
        assertAccessible()
    }

    @Test
    fun eachPlayerShowsTheirLiveScore() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_pink)
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        pickCatastrophe(3, "The Big One")

        // The Big One: −2 for each of the 4 colors missing from an empty pile.
        val score = context.resources.pointsText(-8)
        token("Ana").assertContentDescriptionContains(score)
        token("Bruno").assertContentDescriptionContains(score)
    }

    @Test
    fun startingANewGameAsksFirstThenReplacesIt() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)

        text(R.string.new_game).performScrollTo().performClick()
        text(R.string.cancel).performClick()
        token("Ana").assertIsDisplayed()

        text(R.string.new_game).performScrollTo().performClick()
        text(R.string.replace_game).performClick()
        token("Ana").assertDoesNotExist()
        button(R.string.add_player).assertIsDisplayed()
    }

    @Test
    fun theGameSurvivesRecreation() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        pickCatastrophe(1, "Ice Age")

        scenario.recreate()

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

        openScore()

        token("Ana").assertIsDisplayed()
    }

    @Test
    fun theNoticeNamesTheSetsWhoseScoringIsDone() {
        openScore()
        startGame()

        // Classic is the only set scored so far, and the test data calls it Test Base.
        check(scoredSets == setOf("classic"))
        val notice = compose.onNode(hasText(TEST_BASE_SET, substring = true))
        notice.performScrollTo().assertIsDisplayed()
        compose.onNode(hasText(TEST_EXPANSION_SET, substring = true)).assertDoesNotExist()
    }

    @Test
    fun aNewGameClosesTheOldGamesEditor() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").performClick()

        text(R.string.new_game).performScrollTo().performClick()
        assertAccessible()
        text(R.string.replace_game).performClick()

        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        button(R.string.add_player).performClick()
        compose.onNode(hasSetTextAction()).assert(hasText("Ana", substring = true).not())
        genePool(R.string.gene_pool_blue).assertIsDisplayed()
    }

    @Test
    fun theEditorTakesTheFocusOnTheName() {
        openScore()
        startGame()
        button(R.string.add_player).performClick()

        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertAccessible()
    }

    @Test
    fun aPlayerWhoseCardLeftTheDataCanStillBeRemoved() {
        val game =
            SavedGame(
                listOf(
                    SavedPlayer("Ana", "classic/gene-pools/retired"),
                    SavedPlayer("Bruno", "classic/gene-pools/blue"),
                ),
            )
        File(context.filesDir, "game.json").writeText(game.encode())
        openScore()

        token("Ana").performClick()
        text(R.string.remove_player).performClick()

        token("Ana").assertDoesNotExist()
        token("Bruno").assertIsDisplayed()
    }

    @Test
    fun catastrophesGoByTheirNameInTheCardLanguage() {
        context
            .getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(CARD_LANGUAGE, "pt")
            .commit()
        openScore()
        startGame()

        pickCatastrophe(1, "Era Glacial")

        slot(1).assertContentDescriptionContains("Era Glacial")
    }

    private fun SemanticsNodeInteraction.assertContentDescriptionContains(text: String) =
        assert(hasContentDescription(text, substring = true))
}
