package dev.nycocado.atlas

import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.view.inputmethod.InputMethodManager
import androidx.activity.BackEventCompat
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.carddetail.ArdentGrip
import dev.nycocado.atlas.carddetail.CardDetailContent
import dev.nycocado.atlas.ui.component.ReadingColumn
import dev.nycocado.atlas.ui.component.readInTurn
import dev.nycocado.atlas.ui.component.readsText
import dev.nycocado.atlas.ui.component.rememberPageReading
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MdRadius
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import kotlin.math.sqrt

// A card read with a keyboard where it doesn't fit its window: its texts take the focus too. A text says nothing about its focus,
// which TalkBack would read, so a test sees it by its ring. Adorable, Boredom and Age of Dracula, which cites Vampirism, are as in
// assets/doomlings/classic/cards.json, and the first and the last have a language selector (testPortuguese).
@HiltAndroidTest
@Config(qualifiers = "w360dp-h560dp-xhdpi")
class CardReadingTest : AtlasBehaviorTest() {
    @Before
    fun keyboard() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private val density get() = Density(context.resources.displayMetrics.density)

    private fun px(dp: Int) = with(density) { dp.dp.toPx() }

    private fun press(
        key: Key,
        shift: Boolean = false,
    ) {
        compose.onRoot().performKeyInput { if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key) }
        compose.waitForIdle()
    }

    private fun open(name: String) {
        if (name.startsWith("Age of")) text(R.string.kind_ages).performClick()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(0) }
        val inTheList = if (name.startsWith("Age of")) described(name) else cardNamed(name)
        scrollListTo(inTheList)
        compose.onNode(inTheList).requestFocus()
        press(Key.Enter)
        this.name = name
        button(R.string.back).requestFocus()
        compose.waitForIdle()
        assertTrue("it fits", length > 0f)
    }

    private fun openTheTreasure(expanded: Boolean = false): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        scenario.onActivity {
            it.setContent {
                AtlasTheme { CardDetailContent(ArdentGrip, tilt = -3f, onBack = {}, initialStoryExpanded = expanded) }
            }
        }
        name = ArdentGrip.name
        button(R.string.back).requestFocus()
        compose.waitForIdle()
        return scenario
    }

    private var name = ""
    private val page get() = compose.onNode(cardPage).fetchSemanticsNode()
    private val scroll get() = page.config[SemanticsProperties.VerticalScrollAxisRange]
    private val length get() = scroll.maxValue()

    // The texts of the card in its bubbles, from the top, without what heads an effect, like "RUSH".
    private val texts: List<SemanticsNode>
        get() {
            val inBubble = detailOf(name).fetchSemanticsNode().positionInRoot.x + px(18)
            return page
                .descendants()
                .filter { SemanticsProperties.Text in it.config && it.positionInRoot.x in inBubble - 2..inBubble + 2 }
                .filter { SemanticsProperties.Role !in it.config && it.words != it.words.uppercase() }
                .sortedBy { it.positionInRoot.y }
                .toList()
        }

    private fun SemanticsNode.descendants(): Sequence<SemanticsNode> =
        children.asSequence().flatMap { sequenceOf(it) + it.descendants() }

    private val SemanticsNode.words
        get() =
            config.getOrNull(SemanticsProperties.ContentDescription)?.first()
                ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                ?: ""

    // By what is drawn: the ring's outer line passes between 6 and 9dp from the left of a text's place, where nothing else is as
    // dark for this long.
    private fun ringed(): ClosedFloatingPointRange<Float>? {
        val beside = (detailOf(name).fetchSemanticsNode().positionInRoot.x - with(density) { 7.5.dp.toPx() }).toInt()
        val screen =
            compose
                .onAllNodes(isRoot())
                .onFirst()
                .captureToImage()
                .toPixelMap()
        val runs = mutableListOf<IntRange>()
        var from = -1
        for (y in 0..screen.height) {
            val dark = y < screen.height && screen[beside, y] == Ink
            if (dark && from < 0) from = y
            if (!dark && from >= 0) {
                if (y - from > px(5)) runs += from until y
                from = -1
            }
        }
        assertTrue("rings at $runs", runs.size <= 1)
        return runs.singleOrNull()?.let { it.first.toFloat()..it.last.toFloat() }
    }

    // What has the focus, which has to be in sight: a text by its first word, "name" for the name with its pills, and "link" for
    // a cited name.
    private fun focused(): String {
        val ring = ringed()
        val control = compose.onAllNodes(isFocused()).fetchSemanticsNodes().singleOrNull()
        assertTrue("both $ring and ${control?.words}", (ring == null) != (control == null))
        if (control != null) {
            assertEquals("$control is cut", control.size.height.toFloat(), control.boundsInRoot.height, 1f)
            return if (SemanticsProperties.LinkTestMarker in control.config) "link" else control.words
        }
        val text =
            texts.firstOrNull {
                it.positionInRoot.y < ring!!.endInclusive &&
                    it.positionInRoot.y + it.size.height > ring.start
            }
        return text?.words?.substringBefore(' ') ?: "name"
    }

    // Each thing that takes the focus until the page goes no further, once however long it keeps it.
    private fun walk(
        key: Key,
        see: () -> Unit = {},
    ): List<String> {
        val walked = mutableListOf(focused())
        repeat(80) {
            val before = scroll.value()
            press(key)
            see()
            val now = focused()
            if (now == walked.last() && scroll.value() == before) return walked
            if (now != walked.last()) walked += now
        }
        error("no end: $walked")
    }

    @Test
    fun theArrowsGoFromOneTextOrControlToTheNextAndBackTheSameWay() {
        listOf(1f, 2f).forEach { size ->
            RuntimeEnvironment.setFontScale(size)
            val scenario = launchPastNotice()
            open("Age of Dracula")

            val down = walk(Key.DirectionDown)
            assertEquals(listOf(string(R.string.back), "name", "English", "Discard", "If", "link"), down)
            assertEquals(length, scroll.value(), px(8))

            assertEquals(down.reversed(), walk(Key.DirectionUp))
            assertEquals(0f, scroll.value(), px(8))
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun upFromTheEndOfACardDoesNotJumpToItsFirstControl() {
        RuntimeEnvironment.setFontScale(2f)
        launchPastNotice()
        open("Adorable")
        repeat(20) { press(Key.DirectionDown) }
        assertEquals(length, scroll.value(), px(8))
        val end = scroll.value()

        press(Key.DirectionUp)

        assertTrue("from $end to ${scroll.value()}", end - scroll.value() <= page.size.height / 2f)
        button(R.string.back).assertIsNotFocused()
        focused()
    }

    // A mouse's wheel moves the page and leaves the focus where it was.
    @Test
    fun theArrowsGoOnFromWhatIsInSight() {
        launchPastNotice()
        open("Age of Dracula")
        scrollCardToItsEnd()
        val end = scroll.value()
        press(Key.DirectionUp)
        assertEquals("link", focused())
        assertEquals(end, scroll.value())

        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        compose.waitForIdle()
        press(Key.DirectionDown)
        assertEquals(string(R.string.back), focused())
    }

    // Each press comes while the page still scrolls from the one before.
    @Test
    fun anArrowHeldDownGoesTheSameWay() {
        RuntimeEnvironment.setFontScale(2f)
        launchPastNotice()
        open("Age of Dracula")
        val one = walk(Key.DirectionDown).last() to scroll.value()
        walk(Key.DirectionUp)

        listOf(
            Key.DirectionDown to one,
            Key.DirectionUp to (string(R.string.back) to scroll.value()),
        ).forEach { (key, end) ->
            compose.mainClock.autoAdvance = false
            repeat(40) {
                compose.onRoot().performKeyInput { pressKey(key) }
                compose.mainClock.advanceTimeByFrame()
            }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            assertEquals(end, focused() to scroll.value())
        }
    }

    private fun everyLineShows() {
        val shown = mutableListOf<ClosedFloatingPointRange<Float>>()
        val see = {
            val top = scroll.value()
            shown += top..top + page.size.height
        }
        listOf(Key.DirectionDown, Key.DirectionUp).forEach { key ->
            shown.clear()
            see()
            walk(key, see)
            val lines = texts + detailOf(name).fetchSemanticsNode()
            lines.forEach { text ->
                val top = text.positionInRoot.y + scroll.value()
                val line = px(12)
                var y = top + line
                while (y < top + text.size.height - line) {
                    assertTrue("${text.words} at $y, only $shown", shown.any { y - line in it && y + line in it })
                    y += line
                }
            }
        }
    }

    // The last window is filled by the picture, or by a line or two.
    @Test
    fun everyLineOfACardShowsBothWays() {
        listOf("w360dp-h560dp", "w640dp-h360dp-land", "w320dp-h240dp-land").forEach { window ->
            listOf(1f, 2f).forEach { size ->
                RuntimeEnvironment.setQualifiers("$window-xhdpi")
                RuntimeEnvironment.setFontScale(size)
                val scenario = openTheTreasure(expanded = true)
                everyLineShows()
                scenario.close()
                process.restart()
            }
        }
    }

    @Test
    fun aLongStoryIsReadBothWays() {
        listOf("w360dp-h640dp", "w640dp-h360dp-land").forEach {
            RuntimeEnvironment.setQualifiers("$it-xhdpi")
            val scenario = openTheTreasure(expanded = true)

            val down = walk(Key.DirectionDown)
            assertEquals(listOf(string(R.string.back), "name", "My", string(R.string.story_less), "Set", "Draw"), down)
            assertEquals(down.reversed(), walk(Key.DirectionUp))
            scenario.close()
            process.restart()
        }
    }

    // The panel stays, with the back button in it.
    @Test
    fun theTextsBesideTheCardAreReadBothWays() {
        listOf("w914dp-h411dp" to 1f, "w914dp-h411dp" to 2f, "w840dp-h240dp" to 1f).forEach { (window, size) ->
            RuntimeEnvironment.setQualifiers("$window-land-xhdpi")
            RuntimeEnvironment.setFontScale(size)
            val scenario = openTheTreasure(expanded = true)
            assertTrue("it fits", length > 0f)

            val down = walk(Key.DirectionDown)
            assertEquals(listOf(string(R.string.back), "name", "My", string(R.string.story_less), "Set", "Draw"), down)
            assertEquals(length, scroll.value(), px(8))
            assertEquals(down.reversed(), walk(Key.DirectionUp))
            assertEquals(0f, scroll.value())
            everyLineShows()
            scenario.close()
            process.restart()
        }
    }

    // By a mouse's wheel, which leaves the focus on the back button. The story is longer than the window.
    @Test
    @Config(qualifiers = "w914dp-h411dp-land-xhdpi")
    fun downFromTheBackButtonGoesToTheTextInSightBesideTheCardAndSkipsNothing() {
        RuntimeEnvironment.setFontScale(2f)
        openTheTreasure(expanded = true)
        val story = texts.first().run { positionInRoot.y + size.height / 3 }
        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, story) }
        compose.waitForIdle()
        val before = scroll.value()

        press(Key.DirectionUp)
        assertEquals(string(R.string.back) to before, focused() to scroll.value())
        press(Key.DirectionDown)

        assertEquals("My" to before, focused() to scroll.value())
    }

    // Its control goes far below as the story opens over it.
    @Test
    fun aStoryThatOpensHasTheFocusWhereItsControlLeavesTheWindow() {
        openTheTreasure()
        repeat(9) { if (focused() != string(R.string.story_more)) press(Key.DirectionDown) }
        assertEquals(string(R.string.story_more), focused())
        val before = scroll.value()

        press(Key.Enter)
        assertEquals("My", focused())
        assertEquals(before, scroll.value())

        repeat(9) { if (focused() != string(R.string.story_less)) press(Key.DirectionDown) }
        assertEquals(string(R.string.story_less), focused())
        press(Key.Enter)
        assertEquals(string(R.string.story_more), focused())
    }

    @Test
    fun aStoryThatMakesThePageLongerThanItsWindowKeepsTheFocusOnItsControl() {
        RuntimeEnvironment.setQualifiers("w360dp-h1130dp-xhdpi")
        openTheTreasure()
        assertEquals(0f, length)
        compose.onNode(hasText(string(R.string.story_more))).requestFocus()

        press(Key.Enter)

        assertTrue("it fits", length > 0f)
        assertEquals(string(R.string.story_less), focused())
        press(Key.DirectionDown)
        assertEquals("Set", focused())
    }

    @Test
    fun tabStopsAtEachTextInItsPlaceAndGoesOnFromTheLast() {
        launchPastNotice()
        open("Age of Dracula")
        val stops = listOf(string(R.string.back), "name", "English", "Português", "Discard", "If", "link")

        assertEquals(stops, stops.map { focused().also { press(Key.Tab) } })
        // Around from the last to the first.
        assertEquals(stops.first(), focused())
        press(Key.Tab, shift = true)
        assertEquals(stops.reversed(), stops.map { focused().also { press(Key.Tab, shift = true) } })
    }

    @Test
    fun aCardThatFitsHasOnlyItsControlsToFocus() {
        RuntimeEnvironment.setQualifiers("w411dp-h891dp-xhdpi")
        launchPastNotice()
        card("Adorable").requestFocus()
        press(Key.Enter)
        name = "Adorable"
        assertEquals(0f, length)
        button(R.string.back).requestFocus()

        val stops = List(3) { focused().also { press(Key.Tab) } }

        assertEquals(listOf(string(R.string.back), "English", "Português"), stops)
    }

    @Test
    fun enterOnATextDoesNothing() {
        launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "If") press(Key.DirectionDown) }
        val before = scroll.value()

        listOf(Key.Enter, Key.DirectionCenter, Key.Spacebar).forEach { press(it) }

        assertEquals("If", focused())
        assertEquals(before, scroll.value())
    }

    // Beside the list, with a card long enough for its window.
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theLeftArrowGoesFromATextToTheListAndTheRightOneBackToTheCard() {
        launchPastNotice()
        compose.onNode(cardNamed("Adorable")).requestFocus()
        press(Key.Enter)
        name = "Adorable"
        button(R.string.back).requestFocus()
        press(Key.DirectionDown)
        assertEquals("name", focused())

        press(Key.DirectionLeft)
        assertTrue(card("Adorable").fetchSemanticsNode().config[SemanticsProperties.Focused])

        press(Key.DirectionRight)
        repeat(3) {
            if (compose
                    .onAllNodes(
                        isFocused(),
                    ).fetchSemanticsNodes()
                    .any { !it.isInTheCard() }
            ) {
                press(Key.DirectionRight)
            }
        }
        assertTrue(focused() in listOf(string(R.string.back), "name", "English"))
    }

    private fun SemanticsNode.isInTheCard() = positionInRoot.x >= page.positionInRoot.x

    // A language is reached from the list's side only past the texts, and the left arrow goes past them as well.
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theLeftArrowGoesFromALanguageToTheListPastTheTexts() {
        launchPastNotice()
        compose.onNode(cardNamed("Adorable")).requestFocus()
        press(Key.Enter)
        name = "Adorable"
        compose.onNode(isSelectable() and hasText("English")).requestFocus()

        press(Key.DirectionLeft)

        assertTrue(card("Adorable").fetchSemanticsNode().config[SemanticsProperties.Focused])
    }

    @Test
    fun aCitedCardGivesTheFocusBackToItsName() {
        val scenario = launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "link") press(Key.DirectionDown) }
        val before = scroll.value()

        press(Key.Enter)
        detailOf("Vampirism").assertExists()
        pressBack(scenario)

        assertEquals("link", focused())
        assertEquals(before, scroll.value())
    }

    // The gesture shows the card below while the cited one is still open.
    @Test
    fun aBackGestureLetGoLeavesTheFocusInTheCitedCard() {
        val scenario = launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "link") press(Key.DirectionDown) }
        press(Key.Enter)
        button(R.string.back).requestFocus()

        scenario.onActivity {
            it.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0.1f, 0.5f, 0.2f, BackEventCompat.EDGE_LEFT),
            )
            it.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(0.3f, 0.5f, 0.5f, BackEventCompat.EDGE_LEFT),
            )
        }
        compose.waitForIdle()
        scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        name = "Vampirism"
        assertEquals(string(R.string.back), focused())

        pressBack(scenario)
        name = "Age of Dracula"
        assertEquals("link", focused())
    }

    @Test
    fun aCitedCardOpenedByTouchGivesTheFocusBackToNothing() {
        touch()
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).performClick()
        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()
        detailOf("Vampirism").assertExists()

        pressBack(scenario)

        assertEquals(0, compose.onAllNodes(isFocused()).fetchSemanticsNodes().size)
    }

    @Test
    fun aCardMadeAgainAsThePhoneTurnsKeepsTheFocusInSight() {
        val scenario = launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "Discard") press(Key.DirectionDown) }

        RuntimeEnvironment.setQualifiers("w640dp-h360dp-land-xhdpi")
        scenario.recreate()
        compose.waitForIdle()

        assertEquals("Discard", focused())
    }

    @Test
    fun anotherLanguageLeavesTheFocusOnItAndTheArrowsGoOnFromThere() {
        launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "English") press(Key.DirectionDown) }
        press(Key.DirectionRight)

        press(Key.Enter)

        assertEquals("Português", focused())
        press(Key.DirectionDown)
        assertEquals(texts.first().words.substringBefore(' '), focused())
        press(Key.DirectionUp)
        press(Key.DirectionUp)
        assertEquals("name", focused())
    }

    // What TalkBack is told doesn't change with a keyboard.
    @Test
    fun theTextsSayNothingOfTheFocusTheyTake() {
        val told = {
            val scenario = launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(described("Age of Dracula")).performClick()
            compose.waitForIdle()
            name = "Age of Dracula"
            val nodes =
                page
                    .descendants()
                    .map { node ->
                        "${node.config.map { it.key.name }.sorted()} ${node.size}"
                    }.joinToString("\n")
            scenario.close()
            process.restart()
            nodes
        }
        val byKeyboard = told()
        touch()
        assertEquals(told(), byKeyboard)
    }

    @Test
    @Config(shadows = [Sounds::class])
    fun anArrowThatMovesTheFocusSoundsAsAnywhereElse() {
        launchPastNotice()
        open("Boredom")
        Sounds.played.clear()

        press(Key.DirectionDown)
        assertEquals("name", focused())
        press(Key.DirectionUp)

        assertEquals(string(R.string.back), focused())
        assertEquals(listOf(SoundEffectConstants.NAVIGATION_DOWN, SoundEffectConstants.NAVIGATION_UP), Sounds.played)
    }

    // The page gets shorter than where the arrow before was taking it.
    @Test
    fun theArrowsGoOnWhileAStoryCloses() {
        listOf(3, 6, 9).forEach { first ->
            listOf(5, 9, 15).forEach { gap ->
                val scenario = openTheTreasure(expanded = true)
                repeat(20) { if (focused() != string(R.string.story_less)) press(Key.DirectionDown) }
                compose.mainClock.autoAdvance = false
                compose.onRoot().performKeyInput { pressKey(Key.Enter) }
                repeat(first) { compose.mainClock.advanceTimeByFrame() }
                repeat(4) {
                    compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
                    repeat(gap) { compose.mainClock.advanceTimeByFrame() }
                }
                compose.mainClock.autoAdvance = true
                compose.waitForIdle()
                focused()
                scenario.close()
                process.restart()
            }
        }
    }

    @Test
    fun aStoryThatClosesLeavesTheFocusOnItsControl() {
        val windows = listOf("w360dp-h560dp" to 1f, "w640dp-h360dp-land" to 1f, "w640dp-h360dp-land" to 2f)
        windows.forEach { (window, size) ->
            RuntimeEnvironment.setQualifiers("$window-xhdpi")
            RuntimeEnvironment.setFontScale(size)
            val scenario = openTheTreasure(expanded = true)
            repeat(30) { if (focused() != string(R.string.story_less)) press(Key.DirectionDown) }

            press(Key.Enter)

            assertEquals(string(R.string.story_more), focused())
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun theSideArrowsGoOnlyToWhatIsAtTheSide() {
        launchPastNotice()
        open("Age of Dracula")
        listOf("name", "English", "Discard", "If", "link").forEach { from ->
            repeat(9) { if (focused() != from) press(Key.DirectionDown) }
            val before = scroll.value()

            press(Key.DirectionLeft)
            assertEquals(from, focused())
            press(Key.DirectionRight)
            assertEquals(if (from == "English") "Português" else from, focused())

            assertEquals(before, scroll.value())
            if (from == "English") press(Key.DirectionLeft)
            assertEquals(from, focused())
        }
    }

    private val linkToVampirism
        get() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LinkTestMarker))

    private fun openTheCitedCardBesideTheList(): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).requestFocus()
        press(Key.Enter)
        linkToVampirism.requestFocus()
        press(Key.Enter)
        detailOf("Vampirism").assertExists()
        return scenario
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCitedCardBesideTheListHasTheFocusAndGivesItBack() {
        val scenario = openTheCitedCardBesideTheList()
        button(R.string.back).assertIsFocused()

        pressBack(scenario)

        linkToVampirism.assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCitedCardThatClosesTakesTheFocusFromNothingElse() {
        val places =
            listOf(
                compose.onNode(hasSetTextAction()),
                compose.onNode(described("Age of Dracula")),
                button(R.string.dock_cards),
            )
        places.forEach { elsewhere ->
            val scenario = openTheCitedCardBesideTheList()
            elsewhere.requestFocus()
            compose.waitForIdle()

            pressBack(scenario)

            detailOf("Vampirism").assertDoesNotExist()
            elsewhere.assertIsFocused()
            scenario.close()
            process.restart()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardThatLoadsAgainHasItsFocusBackUnlessThePlayerWentElsewhere() {
        listOf(false, true).forEach { elsewhere ->
            val scenario = launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(described("Age of Dracula")).requestFocus()
            press(Key.Enter)
            linkToVampirism.requestFocus()
            compose.waitForIdle()

            killAndRestore(scenario) {
                if (elsewhere) {
                    button(R.string.dock_cards).requestFocus()
                    press(Key.DirectionDown)
                }
            }

            (if (elsewhere) button(R.string.dock_score) else linkToVampirism).assertIsFocused()
            closeScreens()
            process.restart()
        }
    }

    private val search get() = compose.onNode(hasSetTextAction())

    private val onScreenKeyboard get() = shadowOf(context.getSystemService(InputMethodManager::class.java))

    // On the search, the focus opens Android's on-screen keyboard, even for the instant before something else takes it.
    private fun theSearchStaysOutOfIt(
        frames: Int = 60,
        change: () -> Unit,
    ) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        change()
        repeat(frames) {
            compose.onNode(hasSetTextAction() and isFocused()).assertDoesNotExist()
            assertFalse("on frame $it", onScreenKeyboard.isSoftInputVisible)
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertFalse(onScreenKeyboard.isSoftInputVisible)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theFocusGoesFromOneCardToAnotherAndNotThroughTheSearch() {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).requestFocus()
        press(Key.Enter)
        linkToVampirism.requestFocus()

        theSearchStaysOutOfIt { compose.onRoot().performKeyInput { pressKey(Key.Enter) } }
        button(R.string.back).assertIsFocused()

        theSearchStaysOutOfIt { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
        linkToVampirism.assertIsFocused()

        theSearchStaysOutOfIt { scenario.recreate() }
        linkToVampirism.assertIsFocused()

        theSearchStaysOutOfIt {
            killAndRestore(scenario) {
                search.assertIsNotFocused()
                assertFalse(onScreenKeyboard.isSoftInputVisible)
            }
        }
        linkToVampirism.assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theFocusGoesFromACardToItsPlaceInTheListAndNotThroughTheSearch() {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).requestFocus()
        press(Key.Enter)
        linkToVampirism.requestFocus()

        theSearchStaysOutOfIt { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }

        compose.onNode(described("Age of Dracula")).assertIsFocused()
    }

    // What counts is what the player has in hand as the card closes, not what opened it.
    @Test
    fun aCardOpenedByTouchAndLeftWithTheKeyboardGivesTheFocusToItsPlaceInTheList() {
        listOf("w891dp-h411dp-land", "w1280dp-h800dp", "w360dp-h560dp").forEach { window ->
            listOf(false, true).forEach { throughVampirism ->
                RuntimeEnvironment.setQualifiers("$window-xhdpi")
                touch()
                val scenario = launchPastNotice()
                text(R.string.kind_ages).performClick()
                compose.onNode(described("Age of Dracula")).performClick()
                tellTouchMode(scenario, false)
                linkToVampirism.requestFocus()
                if (throughVampirism) {
                    press(Key.Enter)
                    pressBack(scenario)
                    linkToVampirism.assertIsFocused()
                }

                theSearchStaysOutOfIt { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }

                compose.onNode(described("Age of Dracula")).assertIsFocused()
                scenario.close()
                process.restart()
            }
        }
    }

    @Test
    fun aCardOpenedAndClosedByTouchLeavesTheListWithoutARing() {
        listOf("w891dp-h411dp-land", "w1280dp-h800dp", "w360dp-h560dp").forEach { window ->
            RuntimeEnvironment.setQualifiers("$window-xhdpi")
            touch()
            val scenario = launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(described("Age of Dracula")).performClick()

            theSearchStaysOutOfIt { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }

            compose.onNode(isFocused()).assertDoesNotExist()
            scenario.close()
            process.restart()
        }
    }

    private fun assertBackGoesToTheLink(back: () -> Unit) {
        back()
        linkToVampirism.assertIsFocused()
        assertFalse(onScreenKeyboard.isSoftInputVisible)
    }

    private fun visitTheList() {
        press(Key.DirectionLeft)
        compose.onNode(described("Age of Dracula")).assertIsFocused()
        repeat(6) { if (!isOnBack()) press(Key.DirectionRight) }
        button(R.string.back).assertIsFocused()
    }

    private fun isOnBack() = button(R.string.back).fetchSemanticsNode().config[SemanticsProperties.Focused]

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun aVisitToTheListEndsAsACardHasTheFocusAgain() {
        listOf(false, true).forEach { turns ->
            val scenario = openTheCitedCardBesideTheList()
            visitTheList()
            if (turns) scenario.recreate()
            compose.waitForIdle()
            button(R.string.back).assertIsFocused()

            assertBackGoesToTheLink { pressBack(scenario) }
            scenario.close()
            process.restart()
        }
    }

    // What Android does at a touch and at a key, before the app sees either. The method is hidden.
    private fun tellTouchMode(
        scenario: ActivityScenario<MainActivity>,
        on: Boolean,
    ) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(on)
        scenario.onActivity {
            ReflectionHelpers.callInstanceMethod<Boolean>(
                ReflectionHelpers.callInstanceMethod<Any>(it.window.decorView, "getViewRootImpl"),
                "ensureTouchModeLocally",
                ClassParameter.from(Boolean::class.javaPrimitiveType, on),
            )
        }
        compose.waitForIdle()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun aFingerOnTheCitedCardLeavesTheLinkItsFocusForTheKeysAfterIt() {
        val scenario = openTheCitedCardBesideTheList()
        tellTouchMode(scenario, true)
        compose.onNode(cardPage).performTouchInput { click() }
        compose.waitForIdle()
        tellTouchMode(scenario, false)
        button(R.string.back).requestFocus()
        compose.waitForIdle()

        assertBackGoesToTheLink { pressBack(scenario) }
    }

    // Before the cards load there is nothing to give the focus to, and then the card isn't there to take it.
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theArrowsGoOnWhereNothingTookTheFocus() {
        listOf(Key.DirectionDown, Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight).forEach { key ->
            listOf(false, true).forEach { toScore ->
                val scenario = launchPastNotice()
                text(R.string.kind_ages).performClick()
                compose.onNode(described("Age of Dracula")).performClick()
                linkToVampirism.requestFocus()
                compose.waitForIdle()
                killAndRestore(scenario) {
                    if (toScore) {
                        button(R.string.dock_score).performClick()
                    } else {
                        val shown =
                            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(
                                Stage.RESUMED,
                            )
                        pressBack { shown.single().dispatchKeyEvent(it) }
                    }
                    compose.waitForIdle()
                }

                press(key)

                compose.onNode(isFocused()).assertExists("$key, score $toScore")
                closeScreens()
                process.restart()
            }
        }
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theCardsComeBackWithTheFocusOnTheOpenedCard() {
        listOf(false, true).forEach { byTouch ->
            launchPastNotice()
            text(R.string.kind_ages).performClick()
            val card = compose.onNode(described("Age of Dracula"))
            if (byTouch) {
                card.performClick()
            } else {
                card.requestFocus()
                press(Key.Enter)
            }
            linkToVampirism.requestFocus()
            button(R.string.dock_score).requestFocus()
            press(Key.Enter)
            button(R.string.dock_cards).requestFocus()

            theSearchStaysOutOfIt { compose.onRoot().performKeyInput { pressKey(Key.Enter) } }

            card.assertIsFocused()
            closeScreens()
            process.restart()
        }
    }

    @Test
    fun theSearchKeepsTheFocusBesideACardAsTheWindowTurns() {
        listOf("w891dp-h411dp-land-xhdpi", "w1280dp-h800dp-xhdpi").forEach { window ->
            RuntimeEnvironment.setQualifiers(window)
            val scenario = launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(described("Age of Dracula")).requestFocus()
            press(Key.Enter)
            search.requestFocus()
            compose.waitForIdle()

            scenario.recreate()
            compose.waitForIdle()

            search.assertIsFocused()
            scenario.close()
            process.restart()
        }
    }

    // How far a page goes in each frame while an arrow is held down, as Android repeats it, and then let go.
    private fun held(
        node: SemanticsNodeInteraction,
        repeats: Int,
    ): Pair<List<Float>, List<Float>> {
        val at = { node.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() }
        val view = (node.fetchSemanticsNode().root as ViewRootForTest).view
        val arrow = { action: Int, count: Int ->
            view.dispatchKeyEvent(KeyEvent(0, 0, action, KeyEvent.KEYCODE_DPAD_DOWN, count))
        }

        fun frames(count: Int) =
            List(count) {
                val before = at()
                compose.mainClock.advanceTimeByFrame()
                at() - before
            }
        compose.mainClock.autoAdvance = false
        arrow(KeyEvent.ACTION_DOWN, 0)
        frames(31)
        val down =
            (1..repeats).flatMap {
                arrow(KeyEvent.ACTION_DOWN, it)
                frames(3)
            }
        arrow(KeyEvent.ACTION_UP, 0)
        val after = frames(60)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        return down to after
    }

    private fun assertSmooth(
        node: SemanticsNodeInteraction,
        repeats: Int,
    ) {
        val (down, after) = held(node, repeats)
        // It starts from standing still.
        val going = down.drop(3)
        assertTrue("stops: $down", going.min() > 0f)
        assertTrue("rushes: $down", going.max() <= px(20))
        assertTrue("goes on: $after", after.drop(24).all { it == 0f })
    }

    @Test
    fun aHeldArrowReadsAtOneSpeed() {
        RuntimeEnvironment.setFontScale(2f)
        openTheTreasure(expanded = true)

        assertSmooth(compose.onNode(scrollingList), repeats = 25)

        focused()
    }

    @Test
    fun anArrowTheOtherWayTurnsAHeldOneAround() {
        RuntimeEnvironment.setFontScale(2f)
        (1..12).forEach { repeats ->
            val scenario = openTheTreasure(expanded = true)
            val view = (page.root as ViewRootForTest).view
            val arrow = {
                action: Int,
                code: Int,
                count: Int,
                ->
                view.dispatchKeyEvent(KeyEvent(0, 0, action, code, count))
            }
            compose.mainClock.autoAdvance = false
            arrow(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0)
            repeat(31) { compose.mainClock.advanceTimeByFrame() }
            (1..repeats).forEach {
                arrow(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, it)
                repeat(3) { compose.mainClock.advanceTimeByFrame() }
            }
            arrow(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0)
            val before = scroll.value()

            arrow(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, 0)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            // The name can be in sight already, and only takes the focus.
            val goesUp = scroll.value() < before || (scroll.value() == before && focused() == "name")
            assertTrue("$repeats: from $before to ${scroll.value()} on ${focused()}", goesUp)
            scenario.close()
            process.restart()
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun aHeldArrowReadsTheNoticeAtOneSpeed() {
        RuntimeEnvironment.setFontScale(2f)
        launch()
        val notice = compose.onNode(scrollingList and hasAnyDescendant(hasText(string(R.string.unofficial_notice))))
        notice.requestFocus()
        compose.waitForIdle()

        assertSmooth(notice, repeats = 5)
    }

    // With clear room between its ring and the edge of the window, or of the sheet beside the list.
    @Test
    fun aTextThatFitsComesWhole() {
        // What ringed() doesn't see of the ring, where it turns.
        val corner = MdRadius + 9.dp
        val turn = with(density) { (corner - sqrt((corner.value * 2 - 1.5f) * 1.5f).dp).toPx() }
        listOf("w891dp-h411dp-land", "w891dp-h360dp-land", "w360dp-h560dp", "w411dp-h891dp").forEach { window ->
            RuntimeEnvironment.setQualifiers("$window-xhdpi")
            val scenario = launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(described("Age of Dracula")).requestFocus()
            press(Key.Enter)
            name = "Age of Dracula"
            button(R.string.back).requestFocus()
            compose.waitForIdle()
            listOf(Key.DirectionDown, Key.DirectionUp).forEach { key ->
                walk(key) {
                    val ring = ringed() ?: return@walk
                    val edge = page.boundsInRoot
                    val room = if (window.endsWith("land")) px(8) else px(2)
                    val said = "$ring and $turn in $edge, $window"
                    assertTrue(
                        said,
                        ring.start - turn >= edge.top + px(2) && ring.endInclusive + turn <= edge.bottom - room,
                    )
                }
            }
            scenario.close()
            process.restart()
        }
    }

    // Coming back to the window it was read in, the page is where it was in the other one.
    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun aCitedNameComesBackWithTheRestOfItsTextAsThePhoneTurnsAndTurnsBack() {
        val scenario = launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "link") press(Key.DirectionDown) }

        listOf("w411dp-h891dp-port-xhdpi", "w891dp-h411dp-land-xhdpi").forEach { window ->
            RuntimeEnvironment.setQualifiers(window)
            scenario.recreate()
            compose.waitForIdle()

            assertEquals("link", focused())
            val text = texts.last()
            assertTrue(window, text.positionInRoot.y + text.size.height + px(8) <= page.boundsInRoot.bottom)
        }
    }

    @Test
    fun aTextLongerThanTheWindowIsWhereItWasReadAsTheCardIsMadeAgain() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = launchPastNotice()
        open("Age of Dracula")
        RuntimeEnvironment.setQualifiers("w360dp-h160dp-land-xhdpi")
        scenario.recreate()
        compose.waitForIdle()
        repeat(40) { if (focused() != "If" || texts.last().positionInRoot.y > -px(60)) press(Key.DirectionDown) }
        val before = scroll.value()

        scenario.recreate()
        compose.waitForIdle()

        assertEquals("If", focused())
        // Compose keeps its end by the edge of the window.
        assertEquals(before, scroll.value(), px(8))
    }

    @Test
    fun aLanguageHasItsFocusBackAsThePhoneTurns() {
        val scenario = launchPastNotice()
        open("Age of Dracula")
        compose.onNode(isSelectable() and hasText("Português")).requestFocus()

        RuntimeEnvironment.setQualifiers("w640dp-h360dp-land-xhdpi")
        scenario.recreate()
        compose.waitForIdle()

        assertEquals("Português", focused())
    }

    // Its texts take the focus no more.
    @Test
    fun aCardThatFitsTheTurnedWindowHasTheFocusOnItsFirstControl() {
        val scenario = launchPastNotice()
        open("Age of Dracula")
        repeat(9) { if (focused() != "Discard") press(Key.DirectionDown) }

        RuntimeEnvironment.setQualifiers("w1280dp-h1000dp-xhdpi")
        scenario.recreate()
        compose.waitForIdle()

        assertEquals(0f, length)
        button(R.string.back).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theArrowsReachBothEndsOfACardBesideTheList() {
        launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).requestFocus()
        press(Key.Enter)
        name = "Age of Dracula"
        button(R.string.back).requestFocus()
        compose.waitForIdle()
        val stops = listOf(string(R.string.back), "name", "English", "Discard", "If", "link")

        stops.zipWithNext().forEach { (from, to) ->
            assertEquals(from, focused())
            repeat(9) { if (focused() == from) press(Key.DirectionDown) }
            assertEquals(to, focused())
        }
        assertEquals(length, scroll.value(), px(8))
        stops.reversed().zipWithNext().forEach { (from, to) ->
            repeat(9) { if (focused() == from) press(Key.DirectionUp) }
            assertEquals(to, focused())
        }
        assertEquals(0f, scroll.value(), px(8))
    }

    // No card has this much text below a control of a bubble.
    @Test
    fun aLongTextBelowAControlShowsOnTheWayUp() {
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    ReadingColumn(rememberPageReading(), Modifier.fillMaxSize(), Modifier) {
                        Box(Modifier.height(1_500.dp).fillMaxWidth()) {
                            Spacer(Modifier.matchParentSize().readsText(FocusRing.around()))
                            Box(
                                Modifier
                                    .testTag("control")
                                    .offset(y = 100.dp)
                                    .size(48.dp)
                                    .readInTurn()
                                    .clickable {},
                            )
                        }
                        Box(Modifier.height(300.dp).fillMaxWidth()) {
                            Spacer(Modifier.matchParentSize().readsText(FocusRing.around()))
                        }
                    }
                }
            }
        }
        val range = SemanticsProperties.VerticalScrollAxisRange
        val page = {
            compose
                .onNode(scrollingList)
                .fetchSemanticsNode()
                .config[range]
                .value()
        }
        compose.onNodeWithTag("control").requestFocus()
        repeat(20) { press(Key.DirectionDown) }
        assertTrue("only at ${page()}", page() > px(1_000))

        var before = page()
        repeat(20) {
            press(Key.DirectionUp)
            assertTrue("from $before to ${page()}", before - page() <= px(280))
            before = page()
        }
        assertTrue("still at $before", before < px(100))
    }
}

@Implements(className = "android.view.ViewRootImpl", isInAndroidSdk = false)
class Sounds : ShadowViewRootImpl() {
    @Implementation
    override fun playSoundEffect(effectId: Int) {
        played += effectId
    }

    companion object {
        val played = mutableListOf<Int>()
    }
}

private val Ink = Color(0xFF23173B)
