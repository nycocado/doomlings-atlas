package dev.nycocado.atlas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.SavedGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

// Where the seat at the top of the table is half behind the header.
private const val SIDEWAYS = "w800dp-h360dp-land-xhdpi"

private const val PHONE = "w411dp-h891dp-xhdpi"

// A player of the Match step moved to another seat, with the link of their sheet and with a finger.
@HiltAndroidTest
class ChangeSeatTest : WideScoreTest() {
    private val christopher = names[0]
    private val bartolomeu = names[1]
    private val maximiliano = names[2]
    private val fernanda = names[3]
    private val sebastiao = names[4]

    private val five = names.take(5)

    // Fernanda to Bartolomeu's seat.
    private val moved = listOf(christopher, fernanda, bartolomeu, maximiliano, sebastiao)

    private val link get() = button(R.string.change_seat)
    private val cancel get() = button(R.string.cancel)
    private val build get() = button(R.string.build_piles)
    private val add get() = button(R.string.add_player)

    // As TalkBack reads it: each player says who is to their left.
    private fun order(from: String = christopher): List<String> {
        fun next(name: String): String? {
            val said = token(name).fetchSemanticsNode().description
            return names.find { said.endsWith(context.getString(R.string.player_to_the_left, it)) }
        }
        return generateSequence(from) { name -> next(name)?.takeIf { it != from } }.toList()
    }

    private fun saved() = SavedGame.decode(gameFile.readText())!!.players

    private fun middle(node: SemanticsNodeInteraction) =
        place(node).run { Offset((left + right).value / 2, (top + bottom).value / 2) }

    private fun assertSits(
        name: String,
        at: Offset,
    ) = middle(token(name)).let {
        assertEquals("$name at $it, not $at", 0f, (it - at).getDistance(), 1.5f)
    }

    private fun choose(name: String) {
        token(name).performScrollTo().performClick()
        link.performClick()
        compose.waitForIdle()
        afterADoubleTap()
    }

    private fun assertChoosing() {
        text(R.string.tap_new_seat).assertIsDisplayed()
        build.assertDoesNotExist()
    }

    private fun assertNotChoosing() {
        text(R.string.tap_new_seat).assertDoesNotExist()
        text(R.string.next_to_the_left).assertIsDisplayed()
        cancel.assertDoesNotExist()
        build.assertExists()
    }

    // A choice that has just started or ended takes no tap for as long as a double tap takes.
    private fun afterADoubleTap() {
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    // The link

    @Test
    fun theLinkMovesThePlayerToTheSeatTapped() {
        openGame(PHONE, 5)
        val seats = five.map { middle(token(it)) }

        choose(fernanda)
        assertChoosing()
        assertAccessible()
        five.forEachIndexed { i, name -> assertSits(name, seats[i]) }
        token(bartolomeu).performClick()

        assertNotChoosing()
        assertEquals(moved, order())
        moved.forEachIndexed { i, name -> assertSits(name, seats[i]) }
        token(fernanda).assertContentDescriptionEquals(
            listOf(
                fernanda,
                string(R.string.gene_pool_black),
                context.getString(R.string.player_to_the_left, bartolomeu),
            ).joinToString(", "),
        )
    }

    @Test
    fun theNewOrderSurvivesTheAppBeingClosed() {
        val scenario = openGame(PHONE, 5)
        choose(fernanda)
        token(bartolomeu).performClick()
        compose.waitForIdle()

        killAndRestore(scenario)

        assertEquals(moved, order())
        assertNotChoosing()
    }

    @Test
    fun theLinkSavesTheNameAndTheGenePoolAsSaveDoes() {
        openGame(PHONE, 5)
        token(fernanda).performClick()
        nameField.performTextReplacement(" Ana ")
        button(R.string.gene_pool_rainbow).performClick()

        link.performClick()
        compose.waitForIdle()
        afterADoubleTap()

        assertChoosing()
        assertEquals(
            listOf("Ana" to "classic/gene-pools/rainbow"),
            saved().drop(3).take(1).map { it.name to it.genePool },
        )
        token(christopher).performClick()
        assertEquals("Ana", saved()[0].name)
    }

    @Test
    fun theLinkIsOffWhileThereIsNoNameToSave() {
        openGame(PHONE, 5)
        token(fernanda).performClick()
        link.assertIsEnabled()

        nameField.performTextClearance()

        link.assertIsNotEnabled()
        button(R.string.save).assertIsNotEnabled()
        link.performTouchInput { click() }
        compose.waitForIdle()
        nameField.assertIsDisplayed()
        nameField.performTextInput("F")
        link.assertIsEnabled()
    }

    @Test
    fun theLinkTakesAFingerInTheHeightOfATouchTarget() {
        openGame(PHONE, 5)
        listOf(-23, 23).forEach { off ->
            token(fernanda).performClick()
            compose.waitForIdle()

            link.performTouchInput { click(center + Offset(0f, off.dp.toPx())) }

            compose.waitForIdle()
            afterADoubleTap()
            assertChoosing()
            cancel.performClick()
            afterADoubleTap()
        }
    }

    @Test
    fun cancelBackAndTheSamePlayerGiveUp() {
        val scenario = openGame(PHONE, 5)
        listOf<() -> Unit>(
            { cancel.performClick() },
            { pressBack(scenario) },
            { button(R.string.back).performClick() },
            { token(fernanda).performClick() },
        ).forEach { giveUp ->
            choose(fernanda)
            assertChoosing()

            giveUp()

            compose.waitForIdle()
            assertNotChoosing()
            nameField.assertDoesNotExist()
            assertEquals(five, order())
            afterADoubleTap()
        }
        // And then back leaves the game again.
        pressBack(scenario)
        text(R.string.game_in_progress).assertIsDisplayed()
    }

    @Test
    fun aDoubleTapOnCancelDoesntReachTheButtonThatComesBackThere() {
        openGame(PHONE, 5)
        choose(fernanda)
        val at = with(compose.density) { middle(cancel) * density }

        compose.mainClock.autoAdvance = false
        repeat(2) {
            touch { click(at) }
            compose.mainClock.advanceTimeBy(80)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertNotChoosing()
        button(R.string.step_match).assertIsSelected()
        afterADoubleTap()
        build.performClick()
        button(R.string.step_piles).assertIsSelected()
    }

    @Test
    fun aDoubleTapOnTheHeadersBackButtonStaysInTheGame() {
        openGame(PHONE, 5)
        choose(fernanda)
        val at = with(compose.density) { middle(button(R.string.back)) * density }

        compose.mainClock.autoAdvance = false
        repeat(2) {
            touch { click(at) }
            compose.mainClock.advanceTimeBy(80)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertNotChoosing()
        afterADoubleTap()
        button(R.string.back).performClick()
        text(R.string.game_in_progress).assertIsDisplayed()
    }

    // With Android's animations off the sheet is gone by the second tap on its link, which then falls on the page.
    @Test
    fun theSecondTapOfADoubleTapOnTheLinkMovesNoOneAndEndsNothing() {
        openGame(PHONE, 5)
        listOf(token(bartolomeu), token(fernanda), cancel, button(R.string.back), button(R.string.step_piles))
            .forEach { under ->
                token(fernanda).performClick()
                link.performClick()
                compose.waitForIdle()

                under.performClick()

                compose.waitForIdle()
                assertChoosing()
                assertEquals(five, saved().map { it.name })
                afterADoubleTap()
                cancel.performClick()
                afterADoubleTap()
            }
    }

    @Test
    fun nothingButTheSeatsAnswersWhileChoosing() {
        openGame(PHONE, 5)
        (1..3).forEach { slot(it).assertIsEnabled() }

        choose(fernanda)

        add.assertIsNotEnabled()
        (1..3).forEach { slot(it).assertIsNotEnabled() }
        touch { click(with(compose.density) { middle(add) * density }) }
        compose.waitForIdle()
        nameField.assertDoesNotExist()
        assertChoosing()

        cancel.performClick()
        add.assertIsEnabled()
        (1..3).forEach { slot(it).assertIsEnabled() }
    }

    @Test
    fun anotherStepEndsTheChoice() {
        openGame(PHONE, 5)
        choose(fernanda)

        button(R.string.step_match).performClick()
        assertChoosing()
        button(R.string.step_piles).performClick()
        button(R.string.step_piles).assertIsSelected()
        button(R.string.step_match).performClick()

        assertNotChoosing()
        assertEquals(five, order())
    }

    @Test
    fun theChoiceSurvivesARotationAndTheAppBeingClosed() {
        val scenario = openGame(PHONE, 5)
        choose(fernanda)

        scenario.recreate()
        compose.waitForIdle()
        assertChoosing()

        val restored = killAndRestore(scenario)
        assertChoosing()
        pressBack { restored.dispatchKeyEvent(it) }
        assertNotChoosing()
        afterADoubleTap()

        choose(fernanda)
        token(bartolomeu).performClick()
        assertEquals(moved, order())
    }

    // The app comes back to a game whose last changes were never saved.
    @Test
    fun aChoiceForAPlayerNoLongerInTheGameEnds() {
        val scenario = openGame(PHONE, 5)
        blockedSave.mkdirs()
        add.performClick()
        nameField.performTextInput("Eva")
        button(R.string.gene_pool_rainbow).performClick()
        button(R.string.add).performClick()
        choose("Eva")
        assertChoosing()

        killAndRestore(scenario)

        token("Eva").assertDoesNotExist()
        assertNotChoosing()
        assertEquals(five, order())
    }

    // It comes back on the last step that was saved, with the choice started on another.
    @Test
    fun aChoiceThatComesBackOnAnotherStepEnds() {
        val scenario = openGame(PHONE, 5)
        button(R.string.step_piles).performClick()
        compose.waitForIdle()
        blockedSave.mkdirs()
        button(R.string.step_match).performClick()
        compose.waitForIdle()
        choose(fernanda)
        assertChoosing()

        val restored = killAndRestore(scenario)
        button(R.string.step_piles).assertIsSelected()
        pressBack { restored.dispatchKeyEvent(it) }

        text(R.string.game_in_progress).assertIsDisplayed()
    }

    @Test
    fun withTwoPlayersNoOneChangesSeat() {
        openGame(PHONE, 2)
        token(bartolomeu).performClick()
        link.assertDoesNotExist()
        button(R.string.save).performClick()
        val at = seat(bartolomeu)
        val before = middle(token(bartolomeu))

        touch { down(at) }
        hold()
        touch { moveBy(Offset(0f, 60.dp.toPx())) }
        compose.waitForIdle()

        text(R.string.drop_on_new_seat).assertDoesNotExist()
        assertSits(bartolomeu, before)
        touch { cancel() }
    }

    @Test
    fun aNewPlayersSheetHasNoLink() {
        openGame(PHONE, 5)
        add.performClick()

        nameField.assertIsDisplayed()
        link.assertDoesNotExist()
    }

    // TalkBack

    private val SemanticsNodeInteraction.tapLabel get() = fetchSemanticsNode().config[SemanticsActions.OnClick].label

    @Test
    fun talkBackSaysWhatEachSeatDoesAndWhoSitsBesideThePlayerAfterwards() {
        openGame(PHONE, 5)
        choose(fernanda)

        assertTrue(context.getString(R.string.choose_new_seat, fernanda) in announcements())
        token(bartolomeu).assertContentDescriptionEquals("$bartolomeu, ${string(R.string.gene_pool_orange)}")
        assertEquals(context.getString(R.string.seat_here, fernanda), token(bartolomeu).tapLabel)
        token(fernanda).assertContentDescriptionEquals("$fernanda, ${string(R.string.changing_seat)}")
        assertEquals(string(R.string.cancel), token(fernanda).tapLabel)

        token(bartolomeu).performClick()

        val said = context.getString(R.string.player_moved, fernanda, bartolomeu, christopher)
        assertTrue("${announcements()}", said in announcements())
        assertEquals(string(R.string.edit_player), token(bartolomeu).tapLabel)
        assertFalse(context.getString(R.string.choose_new_seat, fernanda) in announcements())
        // Once: whoever comes to the screen later doesn't find it.
        compose.mainClock.advanceTimeBy(6_000)
        assertFalse(said in announcements())
    }

    // The finger

    private fun touch(block: TouchInjectionScope.() -> Unit) =
        compose.onAllNodes(isRoot()).onFirst().performTouchInput(block)

    private fun hold() = compose.mainClock.advanceTimeBy(700)

    // In pixels of the window.
    private fun seat(name: String) = with(compose.density) { middle(token(name)) * density }

    // Lifts a player and takes them in steps, as a finger does.
    private fun drag(
        name: String,
        to: Offset,
    ) {
        val from = seat(name)
        touch { down(from) }
        hold()
        repeat(10) { touch { moveBy((to - from) / 10f) } }
        compose.waitForIdle()
    }

    @Test
    fun draggingMovesThePlayerAndTheOthersMakeRoomBeforeTheFingerLetsGo() {
        openGame(PHONE, 5)
        val seats = five.map { middle(token(it)) }

        drag(fernanda, seat(bartolomeu))

        text(R.string.drop_on_new_seat).assertIsDisplayed()
        (moved - fernanda).forEach { assertSits(it, seats[moved.indexOf(it)]) }
        assertSits(fernanda, seats[1])
        // Not before.
        assertEquals(five, saved().map { it.name })
        add.assertIsNotEnabled()

        touch { up() }
        compose.waitForIdle()

        assertNotChoosing()
        nameField.assertDoesNotExist()
        assertEquals(moved, order())
        moved.forEachIndexed { i, name -> assertSits(name, seats[i]) }
        assertEquals(moved, saved().map { it.name })
        assertEquals("classic/gene-pools/black", saved()[1].genePool)
        assertTrue(
            context.getString(R.string.player_moved, fernanda, bartolomeu, christopher) in announcements(),
        )
    }

    @Test
    fun theDraggedPlayerFollowsTheFinger() {
        openGame(PHONE, 5)
        val from = middle(token(maximiliano))

        val start = seat(maximiliano)
        touch { down(start) }
        hold()
        touch { moveBy(Offset(30.dp.toPx(), -20.dp.toPx())) }
        compose.waitForIdle()

        assertSits(maximiliano, from + Offset(30f, -20f))
        touch { up() }
        compose.waitForIdle()
        assertSits(maximiliano, from)
    }

    @Test
    fun aPlayerDraggedToTheirNeighborPastTheFirstSeatSwapsWithThem() {
        openGame(PHONE)
        val last = names[5]
        val seats = names.map { middle(token(it)) }

        drag(last, seat(christopher))
        touch { up() }
        compose.waitForIdle()

        assertEquals(listOf(last) + names.subList(1, 5) + christopher, saved().map { it.name })
        assertSits(last, seats[0])
        assertSits(christopher, seats[5])
    }

    @Test
    fun lettingGoOutsideASeatOrOnTheirOwnChangesNothing() {
        openGame(PHONE, 5)
        val seats = five.map { middle(token(it)) }
        val table = with(compose.density) { middle(text(R.string.next_to_the_left)) * density }

        listOf(table, seat(fernanda), with(compose.density) { middle(add) * density }).forEach { to ->
            // Past a seat on the way, where the others make room and then go back.
            drag(fernanda, seat(bartolomeu))
            assertNotEquals(seats[1], middle(token(bartolomeu)))
            touch { moveTo(to) }
            compose.waitForIdle()
            (five - fernanda).forEach { assertSits(it, seats[five.indexOf(it)]) }
            touch { up() }
            compose.waitForIdle()

            assertNotChoosing()
            nameField.assertDoesNotExist()
            assertEquals(five, order())
            five.forEachIndexed { i, name -> assertSits(name, seats[i]) }
        }
        assertEquals(five, saved().map { it.name })
    }

    @Test
    fun aHoldWithoutMovingOpensNothingAndATapStillOpensTheSheet() {
        openGame(PHONE, 5)
        val at = seat(fernanda)
        touch { down(at) }
        hold()
        text(R.string.drop_on_new_seat).assertIsDisplayed()
        touch { up() }
        compose.waitForIdle()
        nameField.assertDoesNotExist()
        assertEquals(five, order())

        touch { click(at) }
        compose.waitForIdle()
        nameField.assertTextEquals(fernanda)
    }

    @Test
    fun aQuickFingerOnAPlayerScrollsThePage() {
        openGame("w411dp-h640dp-xhdpi", 5)
        val at = seat(fernanda)

        touch {
            down(at)
            repeat(10) { moveBy(Offset(0f, -20.dp.toPx())) }
        }
        hold()
        compose.waitForIdle()

        text(R.string.drop_on_new_seat).assertDoesNotExist()
        assertTrue(scrollRange.value() > 0f)
        touch { up() }
        compose.waitForIdle()
        nameField.assertDoesNotExist()
        assertEquals(five, order())
    }

    @Test
    fun aDragDoesntScrollThePage() {
        openGame("w411dp-h640dp-xhdpi", 5)
        drag(maximiliano, seat(maximiliano) + Offset(0f, 100f))
        val before = scrollRange.value()

        repeat(5) { touch { moveBy(Offset(0f, -20.dp.toPx())) } }
        compose.waitForIdle()

        assertEquals(before, scrollRange.value())
        touch { up() }
    }

    @Test
    fun aDragThatAndroidCancelsChangesNothing() {
        openGame(PHONE, 5)
        val seats = five.map { middle(token(it)) }
        drag(fernanda, seat(bartolomeu))
        text(R.string.drop_on_new_seat).assertIsDisplayed()

        touch { cancel() }
        compose.waitForIdle()

        assertNotChoosing()
        nameField.assertDoesNotExist()
        assertEquals(five, order())
        five.forEachIndexed { i, name -> assertSits(name, seats[i]) }
        assertEquals(five, saved().map { it.name })
    }

    @Test
    fun aDragOverAsThePhoneTurnsChangesNothing() {
        val scenario = openGame(PHONE, 5)
        drag(fernanda, seat(bartolomeu))
        text(R.string.drop_on_new_seat).assertIsDisplayed()

        scenario.recreate()
        compose.waitForIdle()

        assertNotChoosing()
        assertEquals(five, order())
    }

    @Test
    fun backDuringADragGivesUpAndStaysInTheGame() {
        val scenario = openGame(PHONE, 5)
        drag(fernanda, seat(bartolomeu))

        pressBack(scenario)
        assertNotChoosing()
        touch { up() }
        compose.waitForIdle()

        assertNotChoosing()
        nameField.assertDoesNotExist()
        assertEquals(five, order())
    }

    // The player follows the finger that lifted them, and nothing answers another.
    @Test
    fun aSecondFingerNeitherTakesThePlayerNorOpensAnything() {
        openGame(PHONE, 5)
        drag(fernanda, seat(bartolomeu))
        val held = middle(token(fernanda))
        val (other, builds, piles, back) =
            with(compose.density) {
                listOf(
                    middle(token(sebastiao)),
                    middle(build),
                    middle(button(R.string.step_piles)),
                    middle(button(R.string.back)),
                ).map { it * density }
            }

        listOf(other, builds, piles, back).forEach { at ->
            touch {
                down(1, at)
                advanceEventTime(50)
                up(1)
            }
            compose.waitForIdle()
            nameField.assertDoesNotExist()
            button(R.string.step_match).assertIsSelected()
            assertSits(fernanda, held)
        }

        // The first finger lets go with the second still down, elsewhere.
        touch { down(1, builds) }
        touch { up(0) }
        compose.waitForIdle()
        assertNotChoosing()
        assertEquals(moved, order())
        touch { moveBy(1, Offset(0f, -200f)) }
        touch { up(1) }
        compose.waitForIdle()
        assertEquals(moved, order())
        nameField.assertDoesNotExist()
    }

    // The order and the file

    @Test
    fun aMoveThatCantBeSavedShowsAndSaysSo() {
        openGame(PHONE, 5)
        blockedSave.mkdirs()

        drag(fernanda, seat(bartolomeu))
        touch { up() }
        compose.waitForIdle()

        assertEquals(moved, order())
        text(R.string.game_not_saved).assertIsDisplayed()
        assertEquals(five, saved().map { it.name })

        // The next change saves both.
        blockedSave.delete()
        choose(sebastiao)
        token(christopher).performClick()
        compose.waitForIdle()
        assertEquals(listOf(sebastiao, fernanda, bartolomeu, maximiliano, christopher), saved().map { it.name })
    }

    // Large text

    private fun assertTheTableIsWhole(where: String) {
        val top = five.minOf { place(token(it)).top }
        val bottom = five.maxOf { place(token(it)).bottom }
        val end = listOf(build, cancel).firstNotNullOf { node -> runCatching { place(node).top }.getOrNull() }
        assertTrue("$where: from $top, under a header that ends at $pageTop", top >= pageTop)
        assertTrue("$where: to $bottom, over a button at $end", bottom <= end)
    }

    // The button that comes back is taller than the one that cancels: the page already counts with it.
    @Test
    fun inLargeTextTheWholeTableShowsWhileChoosingAndAfterwardsAndNothingJumps() {
        listOf("pt-w360dp-h800dp-xhdpi", "en-w360dp-h800dp-xhdpi", "es-w411dp-h891dp-xhdpi").forEach { size ->
            openGame(size, 5, fontScale = 2f)
            token(maximiliano).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            link.performClick()
            compose.waitForIdle()
            afterADoubleTap()
            assertTheTableIsWhole("$size, choosing")
            val seats = five.map { middle(token(it)) }

            token(bartolomeu).performClick()
            compose.waitForIdle()

            assertTheTableIsWhole("$size, afterwards")
            assertSits(maximiliano, seats[1])
            assertSits(christopher, seats[0])
            startOver()
        }
    }

    @Test
    fun inLargeTextLiftingAPlayerShowsTheWholeTableAndKeepsThemUnderTheFinger() {
        openGame("pt-w360dp-h800dp-xhdpi", 5, fontScale = 2f)
        val at = middle(token(maximiliano))
        val finger = seat(maximiliano)

        touch { down(finger) }
        hold()
        compose.waitForIdle()

        // The page and the header have moved, and the finger hasn't.
        assertSits(maximiliano, at)
        val bottom = (five - maximiliano).maxOf { place(token(it)).bottom }
        assertTrue("to $bottom", bottom <= place(build).top)
        val target = seat(bartolomeu)
        touch { moveTo(target) }
        touch { up() }
        compose.waitForIdle()
        assertEquals(listOf(christopher, maximiliano, bartolomeu, fernanda, sebastiao), saved().map { it.name })
        assertTheTableIsWhole("afterwards")
    }

    // In windows where the header gives all the room the table needs, and the page stays at its top.
    @Test
    fun inLargeTextTheTableStaysWholeAsThePhoneTurnsWhileChoosing() {
        listOf("pt-w411dp-h720dp-xhdpi" to 1.3f, "pt-w411dp-h840dp-xhdpi" to 2f).forEach { (size, scale) ->
            val scenario = openGame(size, 5, fontScale = scale)
            token(maximiliano).performSemanticsAction(SemanticsActions.OnClick)
            link.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertTheTableIsWhole(size)
            assertEquals(0f, scrollRange.value())

            scenario.recreate()
            compose.waitForIdle()

            assertChoosing()
            assertTheTableIsWhole("$size, turned")
            startOver()
        }
    }

    // The page and the header move under the finger, and another seat with them.
    @Test
    fun aHoldWithoutMovingChangesNothingThoughThePageMoves() {
        listOf("pt-w360dp-h800dp-xhdpi" to 2f, "w411dp-h560dp-xhdpi" to 1f, sideways to 1f).forEach { (size, scale) ->
            // At the bottom, and at each side.
            listOf(christopher, bartolomeu, sebastiao).forEach { name ->
                openGame(size, 5, fontScale = scale)
                // Clear of the button, with the table's other end out of sight for the one at the bottom.
                val clear = pageTop + 90.dp
                val off = middle(token(name)).y.dp - clear
                if (name == christopher || off > 200.dp) scrollBy(with(compose.density) { off.toPx() })
                compose.waitForIdle()
                val at = seat(name)
                val top = pageTop
                val scrolled = scrollRange.value()

                touch { down(at) }
                hold()
                compose.waitForIdle()
                text(R.string.drop_on_new_seat).assertExists()
                assertTrue("$name at $size", pageTop != top || scrollRange.value() != scrolled)
                // As a finger that stays: less than what counts as moving.
                touch { moveBy(Offset(3f, 3f)) }
                touch { up() }
                compose.waitForIdle()

                assertEquals("$name at $size", five, saved().map { it.name })
                startOver()
            }
        }
    }

    // Frame by frame, also with Android's animations off, when the page and the header go all the way in one.
    @Test
    fun aHeldPlayerStaysUnderAStillFingerAsThePageMoves() {
        listOf(SIDEWAYS, "w411dp-h480dp-xhdpi").forEach { size ->
            listOf(0f, 1f).forEach { scale ->
                animations.scaleFactor = scale
                openGame(size, 5)
                // As each frame leaves it: a node looked for between two waits for what is only laid out in the next one.
                val (player, other) = listOf(fernanda, bartolomeu).map { token(it).fetchSemanticsNode().layoutInfo }

                fun at() = player.coordinates.positionInRoot() to other.coordinates.positionInRoot()
                val (before, table) = at()
                val finger = seat(fernanda)
                compose.mainClock.autoAdvance = false
                touch { down(finger) }

                val frames =
                    List(100) {
                        compose.mainClock.advanceTimeByFrame()
                        at()
                    }

                text(R.string.drop_on_new_seat).assertExists()
                val off = frames.map { (place, _) -> (place - before).getDistance() }
                assertEquals("$size, animations at $scale: $off", 0f, off.max(), 1f)
                assertTrue(frames.last().second.y < table.y - 100)
                compose.mainClock.autoAdvance = true
                touch { cancel() }
                startOver()
            }
        }
    }

    private fun assertTheHeaderEndsClosed(
        end: (ActivityScenario<MainActivity>) -> Unit,
        start: () -> Unit,
    ) {
        val scenario = openGame("pt-w360dp-h800dp-xhdpi", 5, fontScale = 2f)
        val open = pageTop
        compose.mainClock.autoAdvance = false
        start()
        while (pageTop == open) compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(100)
        val halfway = pageTop
        end(scenario)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val ended = pageTop
        assertTrue("$ended, from $open and then $halfway", ended < halfway)

        // As closed as it gets.
        scrollToTheEnd()
        assertEquals(pageTop, ended)
        startOver()
    }

    @Test
    fun theHeaderNeverStaysHalfClosed() {
        val lift: () -> Unit = {
            val finger = seat(maximiliano)
            touch { down(finger) }
        }
        assertTheHeaderEndsClosed({ touch { up() } }, lift)
        assertTheHeaderEndsClosed({ it.recreate() }, lift)
        assertTheHeaderEndsClosed({ pressBack(it) }) {
            compose.mainClock.autoAdvance = true
            token(maximiliano).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            link.performClick()
            // Until the sheet, which has a page of its own, is gone.
            while (runCatching { pageTop }.isFailure) compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test
    fun inTwoColumnsThePlayersChangeSeatsToo() {
        listOf(sideways, tablet).forEach { size ->
            openGame(size, 5)

            choose(fernanda)
            assertChoosing()
            token(bartolomeu).performClick()
            compose.waitForIdle()
            assertEquals(moved, saved().map { it.name })
            afterADoubleTap()

            drag(fernanda, seat(maximiliano))
            touch { up() }
            compose.waitForIdle()
            assertEquals(
                listOf(christopher, bartolomeu, maximiliano, fernanda, sebastiao),
                saved().map { it.name },
            )
            startOver()
        }
    }

    // With TalkBack on the button ends the page.
    @Test
    fun withTalkBackOnTheButtonThatCancelsEndsThePage() {
        turnTalkBackOn()
        openGame(PHONE, 5)
        choose(fernanda)
        scrollToTheEnd()

        cancel.assertIsDisplayed().performClick()

        text(R.string.tap_new_seat).assertDoesNotExist()
        build.assertExists()
    }

    // In front

    private fun screen(): PixelMap =
        compose
            .onAllNodes(isRoot())
            .onFirst()
            .captureToImage()
            .toPixelMap()

    // The colors of a player's disc, in a grid that leaves out its edge.
    private fun disc(
        name: String,
        token: SemanticsNodeInteraction = token(name),
    ): List<Color> {
        val screen = screen()
        return with(compose.density) {
            val bounds = place(token)
            val center = Offset(((bounds.left + bounds.right) / 2).toPx(), (bounds.top + 36.dp).toPx())
            val steps = (-8..8).map { it * 4.dp.toPx() }
            steps
                .flatMap { y -> steps.map { x -> Offset(x, y) } }
                .filter { it.getDistance() < 33.dp.toPx() }
                .map { center + it }
                .map { screen[it.x.roundToInt(), it.y.roundToInt()] }
        }
    }

    // How much of it something else covers, from 0 to 1.
    private fun List<Color>.covered(alone: List<Color>) =
        zip(alone).count { (a, b) -> abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) > 0.02f } /
            size.toFloat()

    // How different its colors are on average: a disc a little smaller is close.
    private fun List<Color>.awayFrom(other: List<Color>) =
        zip(other).map { (a, b) -> abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) }.average()

    // Lifted, and with nothing else there: in the middle of the table.
    private fun discInTheClear(name: String): List<Color> {
        touch { moveTo(with(compose.density) { middle(text(R.string.drop_on_new_seat)) * density }) }
        compose.waitForIdle()
        return disc(name)
    }

    private fun overTheButton() =
        with(compose.density) {
            val bounds = place(build)
            Offset(((bounds.left + bounds.right) / 2).toPx(), ((bounds.top + bounds.bottom) / 2).toPx())
        }

    @Test
    fun aHeldPlayerIsInFrontOfTheButton() {
        listOf(PHONE, tablet).forEach { size ->
            openGame(size, 5)
            val button = overTheButton()
            drag(fernanda, seat(bartolomeu))
            val alone = discInTheClear(fernanda)

            // On it, and on the fade above it.
            listOf(button, button - with(compose.density) { Offset(0f, 48.dp.toPx()) }).forEach { at ->
                touch { moveTo(at) }
                compose.waitForIdle()
                assertEquals("$size at $at", 0f, disc(fernanda).covered(alone), 0f)
            }
            touch { cancel() }
            startOver()
        }
    }

    // Large text leaves the table under the button, and the page brings it up under the finger.
    @Test
    fun aPlayerHeldStillIsInFrontOfTheButton() {
        openGame("pt-w360dp-h800dp-xhdpi", 5, fontScale = 2f)
        // On the part of them in sight.
        val bounds = place(token(sebastiao))
        val at =
            with(compose.density) { Offset(((bounds.left + bounds.right) / 2).toPx(), (bounds.top + 20.dp).toPx()) }

        touch { down(at) }
        hold()
        compose.waitForIdle()

        text(R.string.drop_on_new_seat).assertIsDisplayed()
        assertTrue(place(token(sebastiao)).top + 60.dp > place(build).top)
        val held = disc(sebastiao)
        assertEquals(0f, held.covered(discInTheClear(sebastiao)), 0f)
        touch { cancel() }
    }

    @Test
    fun aPlayerMovedByATapPassesInFrontOfTheOthers() {
        openGame(PHONE)

        fun assertInFront(
            name: String,
            alone: List<Color>,
            moves: () -> Unit,
        ) {
            compose.mainClock.autoAdvance = false
            moves()
            val covered =
                (0..30).map {
                    compose.mainClock.advanceTimeByFrame()
                    disc(name).covered(alone)
                }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals("$name: $covered", 0f, covered.max(), 0.15f)
        }
        // Past players drawn after them.
        listOf(christopher to sebastiao, sebastiao to bartolomeu).forEach { (name, to) ->
            choose(name)
            val alone = disc(name)
            assertInFront(name, alone) { token(to).performClick() }
            afterADoubleTap()
        }
    }

    // Only compared as they start: they get smaller on the way.
    @Test
    fun aPlayerLetGoOverTheButtonGoesBackInFrontOfIt() {
        listOf(PHONE, tablet).forEach { size ->
            openGame(size, 5)
            val button = overTheButton()
            drag(fernanda, seat(bartolomeu))
            val alone = discInTheClear(fernanda)
            touch { moveTo(button) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            touch { up() }
            val covered =
                (0..3).map {
                    compose.mainClock.advanceTimeByFrame()
                    disc(fernanda).covered(alone)
                }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals("$size: $covered", 0f, covered.max(), 0.1f)
            startOver()
        }
    }

    // Not in front of the page that comes, nor behind the button at once.
    @Test
    fun aPlayerLetGoLeavesWithTheirStepOrScreen() {
        listOf<Pair<String, (ActivityScenario<MainActivity>) -> Unit>>(
            "picker" to { slot(1).performClick() },
            "step" to { button(R.string.step_piles).performClick() },
            "header's back" to { button(R.string.back).performClick() },
            "back" to { pressBack(it) },
        ).forEach { (way, leave) ->
            val scenario = openGame(PHONE, 5)
            val button = overTheButton()
            drag(fernanda, seat(bartolomeu))
            val alone = discInTheClear(fernanda)
            touch { moveTo(button) }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            touch { up() }
            // The screen only knows of it in the frame after this one.
            repeat(2) {
                compose.mainClock.advanceTimeByFrame()
                assertEquals(way, 0f, disc(fernanda).covered(alone), 0.1f)
            }
            // Of the two in the tree as the Score tab comes back, and as the Piles step brings the players to the header.
            val token =
                compose.onNode(
                    hasClickAction() and hasContentDescription("$fernanda, ", substring = true) and
                        !SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
                )
            val before = place(token)

            leave(scenario)

            val left =
                List(12) {
                    compose.mainClock.advanceTimeByFrame()
                    place(token) to disc(fernanda, token).awayFrom(alone)
                }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            // Still on their way and in front of the button as the page starts to leave, and then gone with it.
            val (start, colors) = left[1]
            assertNear(before.top, start.top, 15.dp)
            assertNear(before.left, start.left, 4.dp)
            assertEquals("$way: $left", 0.0, colors, 0.1)
            assertTrue("$way: $left", left[11].second > 0.6)
            startOver()
        }
    }

    private val message get() = text(R.string.game_not_saved)

    // By going to another step and back, which leaves the page at its top.
    private fun failASave() {
        blockedSave.mkdirs()
        button(R.string.step_piles).performClick()
        button(R.string.step_match).performClick()
        compose.waitForIdle()
        message.assertIsDisplayed()
    }

    // Held where they are, by a finger that doesn't move.
    private fun lift(name: String) {
        touch { down(seat(name)) }
        hold()
        text(R.string.drop_on_new_seat).assertExists()
    }

    // Where the other players are, and the header's end.
    private fun placesWithout(held: String) = names.take(5).filter { it != held }.map { place(token(it)).top } + pageTop

    @Test
    fun aHeldPlayerShowsWholeWhereTheMessageWas() {
        listOf(SIDEWAYS to 1f, "w360dp-h800dp-xhdpi" to 2f).forEach { (size, scale) ->
            openGame(size, 5, fontScale = scale)
            // By a drop, which leaves the whole table in view.
            blockedSave.mkdirs()
            lift(fernanda)
            compose.waitForIdle()
            val to = seat(sebastiao)
            touch { moveTo(to) }
            touch { up() }
            compose.waitForIdle()
            val there = with(compose.density) { middle(message) * density }
            lift(fernanda)
            val alone = discInTheClear(fernanda)

            touch { moveTo(there) }
            compose.waitForIdle()

            message.assertDoesNotExist()
            assertEquals(size, 0f, disc(fernanda).covered(alone))
            touch { cancel() }
            startOver()
        }
    }

    // Where the table doesn't fit whole.
    @Test
    fun theTableComesIntoViewAsWithoutTheMessageAndStaysAsItComesBack() {
        listOf(SIDEWAYS to 1f, "w360dp-h800dp-xhdpi" to 2f, "w411dp-h480dp-xhdpi" to 1f).forEach { (size, scale) ->
            val (without, with) =
                listOf(false, true).map { fails ->
                    openGame(size, 5, fontScale = scale)
                    if (fails) failASave()
                    // Out from behind the message.
                    scrollBy(with(compose.density) { 60.dp.toPx() })
                    compose.waitForIdle()
                    lift(fernanda)
                    compose.waitForIdle()
                    val places = placesWithout(fernanda)
                    compose.mainClock.autoAdvance = false
                    touch { cancel() }
                    screen()
                    val back =
                        List(80) {
                            compose.mainClock.advanceTimeByFrame()
                            placesWithout(fernanda)
                        }
                    if (fails) message.assertIsDisplayed()
                    compose.mainClock.autoAdvance = true
                    compose.waitForIdle()
                    assertEquals(size, listOf(places), back.distinct())
                    startOver()
                    places
                }
            assertEquals(size, without, with)
        }
    }

    @Test
    fun theMessageIsToldAgainFromTheStartOnceNobodyIsHeld() {
        openGame(PHONE, 5)
        failASave()
        compose.mainClock.advanceTimeBy(8_000)

        lift(fernanda)
        compose.mainClock.advanceTimeBy(12_000)
        message.assertDoesNotExist()
        touch { up() }
        compose.waitForIdle()

        compose.mainClock.advanceTimeBy(8_000)
        message.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(4_000)
        message.assertDoesNotExist()
    }

    @Test
    fun theMessageOnItsWayOutDoesntAnswerAnotherFinger() {
        openGame(PHONE, 5)
        failASave()
        val at = with(compose.density) { middle(message) * density }
        val from = seat(fernanda)
        compose.mainClock.autoAdvance = false
        touch { down(from) }
        val drop = compose.onAllNodesWithText(string(R.string.drop_on_new_seat))
        while (drop.fetchSemanticsNodes().isEmpty()) compose.mainClock.advanceTimeByFrame()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        message.assertExists()

        touch {
            down(1, at)
            advanceEventTime(50)
            up(1)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        touch { cancel() }
        compose.waitForIdle()

        message.assertIsDisplayed()
        message.performClick()
        compose.waitForIdle()
        message.assertDoesNotExist()
    }

    // In windows whose page only scrolls for the message to have its room, and at the end of that room.
    @Test
    fun nothingMovesAsTheMessageLeavesAndComesBackUnderAStillFinger() {
        listOf(
            "w411dp-h1460dp-xhdpi" to 2f,
            "w840dp-h700dp-xhdpi" to 1f,
            "w840dp-h740dp-xhdpi" to 1f,
        ).forEach { (size, scale) ->
            openGame(size, 5, fontScale = scale)
            failASave()
            repeat(6) {
                touch {
                    val from = Offset(12f, height * 0.6f)
                    swipeWithVelocity(from, from.copy(y = height * 0.3f), endVelocity = 20f, durationMillis = 400)
                }
                compose.waitForIdle()
            }
            val before = placesWithout(fernanda)
            val at = seat(fernanda)
            compose.mainClock.autoAdvance = false
            touch { down(at) }
            val held =
                List(120) {
                    compose.mainClock.advanceTimeByFrame()
                    placesWithout(fernanda)
                }
            text(R.string.drop_on_new_seat).assertExists()
            message.assertDoesNotExist()
            // The finger is only seen to leave once something else runs.
            touch { up() }
            screen()
            val back =
                List(60) {
                    compose.mainClock.advanceTimeByFrame()
                    placesWithout(fernanda)
                }
            message.assertIsDisplayed()
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            assertEquals(size, listOf(before), (held + back).distinct())
            startOver()
        }
    }

    // What is drawn from the top of the window to the page, where the header ends.
    private fun header(): List<Color> {
        val screen = screen()
        val end = with(compose.density) { pageTop.roundToPx() }
        return (0 until end step 3).flatMap { y -> (0 until screen.width step 3).map { x -> screen[x, y] } }
    }

    private fun toTheHeader() =
        with(compose.density) {
            val at = middle(token(fernanda)) * density
            at.copy(y = pageTop.toPx() - 20.dp.toPx())
        }

    @Test
    fun aHeldPlayerPassesUnderTheHeader() {
        listOf(PHONE to 1f, "w360dp-h800dp-xhdpi" to 2f, SIDEWAYS to 1f, tablet to 1f).forEach { (size, scale) ->
            openGame(size, 5, fontScale = scale)
            drag(fernanda, seat(bartolomeu))
            val alone = header()

            listOf(toTheHeader(), Offset(80f, 60f), Offset(80f, toTheHeader().y)).forEach { at ->
                touch { moveTo(at) }
                compose.waitForIdle()
                assertEquals("$size at $at", 0f, header().covered(alone))
            }
            touch { cancel() }
            startOver()
        }
    }

    // Beside the page, where Android's bar is.
    @Test
    fun aHeldPlayerShowsWholePastThePagesSides() {
        listOf(NavigationBarSide.Left, NavigationBarSide.Right).forEach { side ->
            // Without the veil Android puts behind its buttons, which would be over the player.
            openGame(SIDEWAYS, 5, side).onActivity { it.window.isNavigationBarContrastEnforced = false }
            drag(fernanda, seat(bartolomeu))
            val alone = discInTheClear(fernanda)

            val width = screen().width
            val inset = with(compose.density) { 40.dp.toPx() }
            touch { moveTo(Offset(if (side == NavigationBarSide.Left) inset else width - inset, height / 2f)) }
            compose.waitForIdle()

            assertEquals("$side", 0f, disc(fernanda).covered(alone))
            touch { cancel() }
            startOver()
        }
    }

    // At the top of the table, half of the seat is there.
    @Test
    fun aPlayerWhoComesBackToASeatHalfBehindTheHeaderStaysUnderIt() {
        openGame(SIDEWAYS, 5)
        drag(fernanda, seat(fernanda) + Offset(0f, 200f))
        val alone = header()
        compose.mainClock.autoAdvance = false
        touch { up() }

        val frames =
            List(40) {
                compose.mainClock.advanceTimeByFrame()
                Triple(place(token(fernanda)).top, header().covered(alone), pageTop)
            }

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue(place(token(fernanda)).top < pageTop)
        assertEquals("$frames", 0f, frames.maxOf { it.second })
    }

    // In a window too short for the whole table, whose first seat ends behind the button.
    @Test
    fun aPlayerWhoComesBackToASeatPartlyBehindTheButtonGoesBehindItLittleByLittle() {
        openGame("w411dp-h480dp-xhdpi")

        fun button(): List<Color> {
            val screen = screen()
            val top = with(compose.density) { place(build).top.roundToPx() }
            return (top until screen.height step 2).flatMap { y -> (300 until 520 step 2).map { screen[it, y] } }
        }
        // With nobody near it yet.
        val before = button()

        // The page brings the table as a player is lifted.
        drag(fernanda, seat(fernanda) + Offset(0f, 60f))
        touch { cancel() }
        compose.waitForIdle()
        val partly = place(token(christopher))
        assertTrue("$partly", place(build).top in partly.top + 40.dp..partly.bottom - 20.dp)
        touch { down(seat(christopher) - Offset(0f, 40f)) }
        hold()
        repeat(10) { touch { moveBy(Offset(0f, -20f)) } }
        compose.waitForIdle()
        text(R.string.drop_on_new_seat).assertExists()
        compose.mainClock.autoAdvance = false
        touch { up() }

        val frames =
            List(40) {
                compose.mainClock.advanceTimeByFrame()
                button()
            }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        fun changed(
            from: List<Color>,
            to: List<Color>,
        ) = from.zip(to).count { (a, b) -> abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) > 0.4f }
        // They cross the button's edge, and stop with nothing left to change and nothing of them over it.
        assertEquals(0, changed(before, frames.last()))
        val changes = frames.zipWithNext(::changed)
        val last = changes.indexOfLast { it > 0 }
        assertTrue(
            "$changes",
            changes.max() > 300 && changes[last] < changes[last - 1] && changes[last - 1] < changes[last - 2],
        )
    }
}
