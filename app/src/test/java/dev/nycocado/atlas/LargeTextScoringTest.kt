package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The smallest phone on its side, with the text at Android's largest.
@HiltAndroidTest
@Config(qualifiers = "pt-w640dp-h360dp-land-xhdpi")
class LargeTextScoringTest : ScoreBehaviorTest() {
    @Before
    fun largestText() = RuntimeEnvironment.setFontScale(2f)

    private fun openGame() =
        openScore().also {
            button(R.string.new_game).performScrollTo()
            startGame()
        }

    @Test
    fun theQuestionKeepsTheButtonThatEndsTheGameInReach() {
        val scenario = openGame()
        button(R.string.add_player).performScrollTo().performClick()
        nameField.performTextInput("Ana")
        // The sheet scrolls to them in a window this short.
        button(R.string.gene_pool_blue).performScrollTo().performClick()
        button(R.string.add).performScrollTo().performClick()
        pressBack(scenario)
        button(R.string.end_game).performScrollTo().performClick()

        val end = text(R.string.replace_game).assertIsDisplayed()
        assertTrue("${end.getBoundsInRoot()} is cut", end.getBoundsInRoot().height >= 48.dp)
        // The warning comes last in the question, so all of it has to show beside the button.
        val layouts = mutableListOf<TextLayoutResult>()
        val question = text(R.string.replace_game_question)
        question.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val shown = with(compose.density) { question.getBoundsInRoot().height.toPx() }
        assertTrue("$shown px show of ${layouts.single().size.height}", shown >= layouts.single().size.height - 1)
        end.performClick()

        text(R.string.replace_game_question).assertDoesNotExist()
        button(R.string.step_match).assertIsDisplayed()
    }

    @Test
    fun theButtonToThePilesComesAtTheEndOfTheListInsteadOfOverIt() {
        openGame()
        button(R.string.build_piles).assertIsNotDisplayed()

        button(R.string.build_piles).performScrollTo().performClick()

        button(R.string.step_piles).assertIsDisplayed()
    }
}
