package dev.nycocado.atlas

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.SavedGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

private const val PHONE = "w411dp-h891dp-xhdpi"

// The activity made again, or the app closed by Android, while a sheet slides away.
@HiltAndroidTest
class ClosingSheetTest : WideScoreTest() {
    private val five = names.take(5)
    private val fernanda = names[3]

    // How long after the press, the sheet still there.
    private val moments = listOf(0L, 50L, 200L)

    private val interruptions =
        listOf<(ActivityScenario<MainActivity>) -> Unit>({ it.recreate() }, { killAndRestore(it) })

    private fun saved() = SavedGame.decode(gameFile.readText())!!.players.map { it.name }

    private fun pressBackOnTheSheet() {
        val sheet = ShadowDialog.getLatestDialog()
        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach {
            sheet.dispatchKeyEvent(KeyEvent(it, KeyEvent.KEYCODE_BACK))
        }
    }

    private fun dragAway(label: Int) =
        button(label).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 80f), delayMillis = 16) }
            up()
        }

    private fun eachTime(
        open: () -> ActivityScenario<MainActivity>,
        press: () -> Unit,
        check: (String) -> Unit,
    ) = moments.forEach { moment ->
        interruptions.forEachIndexed { i, interrupt ->
            val scenario = open()
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            press()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(moment)

            interrupt(scenario)

            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            check("after $moment ms, ${if (i == 0) "made again" else "closed"}")
            startOver()
        }
    }

    private fun openTheSheet(name: String): ActivityScenario<MainActivity> =
        openGame(PHONE, 5).also { token(name).performClick() }

    // With the clock held, the sheet's window needs the screen to settle to start.
    private fun openHalfway() {
        token(fernanda).performClick()
        val top = { button(R.string.cancel).fetchSemanticsNode().positionInRoot.y }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        val start = top()
        var frames = 0
        while (top() > start - 100 && frames++ < 30) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        assertTrue("from $start to ${top()}", top() < start)
    }

    private fun assertNoSheet() = nameField.assertDoesNotExist()

    @Test
    fun saveSavesAndTheSheetDoesntComeBack() =
        eachTime(
            { openTheSheet(fernanda).also { nameField.performTextReplacement("Zoe") } },
            { button(R.string.save).performClick() },
        ) {
            assertNoSheet()
            assertEquals(it, five.map { name -> if (name == fernanda) "Zoe" else name }, saved())
            text(R.string.next_to_the_left).assertIsDisplayed()
        }

    @Test
    fun aNewPlayerIsAddedOnce() =
        eachTime(
            {
                openGame(PHONE, 4).also {
                    button(R.string.add_player).performClick()
                    nameField.performTextInput("Zoe")
                    button(R.string.gene_pool_rainbow).performClick()
                }
            },
            { button(R.string.add).performClick() },
        ) {
            assertNoSheet()
            assertEquals(it, names.take(4) + "Zoe", saved())
        }

    @Test
    fun removeRemovesAndTheSheetDoesntComeBack() =
        eachTime(
            { openTheSheet(fernanda) },
            { compose.onNode(hasText(context.getString(R.string.remove_player, fernanda))).performClick() },
        ) {
            assertNoSheet()
            assertEquals(it, five - fernanda, saved())
        }

    @Test
    fun changeSeatSavesAndTheTableAsksForTheSeat() =
        eachTime(
            { openTheSheet(fernanda).also { nameField.performTextReplacement("Zoe") } },
            { button(R.string.change_seat).performClick() },
        ) {
            assertNoSheet()
            text(R.string.tap_new_seat).assertIsDisplayed()
            compose.mainClock.advanceTimeBy(400)
            token(names[1]).performClick()
            assertEquals(it, listOf(names[0], "Zoe", names[1], names[2], names[4]), saved())
        }

    @Test
    fun aSheetDismissedDoesntComeBack() =
        listOf(
            { button(R.string.cancel).performClick() },
            { dragAway(R.string.cancel) },
            ::pressBackOnTheSheet,
        ).forEach { dismiss ->
            eachTime({ openTheSheet(fernanda).also { nameField.performTextReplacement("Zoe") } }, { dismiss() }) {
                assertNoSheet()
                assertEquals(it, five, saved())
            }
        }

    // As a keyboard or TalkBack can: Material takes no dismissal that early, but the buttons answer.
    @Test
    fun aSheetWhoseButtonIsPressedAsItOpensDoesntComeBack() =
        eachTime(
            { openGame(PHONE, 5) },
            {
                openHalfway()
                button(R.string.change_seat).performSemanticsAction(SemanticsActions.OnClick)
            },
        ) {
            assertNoSheet()
            text(R.string.tap_new_seat).assertIsDisplayed()
        }

    @Test
    fun theSetsDontComeBackEither() =
        eachTime(
            { launchPastNotice().also { text(R.string.sets_filter).performClick() } },
            { button(R.string.close_sets).performClick() },
        ) { button(R.string.close_sets).assertDoesNotExist() }

    // One on its way in, or under a finger that hasn't let go, isn't closing.
    @Test
    fun aSheetThatIsntClosingStays() {
        listOf({ token(fernanda).performClick() }, ::openHalfway).forEach { opens ->
            eachTime({ openGame(PHONE, 5) }, { opens() }) {
                nameField.assertIsDisplayed().assertTextEquals(fernanda)
            }
        }
        eachTime(
            { openTheSheet(fernanda) },
            {
                button(R.string.cancel).performTouchInput {
                    down(center)
                    moveBy(Offset(0f, 60f))
                }
            },
        ) { nameField.assertIsDisplayed() }
    }
}
