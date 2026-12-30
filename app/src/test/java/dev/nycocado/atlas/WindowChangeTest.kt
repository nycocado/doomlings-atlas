package dev.nycocado.atlas

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

// All the gene pools fit in it.
private const val ALL_FITS = "w1920dp-h1400dp-land-mdpi"

private const val PHONE = "w411dp-h891dp-port-420dpi"

// Three columns, not two.
private const val PHONE_SMALL = "w540dp-h1200dp-port-xhdpi"
private const val PHONE_LARGE = "w411dp-h891dp-port-xxxhdpi"

// The window changes its size, its density or both, as a tablet's does with another display size or a foldable's on its other
// screen, and the card and the list beside it are where the player was reading.
@HiltAndroidTest
@Config(qualifiers = WIDE)
class WindowChangeTest : AtlasBehaviorTest() {
    private val ageOfDracula get() = compose.onNode(described("Age of Dracula"))

    private val list get() = compose.onNode(scrollingList and !cardPage)
    private val cards
        get() =
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
                hasAnyAncestor(scrollingList and !cardPage)

    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.app_name)))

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

    private fun listPlace(): Rect = ageOfDracula.assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    @Test
    fun theCardStaysWhereItWasReadThroughAWindowWhereItAllFits() {
        val scenario = open()
        scrollCardBy(90f)
        assertEquals(60f, cardPlace())

        scenario.goThrough(TALL)
        assertEquals(0f, cardPlace())
        scenario.goThrough(NARROW)
        assertEquals(60f, cardPlace(), 0.5f)
        scenario.goThrough(WIDE)

        assertEquals(60f, cardPlace())
    }

    @Test
    fun theCardGoesOnFromWhereItWasScrolledInTheWindowInBetween() {
        val scenario = open()
        scrollCardBy(90f)
        scenario.goThrough(NARROW)
        scrollCardBy(-10_000f)
        // 40dp there.
        scrollCardBy(105f)

        scenario.goThrough(WIDE)

        assertEquals(40f, cardPlace(), 0.5f)
    }

    @Test
    fun theListBesideTheCardComesBackToItsPlace() {
        for (window in listOf(WIDE_LARGE, WIDE_SMALL)) {
            for (listAt in listOf(0f, 90f, 150f, 260f)) {
                RuntimeEnvironment.setQualifiers(WIDE)
                val scenario = open(listAt)
                val before = listPlace()

                scenario.goThrough(window)
                // Whole beside it there too.
                assertNotEquals(before, listPlace())
                scenario.goThrough(NARROW, WIDE)

                assertEquals("$listAt through $window", before, listPlace())
                scenario.close()
            }
        }
    }

    @Test
    fun theListScrolledInTheWindowInBetweenComesBackToThatPlace() {
        for (by in listOf(100f, 200f, 300f)) {
            RuntimeEnvironment.setQualifiers(WIDE)
            val scenario = open(listAt = 90f)
            scenario.goThrough(WIDE_SMALL)
            scrollListBy(by)
            val scrolled = listPlace()

            scenario.goThrough(WIDE, WIDE_SMALL)

            assertEquals("$by", scrolled, listPlace())
            scenario.close()
        }
    }

    @Test
    fun anotherListStartsAtItsTopInTheNextWindowToo() {
        for (search in listOf(false, true)) {
            RuntimeEnvironment.setQualifiers(WIDE)
            val scenario = launchPastNotice()
            text(R.string.kind_gene_pools).performClick()
            scrollListBy(100_000f)
            compose.onAllNodes(cards).onLast().performClick()
            scrollListBy(100_000f)
            assertNotEquals(0f, listScroll())
            scenario.goThrough(ALL_FITS)
            assertEquals(0f, listScroll())

            text(R.string.kind_traits).performClick()
            if (search) compose.onNode(hasSetTextAction()).performTextInput("a")
            compose.waitForIdle()
            scenario.goThrough(WIDE)

            assertEquals("search: $search", 0f, listScroll())
            scenario.close()
        }
    }

    @Test
    fun aCardGroupOpenedInTheWindowInBetweenLeavesTheListAtTheSameCard() {
        val scenario = launchPastNotice()
        val kidney = collapsedStack("Kidney", 6)
        scrollListTo(kidney)
        scrollListBy(100f)
        card("Leaves").performClick()
        scrollListBy(710f)
        val before = placeOf(cardNamed("Memory"))
        scenario.goThrough(WIDE_SMALL)

        compose.onNode(kidney).performClick()
        compose.waitForIdle()
        compose.onNode(openGroup("Kidney", 6)).assertIsDisplayed()
        scenario.goThrough(WIDE)

        // With another tilt, as it has another place in its row.
        assertEquals(before, placeOf(cardNamed("Memory")), 8f)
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
            compose.onNode(cardPage).performScrollToNode(hasContentDescription(string(R.string.back)))
            button(R.string.back).performClick()
            compose.waitForIdle()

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
        title.assertIsNotDisplayed()
        val before = cards.places()

        scenario.goThrough(ALL_FITS)
        title.assertIsDisplayed()
        scenario.goThrough(PHONE)

        title.assertIsNotDisplayed()
        assertEquals(before, cards.places())
    }

    // Android makes the activity again only for some sizes: for the others its views get another size, and nothing is saved.
    @Test
    fun theCardStaysWhereItWasReadThroughALargerWindowOfTheSameActivity() {
        val scenario = open()
        scrollCardBy(90f)

        scenario.resize(1920, 1400)
        assertEquals(0f, cardPlace())
        scenario.resize(1920, 900)

        assertEquals(60f, cardPlace())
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
    fun theListAndTheCardStayInTheirPlacesAsTheBarsArriveLate() {
        showBars(NavigationBarSide.Gestures)
        val scenario = open(listAt = 90f, card = "Age of Reason")
        // To its end, which a taller bar brings nearer.
        scrollCardBy(10_000f)
        val before = cards.places()
        val card = cardPlace()

        showBars(NavigationBarSide.Below)
        scenario.goThrough(NARROW, WIDE)
        assertNotEquals(before, cards.places())
        scenario.onActivity {
            val window = it.window.decorView
            val bars =
                WindowInsetsCompat
                    .Builder(checkNotNull(ViewCompat.getRootWindowInsets(window)))
                    // The thinner bar's 24dp.
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 36))
                    .build()
            ViewCompat.dispatchApplyWindowInsets(window, bars)
        }
        compose.waitForIdle()

        assertEquals(before, cards.places())
        assertEquals(card, cardPlace(), 0.5f)
    }
}
