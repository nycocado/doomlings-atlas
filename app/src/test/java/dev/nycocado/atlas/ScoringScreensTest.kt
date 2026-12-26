package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.GameScreen
import dev.nycocado.atlas.scoring.GameViewModel
import dev.nycocado.atlas.scoring.ScoreHomeScreen
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Test
import org.robolectric.annotation.Config

// Two scoring screens side by side, each with a ViewModel of its own, as when a screen gets one scoped to it.
@HiltAndroidTest
@Config(qualifiers = "w1280dp-h800dp-xhdpi")
class ScoringScreensTest : AtlasBehaviorTest() {
    @Test
    fun screensWithViewModelsOfTheirOwnShowOneGameAndOneStep() {
        launchPastNotice().onActivity { activity ->
            fun viewModel() =
                ViewModelProvider(
                    ViewModelStore(),
                    activity.defaultViewModelProviderFactory,
                    activity.defaultViewModelCreationExtras,
                )[GameViewModel::class.java]
            val home = viewModel()
            val game = viewModel()
            check(home !== game)
            activity.setContent {
                AtlasTheme {
                    Row {
                        Box(Modifier.weight(1f)) {
                            ScoreHomeScreen(home, 1f, false, {}, {}, {}, { true })
                        }
                        Box(Modifier.weight(1f)) {
                            GameScreen(game, {}, {}, { true })
                        }
                    }
                }
            }
        }

        // Started in the home, it shows in the game.
        button(R.string.new_game).performClick()
        button(R.string.step_match).assertIsSelected()

        // Changed in the game, it shows in the home.
        button(R.string.add_player).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Ana")
        button(R.string.gene_pool_blue).performClick()
        button(R.string.add).performClick()
        val ana = context.getString(R.string.gene_pool_blue).let { "Ana, $it" }
        compose.onAllNodesWithContentDescription(ana).assertCountEquals(2)

        button(R.string.step_result).performClick()
        val result = context.getString(R.string.game_progress, 3, 3, string(R.string.step_result))
        compose.onNodeWithText(result).assertIsDisplayed()
    }
}
