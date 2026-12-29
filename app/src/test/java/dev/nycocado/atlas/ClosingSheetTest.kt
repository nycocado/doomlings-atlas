package dev.nycocado.atlas

import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.scoring.PlayerSheet
import dev.nycocado.atlas.scoring.SavedGame
import dev.nycocado.atlas.scoring.SavedPlayer
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowDialog

private const val PHONE = "w411dp-h891dp-xhdpi"

private val Blue = GenePool("classic/gene-pools/blue", "classic", "")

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
        // Past half way, where it would close if let go.
        listOf(30, 400).forEach { far ->
            eachTime(
                { openTheSheet(fernanda).also { nameField.performTextReplacement("Zoe") } },
                {
                    button(R.string.cancel).performTouchInput {
                        down(center)
                        repeat(10) { moveBy(Offset(0f, far.dp.toPx() / 10), delayMillis = 16) }
                    }
                },
            ) { nameField.assertIsDisplayed().assertTextEquals("Zoe") }
        }
    }

    // Before the sheet has even started to move.
    @Test
    fun whatIsPressedAsTheAppLeavesIsDone() =
        interruptions.forEach { interrupt ->
            val scenario = openTheSheet(fernanda)
            nameField.performTextReplacement("Zoe")
            compose.mainClock.autoAdvance = false
            button(R.string.save).performSemanticsAction(SemanticsActions.OnClick)

            interrupt(scenario)

            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertNoSheet()
            assertEquals(five.map { if (it == fernanda) "Zoe" else it }, saved())
            startOver()
        }

    // Of the buttons and of the ways to dismiss, whatever else is pressed and though the app leaves meanwhile.
    @Test
    fun onlyTheFirstThingPressedIsDoneAndOnce() {
        val calls = mutableListOf<String>()
        var shows by mutableStateOf(true)

        fun done(what: String) {
            calls += what
            shows = false
        }

        fun press(label: Int) = button(label).performSemanticsAction(SemanticsActions.OnClick)
        val remove = { compose.onNode(hasText(context.getString(R.string.remove_player, "Ana"))) }
        listOf<Pair<String, () -> Unit>>(
            "save" to {
                press(R.string.save)
                remove().performSemanticsAction(SemanticsActions.OnClick)
            },
            "remove" to {
                remove().performSemanticsAction(SemanticsActions.OnClick)
                press(R.string.change_seat)
            },
            "seat" to {
                press(R.string.change_seat)
                compose.mainClock.advanceTimeBy(50)
                press(R.string.cancel)
            },
            "dismiss" to { press(R.string.cancel) },
        ).forEach { (first, presses) ->
            listOf(false, true).forEach { leaves ->
                calls.clear()
                shows = true
                val scenario = launchPastNotice()
                scenario.onActivity {
                    it.setContent {
                        AtlasTheme {
                            if (shows) {
                                PlayerSheet(
                                    SavedPlayer(1, "Ana", Blue.id),
                                    listOf(Blue),
                                    emptyMap(),
                                    onSave = { _, _ -> done("save") },
                                    onRemove = { done("remove") },
                                    onDismiss = { done("dismiss") },
                                    onChangeSeat = { _, _ -> done("seat") },
                                )
                            }
                        }
                    }
                }
                compose.waitForIdle()
                compose.mainClock.autoAdvance = false
                presses()
                compose.mainClock.advanceTimeBy(100)
                if (leaves) scenario.moveToState(Lifecycle.State.CREATED)
                compose.mainClock.autoAdvance = true
                compose.waitForIdle()
                if (leaves) scenario.moveToState(Lifecycle.State.RESUMED)
                compose.waitForIdle()

                assertEquals("$first, leaving: $leaves", listOf(first), calls)
                startOver()
            }
        }
    }

    // The window of a sheet, which darkens the screen behind it.
    private val window get() = compose.onAllNodes(isRoot()).onLast()

    // Each of the app's sheets, by the label of its handle: a player's, a new one's and the sets.
    private val sheets =
        listOf<Pair<Int, (String) -> Unit>>(
            R.string.cancel to {
                openGame(it, 5)
                token(fernanda).performScrollTo().performClick()
            },
            R.string.cancel to {
                openGame(it, 4)
                button(R.string.add_player).performScrollTo().performClick()
            },
            R.string.close_sets to {
                RuntimeEnvironment.setQualifiers("+$it")
                launchPastNotice()
                text(R.string.sets_filter).performClick()
            },
        )

    // On the darkened area: near the sheet's edge, near the top of the screen and beside the sheet, wherever there is room.
    private fun outside(handle: SemanticsNodeInteraction): List<Offset> {
        val sheet = handle.fetchSemanticsNode().boundsInRoot
        val all = window.fetchSemanticsNode().size
        val near = with(compose.density) { 14.dp.toPx() }
        return listOf(
            Offset(sheet.center.x, sheet.top - near),
            Offset(sheet.left + near, sheet.top - near),
            Offset(sheet.center.x, near),
            Offset(near, near),
            Offset(sheet.left - near, sheet.bottom + near),
            Offset(sheet.right + near, all.height - near * 4),
        ).filter { at ->
            val above = at.y in near..sheet.top - near
            val beside = at.x < sheet.left || at.x > sheet.right
            above || (beside && at.x in near..all.width - near)
        }
    }

    @Test
    fun aTapOutsideASheetClosesIt() {
        listOf(PHONE, sideways, tablet).forEach { size ->
            sheets.forEachIndexed { i, (label, open) ->
                var tapped = 0
                do {
                    open(size)
                    compose.waitForIdle()
                    val spots = outside(button(label))
                    val at = spots[tapped]

                    window.performTouchInput { click(at) }

                    compose.waitForIdle()
                    assertTrue(
                        "$size, sheet $i, $at of $spots",
                        compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty(),
                    )
                    startOver()
                } while (++tapped < spots.size)
            }
        }
    }

    @Test
    fun aMouseAndTalkBackCloseASheetFromOutsideToo() {
        listOf<(Offset) -> Unit>(
            { at -> window.performMouseInput { click(at) } },
            { compose.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick) },
        ).forEach { closes ->
            openTheSheet(fernanda)
            compose.waitForIdle()

            closes(outside(button(R.string.cancel)).first())

            compose.waitForIdle()
            assertNoSheet()
            startOver()
        }
    }

    private fun assertATapOnTheHandleCloses(
        how: String,
        down: Dp,
    ) {
        val handle = button(R.string.cancel).fetchSemanticsNode().boundsInRoot
        val at = with(compose.density) { Offset(handle.left + 60.dp.toPx(), handle.top + down.toPx()) }

        window.performTouchInput { click(at) }

        compose.waitForIdle()
        assertTrue("$how, $down", compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty())
        assertEquals(five, saved())
        startOver()
    }

    // Also where the page of the sheet starts over its lower end, for the link beside the title.
    @Test
    fun aTapAnywhereOnTheHandleClosesTheSheet() {
        listOf(2.dp, 14.dp, 20.dp, 26.dp).forEach { down ->
            openTheSheet(fernanda)
            compose.waitForIdle()
            assertATapOnTheHandleCloses("whole", down)
        }
        // With the page scrolled, on a phone on its side, and nothing of the page that answers there.
        listOf(5.dp, 12.dp, 40.dp).forEach { scrolled ->
            openGame(sideways, 5)
            token(fernanda).performScrollTo().performClick()
            compose.waitForIdle()
            val page =
                SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and !hasSetTextAction()
            compose.onNode(page and hasAnyAncestor(isDialog())).performSemanticsAction(SemanticsActions.ScrollBy) {
                it(0f, with(compose.density) { scrolled.toPx() })
            }
            compose.waitForIdle()
            assertATapOnTheHandleCloses("scrolled by $scrolled", 22.dp)
        }
    }

    // Past half way, by the handle's lower end, the title and the button at the end.
    @Test
    fun aSheetHeldByItsContentStays() {
        val handle = {
            val bounds = button(R.string.cancel).fetchSemanticsNode().boundsInRoot
            with(compose.density) { Offset(60.dp.toPx(), bounds.bottom - 4.dp.toPx()) }
        }
        val title = { text(R.string.edit_player).fetchSemanticsNode().boundsInRoot.center }
        val save = { button(R.string.save).fetchSemanticsNode().boundsInRoot.center }
        listOf("handle" to handle, "title" to title, "save" to save).forEach { (where, from) ->
            eachTime(
                { openTheSheet(fernanda).also { nameField.performTextReplacement("Zoe") } },
                {
                    val at = from()
                    window.performTouchInput {
                        down(at)
                        repeat(10) { moveBy(Offset(0f, 40.dp.toPx()), delayMillis = 16) }
                    }
                },
            ) {
                assertTrue("$where, $it", compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty())
                nameField.assertTextEquals("Zoe")
            }
        }
    }

    // In a window that leaves the sheet no room of its own beside Android's bar: held over the bar's place.
    @Test
    fun aSheetHeldByItsSideStays() {
        listOf(NavigationBarSide.Left, NavigationBarSide.Right).forEach { side ->
            // At the handle's height, and at the content's.
            listOf(14.dp, 100.dp).forEach { down ->
                eachTime(
                    {
                        openGame("w640dp-h360dp-land-xhdpi", 5, side).also {
                            token(fernanda).performScrollTo().performClick()
                            nameField.performTextReplacement("Zoe")
                        }
                    },
                    {
                        val handle = button(R.string.cancel).fetchSemanticsNode().boundsInRoot
                        val aside = with(compose.density) { 24.dp.toPx() }
                        val all = window.fetchSemanticsNode().size.width
                        val x = if (side == NavigationBarSide.Left) aside else all - aside
                        assertFalse("$x is on $handle", x in handle.left..handle.right)
                        window.performTouchInput {
                            down(Offset(x, handle.top + down.toPx()))
                            repeat(10) { moveBy(Offset(0f, 24.dp.toPx()), delayMillis = 16) }
                        }
                    },
                ) {
                    assertTrue("$side, $down, $it", compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty())
                    nameField.assertTextEquals("Zoe")
                }
            }
        }
    }
}
