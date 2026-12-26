package dev.nycocado.atlas

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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
        button(color).performScrollTo().performClick()
        button(R.string.add).performScrollTo().performClick()
    }

    protected fun slot(n: Int) =
        compose.onNode(hasContentDescription(context.getString(R.string.catastrophe_slot, n), substring = true))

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
        compose.onNodeWithContentDescription(name).performClick()
    }

    protected fun SemanticsNodeInteraction.assertContentDescriptionContains(text: String) =
        assert(hasContentDescription(text, substring = true))
}
