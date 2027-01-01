package dev.nycocado.atlas

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.BackEventCompat
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val WIDE = "w1280dp-h600dp-land-hdpi"

// The same window, with everything larger or smaller.
private const val WIDE_LARGE = "w960dp-h450dp-land-xhdpi"
private const val WIDE_SMALL = "w1920dp-h900dp-land-mdpi"

// The whole card fits in it.
private const val TALL = "w720dp-h933dp-port-hdpi"
private const val NARROW = "w411dp-h533dp-port-420dpi"
private const val NARROW_LARGE = "w360dp-h467dp-port-480dpi"

// All the gene pools fit in it.
private const val ALL_FITS = "w1920dp-h1400dp-land-mdpi"

// A phone, upright and on its side, where the card has its text beside it.
private const val UPRIGHT = "w411dp-h914dp-port-hdpi"
private const val SIDEWAYS = "w914dp-h411dp-land-hdpi"
private const val SHORT = "w411dp-h600dp-port-hdpi"

private const val PHONE = "w411dp-h891dp-port-420dpi"

// Three columns, not two.
private const val PHONE_SMALL = "w540dp-h1200dp-port-xhdpi"
private const val PHONE_LARGE = "w411dp-h891dp-port-xxxhdpi"

// The window changes its size, its density or both, as a tablet's does with another display size or a foldable's on its other
// screen, and the card and the list under it are where the player was reading.
@HiltAndroidTest
@Config(qualifiers = WIDE)
class WindowChangeTest : AtlasBehaviorTest() {
    private val list get() = compose.onNode(scrollingList and !cardPage)
    private val cards
        get() =
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
                hasAnyAncestor(scrollingList and !cardPage)

    private val appName get() = compose.onNode(isHeading() and hasText(string(R.string.app_name)))

    private var beforeOpen = 0f

    private fun open(
        listAt: Float = 0f,
        card: String = "Age of Dracula",
    ): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        scrollListBy(listAt)
        beforeOpen = placeOf(described(card))
        compose.onNode(described(card)).performClick()
        compose.waitForIdle()
        return scenario
    }

    private fun ActivityScenario<MainActivity>.goThrough(vararg windows: String) =
        windows.forEach {
            RuntimeEnvironment.setQualifiers(it)
            recreate()
            compose.waitForIdle()
        }

    // In pixels, of the window's own at the start.
    private fun ActivityScenario<MainActivity>.resize(
        width: Int,
        height: Int,
    ) {
        onActivity {
            val app = it.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            app.layoutParams = FrameLayout.LayoutParams(width, height)
        }
        compose.waitForIdle()
    }

    private fun ActivityScenario<MainActivity>.holdBack() {
        onActivity {
            it.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0.1f, 0.5f, 0.1f, BackEventCompat.EDGE_LEFT),
            )
            it.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(0.8f, 0.5f, 0.7f, BackEventCompat.EDGE_LEFT),
            )
        }
        compose.waitForIdle()
    }

    // Of those in sight, by what they are called.
    private fun SemanticsMatcher.places() =
        compose
            .onAllNodes(this)
            .fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && !it.boundsInRoot.isEmpty }
            .associate { it.description to it.positionInRoot }

    private fun scrollCardBy(y: Float) {
        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

    private fun scrollListBy(y: Float) {
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

    // By Compose's own count, which is 0 only at the top.
    private fun listScroll() =
        list
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    // How far down the window a card of the list is, in dp.
    private fun placeOf(card: SemanticsMatcher): Float =
        compose
            .onNode(card)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .run { positionInRoot.y / layoutInfo.density.density }

    // In dp, as the pixels of another density aren't the same place.
    private fun cardPlace(): Float =
        compose.onNode(cardPage).fetchSemanticsNode().run {
            config[SemanticsProperties.VerticalScrollAxisRange].value() / layoutInfo.density.density
        }

    @Test
    @Config(qualifiers = NARROW)
    fun theCardStaysWhereItWasReadThroughAWindowWhereItAllFits() {
        val scenario = open()
        scrollCardBy(px(60))
        val before = cardPlace()

        scenario.goThrough(TALL)
        assertEquals(0f, cardPlace())
        scenario.goThrough(NARROW_LARGE)
        assertEquals(before, cardPlace(), 1f)
        scenario.goThrough(NARROW)

        assertEquals(before, cardPlace())
    }

    @Test
    @Config(qualifiers = NARROW)
    fun theCardGoesOnFromWhereItWasScrolledInTheWindowInBetween() {
        val scenario = open()
        scrollCardBy(px(60))
        scenario.goThrough(NARROW_LARGE)
        scrollCardBy(-10_000f)
        scrollCardBy(px(40))
        val left = cardPlace()

        scenario.goThrough(NARROW)

        assertEquals(left, cardPlace(), 1f)
    }

    // In pixels of the window there is now.
    private fun px(dp: Int) = dp * context.resources.displayMetrics.density

    private val title get() = compose.onNode(isHeading() and hasText("Ardent Grip")).fetchSemanticsNode()

    // Of the page, from the top.
    private fun texts() =
        compose
            .onAllNodes(hasAnyAncestor(cardPage) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }

    private fun assertTextBesideTheCard(window: String) {
        val startsAt =
            compose
                .onNode(cardPage)
                .fetchSemanticsNode()
                .positionInRoot.x
        assertEquals(window, window == SIDEWAYS, startsAt > 0f)
    }

    private fun SemanticsNode.words() = config[SemanticsProperties.Text].joinToString { it.text }

    // The first text that shows, by more than a line of it, and how much of it was scrolled past.
    private fun beingRead(): Pair<String, Float> {
        val top =
            compose
                .onNode(cardPage)
                .fetchSemanticsNode()
                .boundsInRoot.top
        return texts()
            .first { it.positionInRoot.y + it.size.height > top + px(48) }
            .run { words() to maxOf(0f, (top - positionInRoot.y) / size.height) }
    }

    @After
    fun classicAlone() {
        everyPackagedSet = false
    }

    // Of an expansion, with a long story.
    private fun openTheTreasure(expanded: Boolean = true): ActivityScenario<MainActivity> {
        RuntimeEnvironment.setFontScale(2f)
        everyPackagedSet = true
        val scenario = launchPastNotice()
        val treasures = hasText(string(R.string.kind_treasures)) and isSelectable()
        compose.waitUntil(20_000) { compose.onAllNodes(treasures).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(treasures).performSemanticsAction(SemanticsActions.OnClick)
        scrollListTo(described("Ardent Grip"))
        compose.onNode(described("Ardent Grip")).performClick()
        compose.waitForIdle()
        if (!expanded) return scenario
        compose.onNode(hasText(string(R.string.story_more))).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        return scenario
    }

    @Test
    fun theListUnderTheCardComesBackToItsPlace() {
        for (window in listOf(WIDE_LARGE, WIDE_SMALL)) {
            for (listAt in listOf(0f, 90f, 150f, 260f)) {
                RuntimeEnvironment.setQualifiers(WIDE)
                val scenario = open(listAt)

                scenario.goThrough(window, NARROW, WIDE)
                pressBack(scenario)

                assertEquals("$listAt through $window", beforeOpen, placeOf(described("Age of Dracula")))
                scenario.close()
            }
        }
    }

    @Test
    fun theTextBeingReadStaysInSightAsThePhoneTurnsAndComesBackToItsPlace() {
        for ((from, to) in listOf(SIDEWAYS to UPRIGHT, UPRIGHT to SIDEWAYS)) {
            RuntimeEnvironment.setQualifiers(from)
            val scenario = openTheTreasure()
            val end = scrollLength()
            for (share in listOf(0.3f, 0.5f, 0.7f, 0.85f)) {
                scrollCardBy(-100_000f)
                scrollCardBy(end * share)
                val (text, past) = beingRead()
                val before = cardPlace()

                scenario.goThrough(to)
                val now = texts().first { it.words() == text }.boundsInRoot
                assertTrue("$from at $share: $text isn't in sight: $now", now.height > px(20))
                val (first, pastNow) = beingRead()
                // As far as the page goes: its end can show more than what was being read.
                val room = scrollLength() - cardPlace() * px(1)
                if (room > 1) assertEquals("$from at $share: $first", text to past, first to pastNow, 0.1f)

                scenario.goThrough(from)
                assertEquals("$from at $share", before, cardPlace())
            }
            scenario.close()
            process.restart()
        }
    }

    private fun assertEquals(
        message: String,
        expected: Pair<String, Float>,
        actual: Pair<String, Float>,
        within: Float,
    ) {
        assertEquals(message, expected.first, actual.first)
        assertEquals(message, expected.second, actual.second, within)
    }

    private fun scrollLength() =
        compose
            .onNode(cardPage)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .maxValue()

    @Test
    fun aCardAtItsTopIsAtItsTopAsThePhoneTurns() {
        for ((from, to) in listOf(SIDEWAYS to UPRIGHT, UPRIGHT to SIDEWAYS)) {
            RuntimeEnvironment.setQualifiers(from)
            val scenario = openTheTreasure()
            assertTextBesideTheCard(from)

            scenario.goThrough(to)

            assertTextBesideTheCard(to)
            assertEquals(from, 0f, cardPlace())
            scenario.close()
            process.restart()
        }
    }

    // Where the panel fills the window, the top would leave a player who was reading the name without it.
    @Test
    fun theNameIsStillInSightInALowWindowWithoutRoomForTheTextBesideTheCard() {
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        val scenario = openTheTreasure()
        val before = title.positionInRoot.y / px(1)

        scenario.goThrough("w600dp-h360dp-land-hdpi")
        assertEquals(before, title.positionInRoot.y / px(1), 1f)

        scenario.goThrough(SIDEWAYS)
        assertEquals(0f, cardPlace())
    }

    // So it would with the pills under Android's bar, which the page goes on behind.
    @Test
    fun theNameAndItsPillsAreClearOfAndroidsBarInAWindowWhereTheyWouldEndUnderIt() {
        showBars(NavigationBarSide.Below)
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        val scenario = openTheTreasure()
        assertTextBesideTheCard(SIDEWAYS)

        scenario.goThrough("w600dp-h590dp-land-hdpi")

        // The name and the pills under it.
        val end = texts().take(3).maxOf { it.positionInRoot.y + it.size.height } / px(1)
        assertTrue("they end at $end", end <= 590 - 48)
    }

    @Test
    fun theTextBeingReadNearItsEndStaysInItsPlaceAsTheDensityComesFirst() {
        for ((from, smaller) in listOf(
            SIDEWAYS to "w1371dp-h617dp-land-mdpi",
            UPRIGHT to "w617dp-h1371dp-port-mdpi",
        )) {
            RuntimeEnvironment.setQualifiers(from)
            val scenario = openTheTreasure()
            scrollCardBy(scrollLength() - px(40))
            val before = cardPlace()

            for ((window, dpi) in listOf(smaller to 160, from to 240)) {
                scenario.densityComesFirst(dpi)
                scenario.goThrough(window)
            }

            assertEquals(from, before, cardPlace())
            scenario.close()
            process.restart()
        }
    }

    @Test
    fun aStoryIsStillOpenAsThePhoneTurns() {
        RuntimeEnvironment.setQualifiers(UPRIGHT)
        val scenario = openTheTreasure()
        assertTextBesideTheCard(UPRIGHT)

        scenario.goThrough(SIDEWAYS)
        assertTextBesideTheCard(SIDEWAYS)
        compose.onNode(hasText(string(R.string.story_less))).assertExists()
        scenario.goThrough(UPRIGHT)

        compose.onNode(hasText(string(R.string.story_less))).assertExists()
    }

    // The player turned to another layout, and read on without scrolling: a text that opens there is longer than the one left.
    @Test
    fun theTextStaysInItsPlaceAfterAStoryOpenedInTheOtherLayout() {
        for ((from, to) in listOf(SIDEWAYS to UPRIGHT, UPRIGHT to SIDEWAYS, SHORT to UPRIGHT)) {
            RuntimeEnvironment.setQualifiers(from)
            val scenario = openTheTreasure(expanded = false)
            scrollCardBy(100_000f)
            scenario.goThrough(to)
            compose.onNode(hasText(string(R.string.story_more))).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            val before = cardPlace()

            scenario.recreate()
            compose.waitForIdle()

            assertEquals("$from, then $to", before, cardPlace(), 0.5f)
            scenario.close()
            process.restart()
        }
    }

    // What the player changes there doesn't move it, so it says nothing of where they were reading.
    @Test
    fun theTextComesBackFromAWindowWithNowhereToScrollWhereAStoryWasOpenedAndClosed() {
        for (from in listOf(SIDEWAYS, SHORT)) {
            RuntimeEnvironment.setQualifiers(from)
            val scenario = openTheTreasure(expanded = false)
            scrollCardBy(100_000f)
            val before = cardPlace()

            scenario.goThrough("w411dp-h1400dp-port-hdpi")
            assertEquals(0f, scrollLength())
            listOf(R.string.story_more, R.string.story_less).forEach {
                compose.onNode(hasText(string(it))).performSemanticsAction(SemanticsActions.OnClick)
                compose.waitForIdle()
            }
            scenario.goThrough(from)

            assertEquals(from, before, cardPlace())
            scenario.close()
            process.restart()
        }
    }

    // Longer in English, where the first one scrolls a little then.
    @Test
    fun theTextComesBackFromAWindowWithNowhereToScrollWhereItsLanguageChanged() {
        RuntimeEnvironment.setFontScale(2f)
        for ((from, to) in listOf(
            SIDEWAYS to UPRIGHT,
            SHORT to "w411dp-h1400dp-port-hdpi",
        )) {
            RuntimeEnvironment.setQualifiers(from)
            val scenario = launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(described("Age of Dracula")).performClick()
            compose.waitForIdle()
            val choose = { language: String ->
                compose
                    .onNode(isSelectable() and hasText(language))
                    .performSemanticsAction(SemanticsActions.OnClick)
                compose.waitForIdle()
            }
            choose("Português")
            scrollCardBy(100_000f)
            val before = cardPlace()
            assertNotEquals(0f, before)

            scenario.goThrough(to)
            assertEquals(0f, scrollLength())
            choose("English")
            scenario.goThrough(from)

            assertEquals(from, before, cardPlace())
            scenario.close()
            process.restart()
        }
    }

    // Android makes the activity again only for some sizes: for the others its views get another size, and nothing is saved.
    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theTextBeingReadStaysInSightInAnotherWindowOfTheSameActivity() {
        val scenario = openTheTreasure()
        val (width, height) = context.resources.displayMetrics.run { widthPixels to heightPixels }
        scrollCardBy(scrollLength() * 0.6f)
        val (text) = beingRead()
        val before = cardPlace()

        scenario.resize(width * 3 / 4, height)
        assertFalse(texts().first { it.words() == text }.boundsInRoot.isEmpty)
        compose.onNode(hasText(string(R.string.story_less))).assertExists()
        scenario.resize(width, height)

        assertEquals(before, cardPlace())
        compose.onNode(hasText(string(R.string.story_less))).assertExists()
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theTextComesBackFromAWindowThatCameAsAStoryWasOpening() {
        val scenario = openTheTreasure(expanded = false)
        val (width, height) = context.resources.displayMetrics.run { widthPixels to heightPixels }
        scrollCardBy(100_000f)
        val before = cardPlace()
        compose.mainClock.autoAdvance = false
        compose.onNode(hasText(string(R.string.story_more))).performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(100)

        scenario.onActivity {
            val app = it.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            app.layoutParams = FrameLayout.LayoutParams(width * 3 / 4, height)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        scenario.resize(width, height)

        assertEquals(before, cardPlace())
    }

    @Test
    fun anotherListStartsAtItsTopInTheNextWindowToo() {
        for (search in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(NARROW)
            val scenario = launchPastNotice()
            text(R.string.kind_gene_pools).performClick()
            scrollListBy(100_000f)
            assertNotEquals(0f, listScroll())
            scenario.goThrough(ALL_FITS)
            assertEquals(0f, listScroll())

            text(R.string.kind_traits).performClick()
            if (search) compose.onNode(hasSetTextAction()).performTextInput("a")
            compose.waitForIdle()
            scenario.goThrough(NARROW)

            assertEquals("search: $search", 0f, listScroll())
            scenario.close()
        }
    }

    @Test
    fun theListScrolledInTheWindowInBetweenComesBackToThatPlace() {
        for (by in listOf(100f, 200f, 300f)) {
            RuntimeEnvironment.setQualifiers(WIDE)
            val scenario = launchPastNotice()
            scrollListBy(90f)
            scenario.goThrough(WIDE_SMALL)
            val arrived = cards.places()
            scrollListBy(by)
            val scrolled = cards.places()
            assertNotEquals(arrived, scrolled)

            scenario.goThrough(WIDE, WIDE_SMALL)

            assertEquals("$by", scrolled, cards.places())
            scenario.close()
        }
    }

    // Two columns, and then six, where the group is in the row that the list starts at.
    @Test
    @Config(qualifiers = PHONE)
    fun aCardGroupOpenedInTheWindowInBetweenLeavesTheListAtTheSameCard() {
        val scenario = launchPastNotice()
        scrollListTo(cardNamed("Late"))
        val list = list.fetchSemanticsNode().positionInRoot.y / px(1)
        scrollListBy(px(1) * (placeOf(cardNamed("Late")) - list + 20))
        val before = placeOf(cardNamed("Late"))
        scenario.goThrough(WIDE)

        compose.onNode(collapsedStack("Kidney", 6)).performClick()
        compose.waitForIdle()
        compose.onNode(openGroup("Kidney", 6)).assertIsDisplayed()
        scenario.goThrough(PHONE)

        // With another tilt, as it has another place in its row.
        assertEquals(before, placeOf(cardNamed("Late")), 8f)
    }

    @Test
    fun theListIsBackInItsPlaceAsTheCardClosesInAnotherDensity() {
        for (window in listOf(WIDE_LARGE, WIDE_SMALL)) {
            RuntimeEnvironment.setQualifiers(WIDE)
            val scenario = open(listAt = 90f)
            val before = beforeOpen
            scenario.goThrough(window)

            button(R.string.back).performClick()
            compose.waitForIdle()

            assertEquals(window, before, placeOf(described("Age of Dracula")), 1f)
            scenario.close()
        }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun theListUnderTheBackGestureStaysInItsPlaceAsItIsLetGoInAnotherDensity() {
        // Past the header, which closes first.
        val scenario = open(listAt = 400f)
        val before = beforeOpen
        scenario.goThrough(PHONE_LARGE)

        scenario.holdBack()
        val held = listScroll()
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertEquals(held, listScroll())
        assertEquals(before, placeOf(described("Age of Dracula")), 1f)
    }

    @Test
    fun andIsStillInItBackInTheFirstWindow() {
        for (window in listOf(WIDE_LARGE, WIDE_SMALL, NARROW)) {
            RuntimeEnvironment.setQualifiers(WIDE)
            val scenario = open(listAt = 90f)
            scenario.goThrough(window)
            pressBack(scenario)

            scenario.goThrough(WIDE)

            assertEquals(window, beforeOpen, placeOf(described("Age of Dracula")))
            scenario.close()
        }
    }

    // Where it all fits, the header opened.
    @Test
    @Config(qualifiers = PHONE)
    fun theHeaderIsStillClosedOverAListScrolledDownThroughAWindowWhereItAllFits() {
        val scenario = launchPastNotice()
        text(R.string.kind_gene_pools).performClick()
        repeat(5) { list.performTouchInput { swipeUp() } }
        appName.assertIsNotDisplayed()
        val before = cards.places()

        scenario.goThrough(ALL_FITS)
        appName.assertIsDisplayed()
        scenario.goThrough(PHONE)

        appName.assertIsNotDisplayed()
        assertEquals(before, cards.places())
    }

    @Test
    @Config(qualifiers = PHONE)
    fun theListUnderTheBackGestureStaysInItsPlaceWithMoreColumns() {
        // The first is of the second row, and then of the first, which the top of the list cuts. The other has a card at the top that
        // is in the middle of a row then.
        for ((listAt, card) in listOf(900f to "Age of Peace", 1_700f to "Age of Wonder")) {
            RuntimeEnvironment.setQualifiers(PHONE)
            val scenario = open(listAt, card)
            scenario.goThrough(PHONE_SMALL)

            scenario.holdBack()
            val held = cards.places()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()

            assertEquals(card, held, cards.places())
            scenario.close()
        }
    }

    // Android first lays the new window out with the bars of the old density, and then takes them to their size.
    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theCardAndTheListUnderItStayInTheirPlacesAsTheBarsArriveLate() {
        RuntimeEnvironment.setFontScale(2f)
        // The bar there is, in pixels, and the one of the old density: a thicker one and a thinner one.
        for ((bar, pixels, old) in listOf(
            Triple(NavigationBarSide.Gestures, 36, NavigationBarSide.Below),
            Triple(NavigationBarSide.Below, 72, NavigationBarSide.Gestures),
        )) {
            showBars(bar)
            RuntimeEnvironment.setQualifiers(SIDEWAYS)
            val scenario = open(listAt = 90f, card = "Age of Dracula")
            val before = beforeOpen
            // To its end, which another bar moves.
            scrollCardBy(10_000f)
            val card = cardPlace()
            assertNotEquals(0f, card)

            showBars(old)
            scenario.goThrough(NARROW, SIDEWAYS)
            scenario.barArrivesLate(below = pixels)

            assertEquals("$bar", card, cardPlace(), 0.5f)
            pressBack(scenario)
            assertEquals("$bar", before, placeOf(described("Age of Dracula")), 1f)
            scenario.close()
            process.restart()
        }
    }
}
