package dev.nycocado.atlas

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import java.io.File

// The Score tab and the game's flow, driven like a player. Catastrophe names come from
// assets/doomlings/classic/cards.json.
abstract class ScoreBehaviorTest : AtlasBehaviorTest() {
    protected val gameFile get() = File(context.filesDir, "game.json")

    // Saving writes this file first: a folder in its place makes every save fail.
    protected val blockedSave get() = File(context.filesDir, "game.json.new")

    protected fun openScore() = launchPastNotice().also { button(R.string.dock_score).performClick() }

    protected fun startGame() = button(R.string.new_game).performClick()

    // A player is described by the name first, then what else there is to say.
    protected fun token(name: String): SemanticsNodeInteraction =
        compose.onNode(
            SemanticsMatcher("is the token of $name") { node ->
                node.config
                    .getOrNull(SemanticsProperties.ContentDescription)
                    .orEmpty()
                    .any { it == name || it.startsWith("$name, ") }
            },
        )

    protected val nameField get() = compose.onNode(hasSetTextAction())

    protected fun addPlayer(
        name: String,
        @StringRes color: Int,
    ) {
        button(R.string.add_player).performScrollTo().performClick()
        nameField.performTextInput(name)
        button(color).performClick()
        button(R.string.add).performClick()
    }

    // From a game just started, in a window too short for its controls.
    protected fun askToEndTheGame(scenario: ActivityScenario<MainActivity>) {
        button(R.string.add_player).performScrollTo().performClick()
        nameField.performTextInput("Ana")
        button(R.string.gene_pool_blue).performScrollTo().performClick()
        button(R.string.add).performScrollTo().performClick()
        pressBack(scenario)
        button(R.string.end_game).performScrollTo().performClick()
    }

    // Of the game, or of its summary on the Score tab, where it isn't a button.
    protected fun slot(n: Int) =
        compose.onNode(hasText(context.getString(R.string.catastrophe_slot, n), substring = true))

    // From the end of the list, where no slot is under the button. The header closes on the way, with its back button.
    protected fun openPicker(n: Int) {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        slot(n).performClick()
    }

    protected fun pickCatastrophe(
        n: Int,
        name: String,
    ) {
        openPicker(n)
        // The picker's search, as the grid only holds the cards in sight.
        compose.onNode(hasSetTextAction()).performTextInput(name)
        compose.onNode(described(name)).performClick()
    }

    protected fun SemanticsNodeInteraction.assertDescriptionContains(text: String) =
        assert(hasText(text, substring = true))
}
