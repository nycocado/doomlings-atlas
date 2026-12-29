package dev.nycocado.atlas

import android.os.SystemClock
import android.view.KeyEvent
import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_ENTER
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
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

    // Enter, held since before this opened: Android goes on repeating it, to whatever has the focus by then.
    protected fun SemanticsNodeInteraction.letGoOfEnter() {
        requestFocus()
        val view = (fetchSemanticsNode().root as ViewRootForTest).view
        compose.runOnIdle {
            val down = SystemClock.uptimeMillis()
            (10..14).forEach { view.dispatchKeyEvent(KeyEvent(down, down, ACTION_DOWN, KEYCODE_ENTER, it)) }
            view.dispatchKeyEvent(KeyEvent(down, down, ACTION_UP, KEYCODE_ENTER, 0))
        }
        compose.waitForIdle()
    }

    // As far apart as a double tap can be, or close together.
    protected fun SemanticsNodeInteraction.tapTwice(apart: Long) =
        tapTwiceAt(fetchSemanticsNode().boundsInRoot.center, apart)

    // The second one falls where the sheet was, once it is gone.
    protected fun SemanticsNodeInteraction.tapTwiceInASheet(x: Float = 0.5f) {
        val inIt = fetchSemanticsNode().size.let { Offset(it.width * x, it.height / 2f) }
        val at = fetchSemanticsNode().positionOnScreen + inIt
        compose.mainClock.autoAdvance = false
        performTouchInput {
            down(inIt)
            advanceEventTime(30)
            up()
        }
        compose.mainClock.advanceTimeBy(120)
        assertDoesNotExist()
        compose.onNode(isRoot()).performTouchInput {
            down(at)
            advanceEventTime(30)
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    protected fun tapTwiceAt(
        at: Offset,
        apart: Long,
    ) {
        compose.mainClock.autoAdvance = false
        repeat(2) {
            compose.onAllNodes(isRoot()).onFirst().performTouchInput {
                down(at)
                advanceEventTime(30)
                up()
            }
            compose.mainClock.advanceTimeBy(apart)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    protected fun SemanticsNodeInteraction.assertDescriptionContains(text: String) =
        assert(hasText(text, substring = true))
}
