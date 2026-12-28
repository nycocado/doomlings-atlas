package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.theme.FocusRingReach
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter.from

// The app with a real keyboard, a D-pad or switch access: buttons take the focus only there. Card names and group sizes come
// from assets/doomlings/classic/cards.json.
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
class KeyboardFocusTest : ScoreBehaviorTest() {
    private val search get() = compose.onNode(hasSetTextAction())

    // The languages of an open card.
    private val english get() = compose.onNode(isSelectable() and hasText("English"))
    private val portuguese get() = compose.onNode(isSelectable() and hasText("Português"))

    @Before
    fun keyboard() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun openWithTheKeyboard(name: String) {
        card(name).requestFocus()
        press(Key.Enter)
        detailOf(name).assertIsDisplayed()
    }

    private fun gesture(
        scenario: ActivityScenario<MainActivity>,
        end: OnBackPressedDispatcher.() -> Unit,
    ) {
        scenario.onActivity {
            val back = it.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0.1f, 0.5f, 0.2f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(0.3f, 0.5f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
        scenario.onActivity { it.onBackPressedDispatcher.end() }
        compose.waitForIdle()
    }

    private fun focusedNode() =
        compose
            .onAllNodes(isFocused())
            .fetchSemanticsNodes()
            // The notice is a window over the compendium's, each with a focus of its own.
            .last()

    private val androidsBar
        get() = compose.onRoot().fetchSemanticsNode().run { size.height - with(layoutInfo.density) { 48.dp.toPx() } }

    private fun assertFocusedAbove(end: Float) {
        val bottom =
            focusedNode().run {
                val ring = with(layoutInfo.density) { FocusRingReach.toPx() }
                // The bounds follow a card's tilt but stop where the list cuts it.
                maxOf(boundsInRoot.bottom, positionInRoot.y + size.height) + ring - 1
            }
        assertTrue("${focused()} ends at $bottom, past $end", bottom <= end)
    }

    private fun focused() =
        focusedNode()
            .config
            .let { config ->
                config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            }

    // Everything that takes the focus until the dock does.
    private fun walkToTheDock(key: Key): List<String?> {
        val walked = mutableListOf<String?>()
        val dockTop = button(R.string.dock_cards).fetchSemanticsNode().boundsInRoot.top
        while (focused() != string(R.string.dock_cards)) {
            walked += focused()
            assertTrue("never at the dock: $walked", walked.size < 60)
            assertFocusedAbove(dockTop)
            press(key)
        }
        return walked
    }

    @Test
    fun movingDownReachesTheCardsBelowTheFirstScreenAndTheDock() {
        launchPastNotice()
        text(R.string.kind_catastrophes).performClick()
        text(R.string.kind_catastrophes).requestFocus()

        val walked = walkToTheDock(Key.DirectionDown)

        // The last row of the 15 catastrophes, two to a row, holds one.
        assertTrue("$walked", "The Four Horsemen" in walked)
        assertEquals("$walked", 8, walked.count { it in Catastrophes })
    }

    @Test
    fun tabReachesEveryCardAndThenTheDock() {
        launchPastNotice()
        text(R.string.kind_catastrophes).performClick()
        text(R.string.kind_catastrophes).requestFocus()

        val walked = walkToTheDock(Key.Tab)

        assertEquals(Catastrophes, walked.filter { it in Catastrophes })
    }

    @Test
    fun movingDownThePickerReachesItsLastCardAboveAndroidsBar() {
        showBars(NavigationBarSide.Below)
        openScore()
        startGame()
        openPicker(1)
        compose.onNode(described(Catastrophes.first())).requestFocus()

        repeat(7) {
            press(Key.DirectionDown)
            assertFocusedAbove(androidsBar)
        }

        assertEquals(Catastrophes.last(), focused())
    }

    @Test
    fun tabDownTheAboutPageStopsAboveAndroidsBar() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        button(R.string.about).performClick()
        button(R.string.back).requestFocus()

        // The libraries are read from a file.
        compose.waitUntil { compose.onAllNodes(hasText("GPL-3.0")).fetchSemanticsNodes().isNotEmpty() }
        val walked =
            List(20) {
                press(Key.Tab)
                assertFocusedAbove(androidsBar)
                focused()
            }
        assertEquals("$walked", 20, walked.toSet().size)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun movingDownAGameStopsAboveTheButton() {
        openScore()
        startGame()
        button(R.string.add_player).requestFocus()
        val button = button(R.string.build_piles).fetchSemanticsNode().boundsInRoot.top

        repeat(3) {
            press(Key.DirectionDown)
            slot(it + 1).assertIsFocused()
            assertFocusedAbove(button)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun movingDownAGameStopsAboveTheMessageThatItIsNotSaved() {
        openScore()
        blockedSave.mkdirs()
        startGame()
        val message = text(R.string.game_not_saved).assertIsDisplayed()
        button(R.string.add_player).requestFocus()

        repeat(3) {
            press(Key.DirectionDown)
            slot(it + 1).assertIsFocused()
            assertFocusedAbove(message.fetchSemanticsNode().boundsInRoot.top)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun movingDownTheScoreTabStopsAboveTheMessageThatTheGameIsNotSaved() {
        openScore()
        startGame()
        blockedSave.mkdirs()
        addPlayer("Ana", R.string.gene_pool_blue)
        button(R.string.back).performClick()
        val message = text(R.string.game_not_saved).assertIsDisplayed()

        listOf(R.string.end_game, R.string.continue_game).forEach {
            button(it).requestFocus()
            compose.waitForIdle()
            assertFocusedAbove(message.fetchSemanticsNode().boundsInRoot.top)
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun movingAcrossTheKindsStopsClearOfTheFade() {
        launchPastNotice()
        text(R.string.kind_traits).requestFocus()
        val row =
            compose.onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange) and
                    hasAnyDescendant(isSelectable()),
            )
        // The list's side margin.
        val fade = with(compose.density) { 20.dp.toPx() }

        // Classic's 4, on the way there and back.
        listOf(
            Key.DirectionRight,
            Key.DirectionRight,
            Key.DirectionRight,
            Key.DirectionLeft,
            Key.DirectionLeft,
        ).forEach {
            press(it)
            val inside = row.fetchSemanticsNode().boundsInRoot.deflate(fade)
            val kind = focusedNode().run { Rect(positionInRoot, size.toSize()) }
            assertTrue(
                "${focused()} at $kind is in the fade of $inside",
                kind.left >= inside.left && kind.right <= inside.right,
            )
        }
    }

    // Classic has 6 Kidneys.
    @Test
    fun openingAndClosingACardGroupKeepsTheFocusOnIt() {
        launchPastNotice()
        search.performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).requestFocus().assertIsFocused()

        press(Key.Enter)
        compose.onNode(openGroup("Kidney", 6)).assertIsFocused()

        press(Key.Enter)
        compose.onNode(collapsedStack("Kidney", 6)).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun openingACardBesideTheListKeepsTheFocusOnIt() {
        launchPastNotice()
        card("Adorable").requestFocus()

        press(Key.Enter)

        detailOf("Adorable").assertIsDisplayed()
        card("Adorable").assertIsFocused()
    }

    // By what is drawn: a control can have the focus and no ring. Its outer line passes between 6 and 9dp from the control's side,
    // where nothing else is as dark.
    private fun assertRing(control: SemanticsNodeInteraction) {
        val node = control.assertIsFocused().fetchSemanticsNode()
        val dp = node.layoutInfo.density.density
        val center = node.boundsInRoot.center
        val side = center.x - node.size.width / 2
        val screen = compose.onRoot().captureToImage().toPixelMap()
        val beside = (-10..-5).map { screen[(side + it * dp).toInt(), center.y.toInt()] }
        assertTrue("no ring, only $beside", RingInk in beside)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theCardShowsItsRingAsItOpensBesideTheListAndAsItCloses() {
        val scenario = launchPastNotice()
        card("Boredom").requestFocus()
        assertRing(card("Boredom"))

        press(Key.Enter)
        detailOf("Boredom").assertIsDisplayed()
        assertRing(card("Boredom"))

        pressBack(scenario)
        assertRing(card("Boredom"))
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardGroupShowsItsRingAsItOpensAndAsItCloses() {
        launchPastNotice()
        search.performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).requestFocus()

        press(Key.Enter)
        assertRing(compose.onNode(openGroup("Kidney", 6)))

        press(Key.Enter)
        assertRing(compose.onNode(collapsedStack("Kidney", 6)))
    }

    @Test
    fun aCardClosedOnAPhoneShowsItsRing() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")

        pressBack(scenario)

        assertRing(card("Adorable"))
    }

    // Robolectric leaves it to the window below also with another one over it.
    private fun ActivityScenario<MainActivity>.windowFocus(has: Boolean) {
        onActivity {
            val tree = it.window.decorView.viewTreeObserver
            ReflectionHelpers.callInstanceMethod<Unit>(
                tree,
                "dispatchOnWindowFocusChange",
                from(Boolean::class.java, has),
            )
        }
        compose.waitForIdle()
    }

    // As under a sheet or a dialog, whose window then has the keyboard.
    @Test
    fun aControlWithTheFocusShowsNoRingInAWindowWithoutIt() {
        val scenario = launchPastNotice()
        card("Adorable").requestFocus()
        assertRing(card("Adorable"))

        scenario.windowFocus(false)
        assertThrows(AssertionError::class.java) { assertRing(card("Adorable")) }

        scenario.windowFocus(true)
        assertRing(card("Adorable"))
    }

    @Test
    fun theRightArrowStopsAtTheLastItemOfTheDock() {
        launchPastNotice()
        button(R.string.dock_cards).requestFocus()

        press(Key.DirectionRight)
        assertEquals(string(R.string.dock_score), focused())
        press(Key.DirectionRight)
        assertEquals(string(R.string.dock_score), focused())

        press(Key.DirectionLeft)
        assertEquals(string(R.string.dock_cards), focused())
    }

    // Whole, with its ring, in what the list shows of itself.
    private fun assertInSight(name: String) {
        card(name).assertIsFocused()
        assertShown(name)
    }

    private fun assertShown(name: String) {
        val node = card(name).fetchSemanticsNode()
        val list =
            generateSequence(
                node,
            ) { it.parent }.first { SemanticsProperties.VerticalScrollAxisRange in it.config }
        val ring = with(node.layoutInfo.density) { FocusRingReach.toPx() } - 1
        val top = node.positionInRoot.y - ring
        val bottom = node.positionInRoot.y + node.size.height + ring
        val shown = list.boundsInRoot
        assertTrue("$name from $top to $bottom, in $shown", top >= shown.top && bottom <= shown.bottom)
    }

    private fun placeInTheList(name: String) = card(name).fetchSemanticsNode().positionInRoot.y

    // The list has fewer columns beside the card, so what was down its rows is farther down.
    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardDownTheListStaysInSightAsItOpensBesideItAndAsItCloses() {
        val scenario = launchPastNotice()
        listOf("Boredom", "Cold Blood", "Echolocation").forEach { name ->
            scrollListTo(cardNamed(name))
            card(name).requestFocus()
            assertInSight(name)

            press(Key.Enter)
            detailOf(name).assertIsDisplayed()
            assertInSight(name)

            pressBack(scenario)
            detailOf(name).assertDoesNotExist()
            assertInSight(name)
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theCardWalkedToBesideTheOpenOneStaysInSightAsThatOneCloses() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")
        repeat(4) { press(Key.DirectionDown) }
        val walkedTo = focused()!!.substringBefore(",")

        pressBack(scenario)

        assertInSight(walkedTo)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theListScrolledAfterACardOpensBesideItStaysWhereThePlayerLeavesIt() {
        launchPastNotice()
        openWithTheKeyboard("Boredom")
        val brought = placeInTheList("Boredom")
        compose
            .onAllNodes(scrollingList)
            .onFirst()
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 300f) }
        compose.waitForIdle()
        val left = placeInTheList("Boredom")
        assertTrue("the list stayed at $brought", left < brought - 100)

        compose.mainClock.advanceTimeBy(1_000)

        assertEquals(left, placeInTheList("Boredom"), 1f)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardOpenedByTouchThatIsStillInSightLeavesTheListWhereItIs() {
        touch()
        launchPastNotice()
        val place = placeInTheList("Adorable")

        card("Altruistic").performClick()

        detailOf("Altruistic").assertIsDisplayed()
        assertEquals(place, placeInTheList("Adorable"), 1f)
    }

    private fun firstInTheList(): Pair<String, Float> =
        compose
            .onAllNodes(hasAnyAncestor(scrollingList) and hasClickAction())
            .fetchSemanticsNodes()
            .first { it.description.isNotEmpty() && it.boundsInRoot.height > 0 }
            .run { description to positionInRoot.y }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardOpenedByTouchDownTheListStaysInSightAndClosingItPutsTheListBack() = opensByTouchAndPutsTheListBack()

    // Its five columns start their rows at cards that start none in the two it has beside the card.
    @Test
    @Config(qualifiers = "w1000dp-h800dp-xhdpi")
    fun aCardOpenedByTouchPutsTheListBackAlsoInAnOddNumberOfColumns() = opensByTouchAndPutsTheListBack()

    private fun opensByTouchAndPutsTheListBack() {
        touch()
        val scenario = launchPastNotice()
        listOf("Bark", "Boredom", "Cold Blood", "Echolocation").forEach { name ->
            scrollListTo(cardNamed(name))
            val before = firstInTheList()

            card(name).performClick()
            detailOf(name).assertIsDisplayed()
            assertShown(name)

            pressBack(scenario)
            detailOf(name).assertDoesNotExist()
            assertEquals(name, before, firstInTheList())
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theListScrolledBesideACardOpenedByTouchStaysWhereThePlayerLeavesItAsItCloses() {
        touch()
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Cold Blood"))
        card("Cold Blood").performClick()
        scrollTheListBy(3_000f)
        val (left, place) = firstInTheList()

        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(left to place, firstInTheList())

        pressBack(scenario)
        compose.onNode(described(left)).assertIsDisplayed()
    }

    private fun scrollTheListBy(pixels: Float) {
        compose
            .onAllNodes(scrollingList)
            .onFirst()
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, pixels) }
        compose.waitForIdle()
    }

    private fun lastInTheList(): String {
        val end =
            compose
                .onAllNodes(scrollingList)
                .onFirst()
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        return compose
            .onAllNodes(hasAnyAncestor(scrollingList) and hasClickAction())
            .fetchSemanticsNodes()
            .filter { ", " in it.description && "variant" !in it.description && it.boundsInRoot.center.y < end - 10 }
            .filter { it.positionInRoot.y + it.size.height / 2 < end - 10 }
            .maxBy { it.positionInRoot.y * 10 + it.positionInRoot.x }
            .description
            .substringBefore(',')
    }

    // Places where Compose's grid failed as something scrolled it while it got other columns.
    @Test
    @Config(qualifiers = "w960dp-h800dp-xhdpi")
    fun theListGetsOtherColumnsWithItsLastCardOpenedAndClosedWhereverItIs() {
        for (keyboard in listOf(false, true)) {
            for (place in listOf(1_560f, 3_900f, 5_070f, 6_240f)) {
                InstrumentationRegistry.getInstrumentation().setInTouchMode(!keyboard)
                val scenario = launchPastNotice()
                scrollTheListBy(place)
                val name = lastInTheList()
                val before = firstInTheList()

                if (keyboard) openWithTheKeyboard(name) else card(name).performClick()
                detailOf(name).assertIsDisplayed()
                assertShown(name)
                pressBack(scenario)
                if (keyboard) assertInSight(name) else assertEquals(name, before, firstInTheList())

                scenario.close()
                process.restart()
            }
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theListScrolledBesideACardStaysThereAsItIsMadeAgain() {
        touch()
        listOf(-300f, 150f, 260f).forEach { by ->
            val scenario = launchPastNotice()
            scrollListTo(cardNamed("Cold Blood"))
            card("Cold Blood").performClick()
            scrollTheListBy(by)
            val place = firstInTheList()

            scenario.recreate()
            assertEquals("recreated after $by", place, firstInTheList())
            button(R.string.dock_score).performClick()
            button(R.string.dock_cards).performClick()
            assertEquals("back from Score after $by", place, firstInTheList())

            pressBack(scenario)
            compose.onNode(described(place.first)).assertIsDisplayed()
            scenario.close()
            process.restart()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theListGoesBackAlsoWhenItWasMadeAgainBesideTheCard() {
        touch()
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Cold Blood"))
        val before = firstInTheList()
        card("Cold Blood").performClick()

        scenario.recreate()
        pressBack(scenario)

        assertEquals(before, firstInTheList())
    }

    @Test
    @Config(qualifiers = "w900dp-h800dp-xhdpi")
    fun theListGoesBackAlsoAfterACardGroupOpenedBesideTheCard() {
        touch()
        listOf(true, false).forEach { closesTheGroup ->
            val scenario = launchPastNotice()
            scrollListTo(collapsedStack("Kidney", 6))
            val before = firstInTheList()
            card("Just").performClick()

            compose.onNode(collapsedStack("Kidney", 6)).performClick()
            if (closesTheGroup) compose.onNode(openGroup("Kidney", 6)).performClick()
            pressBack(scenario)

            assertEquals("group closed: $closesTheGroup", before, firstInTheList())
            scenario.close()
            process.restart()
        }
    }

    // A click of TalkBack's or Switch Access's doesn't stop the list, as a finger does.
    @Test
    @Config(qualifiers = "w960dp-h800dp-xhdpi")
    fun aCardOpenedWhileTheListStillMovesStopsItAndStaysInSight() {
        touch()
        listOf(1_560f to 48L, 3_900f to 48L, 0f to 400L).forEach { (place, millis) ->
            val scenario = launchPastNotice()
            scrollTheListBy(place)
            compose.mainClock.autoAdvance = false
            compose.onAllNodes(scrollingList).onFirst().performTouchInput {
                swipeWithVelocity(percentOffset(0.5f, 0.8f), percentOffset(0.5f, 0.3f), 6_000f, 160)
            }
            compose.mainClock.advanceTimeBy(millis)
            val before = firstInTheList()
            val name = lastInTheList()

            card(name).performSemanticsAction(SemanticsActions.OnClick)
            repeat(60) { compose.mainClock.advanceTimeByFrame() }
            compose.mainClock.autoAdvance = true
            detailOf(name).assertIsDisplayed()
            assertShown(name)

            pressBack(scenario)
            assertEquals("$name, $millis ms after a fling from $place", before, firstInTheList())
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun theOpenCardIsInSightInAListMadeAgainInAnotherWidth() {
        touch()
        listOf(700 to 900, 1280 to 1000).forEach { (from, to) ->
            RuntimeEnvironment.setQualifiers("w${from}dp-h900dp-xhdpi")
            val scenario = launchPastNotice()
            scrollTheListBy(1_900f)
            val name = lastInTheList()
            card(name).performClick()

            RuntimeEnvironment.setQualifiers("w${to}dp-h900dp-xhdpi")
            scenario.recreate()

            detailOf(name).assertIsDisplayed()
            assertShown(name)
            scenario.close()
            process.restart()
        }
    }

    @Test
    @Config(qualifiers = "w1000dp-h800dp-xhdpi")
    fun theListGoesBackFromACardClosedRightAfterItOpened() {
        touch()
        listOf(16L, 64L, 120L, 200L, 300L).forEach { millis ->
            val scenario = launchPastNotice()
            scrollListTo(cardNamed("Cold Blood"))
            val before = firstInTheList()
            val last = card(lastInTheList())

            compose.mainClock.autoAdvance = false
            last.performClick()
            compose.mainClock.advanceTimeBy(millis)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            assertEquals("closed after $millis ms", before, firstInTheList())
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun aCardOpenedByTouchOnAPhoneLeavesTheListWhereItIs() {
        touch()
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Cold Blood"))
        val before = firstInTheList()
        card("Cold Blood").performClick()

        pressBack(scenario)

        assertEquals(before, firstInTheList())
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theLeftArrowGoesFromTheOpenCardToTheOneOfTheList() {
        launchPastNotice()
        // Boredom has only its back button, and Altruistic its languages too.
        listOf("Boredom" to button(R.string.back), "Altruistic" to english).forEach { (name, control) ->
            compose.onNode(scrollingList and !cardPage).performScrollToNode(cardNamed(name))
            openWithTheKeyboard(name)
            control.requestFocus()
            press(Key.DirectionLeft)
            assertInSight(name)
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theLeftArrowGoesFromACardOpenedByTouchToTheOneOfTheList() {
        touch()
        val scenario = launchPastNotice()
        card("Boredom").performClick()
        scenario.onActivity { it.window.decorView.requestFocusFromTouch() }

        button(R.string.back).requestFocus()
        press(Key.DirectionLeft)

        assertInSight("Boredom")
    }

    // Age of Dracula cites Vampirism (assets/doomlings/classic/cards.json).
    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theLeftArrowGoesFromACitedCardToTheCardOpenedFromTheList() {
        launchPastNotice()
        text(R.string.kind_ages).performClick()
        val age = compose.onNode(described("Age of Dracula"))
        age.requestFocus()
        press(Key.Enter)
        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()
        detailOf("Vampirism").assertIsDisplayed()

        button(R.string.back).requestFocus()
        press(Key.DirectionLeft)

        age.assertIsFocused()
    }

    // Only the list: a filter took the card out of it.
    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theLeftArrowGoesToTheListAlsoWithoutTheOpenCardInIt() {
        launchPastNotice()
        openWithTheKeyboard("Adorable")
        text(R.string.kind_ages).performClick()
        english.requestFocus()

        press(Key.DirectionLeft)

        assertTrue(
            "at ${focused()}",
            focusedNode().run { generateSequence(this) { it.parent } }.any {
                SemanticsProperties.VerticalScrollAxisRange in
                    it.config
            },
        )
        assertTrue(
            "still at the card",
            focusedNode().positionInRoot.x < compose
                .onRoot()
                .fetchSemanticsNode()
                .size.width / 2,
        )
    }

    @Test
    fun backFromACardOnAPhoneReturnsTheFocusToIt() {
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Altruistic"))
        card("Altruistic").requestFocus()
        press(Key.Enter)
        detailOf("Altruistic").assertIsDisplayed()

        pressBack(scenario)

        card("Altruistic").assertIsFocused().assertIsDisplayed()
    }

    @Test
    fun backFromACardOfAGroupReturnsTheFocusToIt() {
        val scenario = launchPastNotice()
        search.performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).performClick()
        val variant = described(context.getString(R.string.card_variant_position, "", 2, 6), substring = true)
        compose.onNode(variant).requestFocus()
        press(Key.Enter)
        detailOf("Kidney").assertIsDisplayed()

        pressBack(scenario)

        compose.onNode(variant).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun closingACardBesideTheListReturnsTheFocusToIt() {
        val scenario = launchPastNotice()
        card("Adorable").requestFocus()
        press(Key.Enter)
        english.requestFocus().assertIsFocused()

        pressBack(scenario)

        detailOf("Adorable").assertDoesNotExist()
        card("Adorable").assertIsFocused()
    }

    // It gives the focus back once, as it closes: everything else has the focus where the player puts it.
    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun beforeTheCardClosesTheFocusEntersTheListAsAnywhereElse() {
        launchPastNotice()
        openWithTheKeyboard("Adorable")
        // The last control of the card.
        portuguese.requestFocus().assertIsFocused()

        press(Key.Tab)
        search.assertIsFocused()

        portuguese.requestFocus()
        text(R.string.kind_ages).requestFocus().assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aControlOfTheListWithTheFocusAsTheCardClosesKeepsIt() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")
        english.requestFocus()
        text(R.string.kind_ages).requestFocus().assertIsFocused()

        pressBack(scenario)

        text(R.string.kind_ages).assertIsFocused()
    }

    // The cards passed on the way have the focus too.
    private fun walksToTheOpenCardAndBack(name: String) {
        val scenario = launchPastNotice()
        openWithTheKeyboard(name)
        val besideTheList =
            compose
                .onRoot()
                .fetchSemanticsNode()
                .size.width / 2
        val walked = mutableListOf<String?>()
        while (focusedNode().positionInRoot.x < besideTheList) {
            walked += focused()
            assertTrue("never at the open card: $walked", walked.size < 10)
            press(Key.DirectionRight)
        }
        assertTrue("$walked", walked.size > 1)

        pressBack(scenario)

        detailOf(name).assertDoesNotExist()
        card(name).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun walkingToTheOpenCardWithTheArrowsReturnsTheFocusToTheOneInTheFirstColumn() =
        walksToTheOpenCardAndBack("Adorable")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun walkingToTheOpenCardWithTheArrowsReturnsTheFocusToTheOneInTheSecondColumn() =
        walksToTheOpenCardAndBack("Altruistic")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardClosedAfterAndroidClosesTheAppReturnsTheFocusToIt() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")

        val restored = killAndRestore(scenario)
        detailOf("Adorable").assertIsDisplayed()
        pressBack { restored.dispatchKeyEvent(it) }

        detailOf("Adorable").assertDoesNotExist()
        card("Adorable").assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aControlOfTheListKeepsTheFocusAlsoAfterAndroidClosesTheApp() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")

        val restored = killAndRestore(scenario)
        text(R.string.kind_ages).requestFocus().assertIsFocused()
        pressBack { restored.dispatchKeyEvent(it) }

        text(R.string.kind_ages).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aClickOfAMouseOnAnotherCardTakesTheFocusFromTheOneAKeyboardOpened() {
        launchPastNotice()
        openWithTheKeyboard("Adorable")
        english.requestFocus()

        card("Altruistic").performMouseInput { click() }
        compose.waitForIdle()

        detailOf("Altruistic").assertIsDisplayed()
        card("Adorable").assertIsNotFocused()
    }

    @Test
    fun backFromAnotherScreenDoesNotReturnTheFocusToACardClosedBefore() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")
        pressBack(scenario)
        card("Adorable").assertIsFocused()

        listOf(R.string.about, R.string.dock_score).forEach {
            button(it).requestFocus()
            press(Key.Enter)
            button(R.string.about).assertDoesNotExist()
            pressBack(scenario)

            button(R.string.about).assertExists()
            card("Adorable").assertIsNotFocused()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theKeyboardGoesFromTheSearchToTheInfoButtonAndThenToTheOpenCard() {
        launchPastNotice()
        openWithTheKeyboard("Adorable")
        search.requestFocus()

        press(Key.DirectionRight)
        button(R.string.about).assertIsFocused()
        press(Key.DirectionRight)
        button(R.string.back).assertIsFocused()

        search.requestFocus()
        press(Key.Tab)
        button(R.string.about).assertIsFocused()
    }

    // Beside a card the header has the title above the search here, and closes.
    @Test
    @Config(qualifiers = "w852dp-h883dp-xhdpi")
    fun theHeaderBesideACardOpensForItsButtonThatTakesTheFocus() {
        launchPastNotice()
        openWithTheKeyboard("Adorable")
        compose.onNode(scrollingList and !cardPage).performTouchInput { swipeUp() }
        button(R.string.about).assertIsNotDisplayed()

        button(R.string.about).requestFocus()

        button(R.string.about).assertIsFocused().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardOpenBesideTheListHasTheFocusInTheListAfterAbout() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")
        button(R.string.about).requestFocus()
        press(Key.Enter)
        text(R.string.about).assertIsDisplayed()

        pressBack(scenario)

        detailOf("Adorable").assertIsDisplayed()
        card("Adorable").assertIsFocused()
        pressBack(scenario)
        compose.onNode(cardPage).assertDoesNotExist()
        card("Adorable").assertIsFocused()
    }

    // Boredom has no control below its back button, and at this size of text its page is longer than the window.
    private fun theArrowsReachBothEndsOfACard() {
        RuntimeEnvironment.setFontScale(2f)
        launchPastNotice()
        scrollListTo(cardNamed("Boredom"))
        card("Boredom").requestFocus()
        press(Key.Enter)
        // In a short window its name starts below the end.
        detailOf("Boredom").assertExists()
        button(R.string.back).requestFocus()
        val page = { compose.onNode(cardPage).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange] }
        assertTrue("it fits", page().maxValue() > 0f)

        // At either end the arrow moves the focus on, beside the list to the list.
        listOf(Key.DirectionDown to page().maxValue(), Key.DirectionUp to 0f).forEach { (key, end) ->
            repeat(6) { if (page().value() != end) press(key) }
            assertEquals(end, page().value(), 0f)
            button(R.string.back).assertIsFocused()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun theArrowsReachBothEndsOfACardOnAPhone() = theArrowsReachBothEndsOfACard()

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theArrowsReachBothEndsOfACardBesideTheList() = theArrowsReachBothEndsOfACard()

    @Test
    fun aGroupKeepsTheFocusAlsoAfterACardWasOpenedAndClosed() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")
        pressBack(scenario)
        search.performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).requestFocus()

        press(Key.Enter)
        compose.onNode(openGroup("Kidney", 6)).assertIsFocused()

        press(Key.Enter)
        compose.onNode(collapsedStack("Kidney", 6)).assertIsFocused()
    }

    @Test
    fun theBackGestureReturnsTheFocusToTheCardAndACancelledOneTakesNothing() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")
        button(R.string.back).requestFocus()

        gesture(scenario) { dispatchOnBackCancelled() }
        detailOf("Adorable").assertIsDisplayed()
        card("Adorable").assertDoesNotExist()
        button(R.string.back).assertIsFocused()

        gesture(scenario) { onBackPressed() }
        card("Adorable").assertIsFocused()
    }

    @Test
    fun aCardClosedAfterTheScreenIsMadeAgainReturnsTheFocusToIt() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")

        scenario.recreate()
        compose.waitForIdle()
        pressBack(scenario)

        card("Adorable").assertIsFocused()
    }

    @Test
    @Config(qualifiers = UNFOLDED)
    fun aCardClosedAfterThePhoneIsFoldedAndUnfoldedReturnsTheFocusToIt() {
        val scenario = launchPastNotice()
        openWithTheKeyboard("Adorable")

        listOf("w411dp-h891dp-xxhdpi", UNFOLDED).forEach {
            RuntimeEnvironment.setQualifiers(it)
            scenario.recreate()
            compose.waitForIdle()
            detailOf("Adorable").assertIsDisplayed()
        }
        pressBack(scenario)

        detailOf("Adorable").assertDoesNotExist()
        card("Adorable").assertIsFocused()
    }

    // The card is farther down the narrow list.
    @Test
    fun aCardClosedAfterTheWindowNarrowsReturnsTheFocusToIt() {
        listOf(1000 to 411, 1280 to 600).forEach { (from, to) ->
            RuntimeEnvironment.setQualifiers("w${from}dp-h900dp-xhdpi")
            val scenario = launchPastNotice()
            scrollTheListBy(1_900f)
            val name = lastInTheList()
            openWithTheKeyboard(name)

            RuntimeEnvironment.setQualifiers("w${to}dp-h900dp-xhdpi")
            scenario.recreate()
            pressBack(scenario)

            assertInSight(name)
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun aKeyThatClosesACardOpenedByTouchDoesNotGiveItTheFocus() {
        touch()
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        detailOf("Adorable").assertIsDisplayed()
        // As a key leaves touch mode in an open window.
        scenario.onActivity { it.window.decorView.requestFocusFromTouch() }
        compose.waitForIdle()

        pressBack(scenario)

        card("Adorable").assertIsDisplayed().assertIsNotFocused()
    }

    @Test
    fun backFromACardOpenedByTouchFocusesNothing() {
        touch()
        val scenario = launchPastNotice()
        card("Adorable").performClick()

        pressBack(scenario)

        compose.onNode(isFocused()).assertDoesNotExist()
    }

    @Test
    fun theHeaderOpensForItsButtonThatTakesTheFocus() {
        launchPastNotice()
        scrollListTo(cardNamed("Altruistic"))
        compose.onNode(scrollingList).performTouchInput { swipeUp() }
        button(R.string.about).assertIsNotDisplayed()

        button(R.string.about).requestFocus()

        button(R.string.about).assertIsFocused().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun theNoticeScrollsWithTheKeyboardWhereItDoesNotFit() {
        RuntimeEnvironment.setFontScale(2f)
        launch()

        scrollsWithTheKeyboard(
            scrollingList and hasAnyDescendant(hasText(string(R.string.unofficial_notice))),
            above = string(R.string.got_it),
        )
    }

    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun theQuestionScrollsWithTheKeyboardWhereItDoesNotFit() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        askToEndTheGame(scenario)

        scrollsWithTheKeyboard(hasText(string(R.string.replace_game_question)), above = string(R.string.cancel))
    }

    private fun scrollsWithTheKeyboard(
        text: SemanticsMatcher,
        above: String,
    ) {
        val scroll = { compose.onNode(text).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange] }
        assertTrue("it fits", scroll().maxValue() > 0f)
        compose.onNode(hasText(above)).requestFocus()

        // It gives the focus back to the button once its end shows.
        pressInDialog(Key.DirectionUp, above)
        assertNotEquals(above, focused())
        repeat(40) { if (focused() != above) pressInDialog(Key.DirectionDown, above) }

        assertEquals(above, focused())
        assertEquals(scroll().maxValue(), scroll().value())

        repeat(40) { if (scroll().value() > 0f) pressInDialog(Key.DirectionUp, above) }
        assertEquals(0f, scroll().value())
    }

    @Test
    fun aNoticeThatFitsHasOnlyItsButtonToFocus() {
        launch()
        compose.waitForIdle()

        repeat(3) {
            pressInDialog(Key.Tab, string(R.string.got_it))
            assertEquals(string(R.string.got_it), focused())
        }
    }

    private fun pressInDialog(
        key: Key,
        button: String,
    ) {
        compose.onNode(isRoot() and hasAnyDescendant(hasText(button))).performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }
}

private val RingInk = Color(0xFF23173B)

private const val UNFOLDED = "w1280dp-h800dp-xhdpi"

private val Catastrophes =
    listOf(
        "AI Takeover",
        "Deus Ex Machina",
        "Glacial Meltdown",
        "Grey Goo",
        "Ice Age",
        "Mass Extinction",
        "Mega Tsunami",
        "Nuclear Winter",
        "Overpopulation",
        "Pulse Event",
        "Retrovirus",
        "Solar Flare",
        "Super Volcano",
        "The Big One",
        "The Four Horsemen",
    )
