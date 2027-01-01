package dev.nycocado.atlas

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.carddetail.ArdentGrip
import dev.nycocado.atlas.carddetail.CardDetailContent
import dev.nycocado.atlas.ui.component.rememberPagePlace
import dev.nycocado.atlas.ui.component.rememberPageReading
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SHORT = "w600dp-h300dp-land-xhdpi"

// The same window with everything larger, and one where the whole page fits.
private const val SHORT_LARGE = "w450dp-h225dp-land-420dpi"
private const val SHORT_SMALL = "w1200dp-h600dp-land-mdpi"
private const val TALL = "w600dp-h2400dp-port-xhdpi"

// The pages that scroll besides a card's (WindowChangeTest) come back to where the player left them as the window changes.
@HiltAndroidTest
@Config(qualifiers = SHORT)
class PagePlaceTest : AtlasBehaviorTest() {
    private fun ActivityScenario<MainActivity>.goThrough(vararg windows: String) =
        windows.forEach {
            RuntimeEnvironment.setQualifiers(it)
            recreate()
            compose.waitForIdle()
        }

    private fun scrollBy(y: Float) {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

    // How far down the window something of the page is, in dp.
    private fun placeOf(matcher: SemanticsMatcher) =
        compose.onAllNodes(matcher).onFirst().fetchSemanticsNode().run {
            positionInRoot.y / layoutInfo.density.density
        }

    // In pixels, with the activity as it is.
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

    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.score_title)))

    private fun openScoreHome(): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        compose.onAllNodes(hasContentDescription(string(R.string.dock_score))).onFirst().performClick()
        compose.waitForIdle()
        return scenario
    }

    private fun pageScroll() =
        compose.onNode(scrollingList).fetchSemanticsNode().run {
            config[SemanticsProperties.VerticalScrollAxisRange].value() / layoutInfo.density.density
        }

    @Test
    fun theScoreHomeStaysInItsPlaceInAnotherDensity() {
        val scenario = openScoreHome()
        scrollBy(400f)
        val before = pageScroll()
        assertNotEquals(0f, before)

        scenario.goThrough(SHORT_LARGE)

        assertEquals(before, pageScroll(), 0.5f)
    }

    @Test
    fun theScoreHomeStaysInItsPlaceThroughAWindowWhereItAllFits() {
        val scenario = openScoreHome()
        scrollBy(400f)
        val before = pageScroll()

        scenario.goThrough(TALL, SHORT)

        assertEquals(before, pageScroll())
    }

    // What the player closes can leave the page shorter than where they were, and that is their place from then on.
    @Test
    @Config(qualifiers = "w411dp-h700dp-xhdpi")
    fun aCardWhoseStoryWasClosedAtItsEndStaysThereAsTheWindowGetsShorter() {
        for (openedAgain in listOf(false, true)) {
            val scenario = launchPastNotice()
            scenario.onActivity {
                it.setContent {
                    AtlasTheme {
                        val place = rememberPagePlace()
                        CardDetailContent(
                            ArdentGrip,
                            tilt = -3f,
                            onBack = {},
                            initialStoryExpanded = true,
                            reading = rememberPageReading(place.scroll),
                            place = place,
                        )
                    }
                }
            }
            compose.waitForIdle()
            scrollCardToItsEnd()
            val open = pageScroll()
            text(R.string.story_less).performClick()
            compose.waitForIdle()
            assertTrue(pageScroll() < open)
            if (openedAgain) text(R.string.story_more).performClick()
            compose.waitForIdle()
            val before = pageScroll()

            scenario.resize(822, 1300)
            assertEquals("shorter, opened again: $openedAgain", before, pageScroll())
            scenario.resize(822, 1400)

            assertEquals("back, opened again: $openedAgain", before, pageScroll())
            scenario.close()
        }
    }

    // The same in a page that says nothing of its texts, where only how far it scrolls tells.
    @Test
    @Config(qualifiers = "w411dp-h700dp-xhdpi")
    fun aPageThatGotShorterAtItsEndStaysThereAsTheWindowGetsShorter() {
        val isLong = mutableStateOf(true)
        val scenario = launchPastNotice()
        scenario.onActivity {
            it.setContent {
                val place = rememberPagePlace()
                Column(with(place) { Modifier.fillMaxSize().keepsPlace() }.verticalScroll(place.scroll)) {
                    Spacer(Modifier.height(if (isLong.value) 1_500.dp else 1_000.dp))
                }
            }
        }
        compose.waitForIdle()
        scrollBy(100_000f)
        val long = pageScroll()
        isLong.value = false
        compose.waitForIdle()
        val before = pageScroll()
        assertTrue(before < long)

        scenario.resize(822, 1000)
        assertEquals(before, pageScroll())
        scenario.resize(822, 1400)

        assertEquals(before, pageScroll())
    }

    // It stops the fling, which would have taken the header to one of its ends.
    @Test
    fun aWindowThatChangesDuringAFlingLeavesNoHeaderHalfOpen() {
        for (about in listOf(true, false)) {
            val scenario = if (about) launchPastNotice() else openScoreHome()
            if (about) button(R.string.about).performClick()
            compose.waitForIdle()
            val header = {
                compose
                    .onNode(scrollingList)
                    .fetchSemanticsNode()
                    .positionInRoot.y
            }
            val open = header()
            compose.mainClock.autoAdvance = false
            compose.onNode(scrollingList).performTouchInput {
                swipeWithVelocity(center, center.copy(y = center.y - 90f), endVelocity = 1_500f, durationMillis = 100)
            }
            compose.mainClock.advanceTimeByFrame()
            val during = header()
            assertTrue("about: $about, $during of $open", during < open)

            scenario.onActivity {
                val app = it.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                app.layoutParams = FrameLayout.LayoutParams(1200, 560)
            }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            val left = header()

            // Where a player's own scroll, up to the top or a long way down, leaves it.
            repeat(3) { compose.onNode(scrollingList).performTouchInput { swipeUp() } }
            compose.waitForIdle()
            val closed = header()
            assertTrue("about: $about, at $left, between $closed and $open", left == open || left == closed)
            scenario.close()
        }
    }

    // Where it all fits, the header opened, in a window made again or not.
    @Test
    fun theHeaderIsStillClosedOverTheScoreHomeThroughAWindowWhereItAllFits() {
        for (madeAgain in listOf(true, false)) {
            RuntimeEnvironment.setQualifiers(SHORT)
            val scenario = openScoreHome()
            repeat(3) { compose.onNode(scrollingList).performTouchInput { swipeUp() } }
            title.assertIsNotDisplayed()
            val before = pageScroll()

            if (madeAgain) scenario.goThrough(TALL) else scenario.resize(1200, 4800)
            title.assertIsDisplayed()
            if (madeAgain) scenario.goThrough(SHORT) else scenario.resize(1200, 600)

            title.assertIsNotDisplayed()
            assertEquals("made again: $madeAgain", before, pageScroll())
            scenario.close()
        }
    }

    @Test
    fun aboutStaysInItsPlaceInAnotherDensity() {
        val scenario = launchPastNotice()
        button(R.string.about).performClick()
        compose.waitForIdle()
        scrollBy(400f)
        val notice = hasText(string(R.string.unofficial_notice))
        val before = placeOf(notice)

        scenario.goThrough(SHORT_LARGE)

        assertEquals(before, placeOf(notice), 0.5f)
    }

    // Android takes them to their size over some frames, and the list is laid out in each.
    @Test
    fun aboutStaysInItsPlaceNearItsEndAsTheBarsArriveLate() {
        showBars(NavigationBarSide.Gestures)
        val scenario = launchPastNotice()
        button(R.string.about).performClick()
        compose.waitForIdle()
        val last = hasText(lastLibrary())
        scrollToEnd(last)
        scrollBy(-60f)
        val before = placeOf(last)

        scenario.goThrough(TALL)
        scenario.barArrivesLate(below = 40)
        scenario.barArrivesLate(below = 90)
        scenario.goThrough(SHORT)

        assertEquals(before, placeOf(last))
    }

    // Android shows the screen in the new density for some frames before it makes the activity again.
    @Test
    fun aboutStaysInItsPlaceNearItsEndUnderItsHeaderAsTheDensityComesFirst() {
        val scenario = launchPastNotice()
        button(R.string.about).performClick()
        compose.waitForIdle()
        val last = hasText(lastLibrary())
        scrollToEnd(last)
        scrollBy(-60f)
        val title = compose.onNode(isHeading() and hasText(string(R.string.about)))
        title.assertIsNotDisplayed()
        val before = placeOf(last)

        for ((window, dpi) in listOf(SHORT_SMALL to 160, SHORT to 320)) {
            scenario.densityComesFirst(dpi)
            title.assertIsNotDisplayed()
            scenario.goThrough(window)
            title.assertIsNotDisplayed()
        }

        assertEquals(before, placeOf(last))
    }

    @Test
    fun aboutStaysInItsPlaceThroughATallWindow() {
        val scenario = launchPastNotice()
        button(R.string.about).performClick()
        compose.waitForIdle()
        val last = hasText(lastLibrary())
        scrollToEnd(last)
        // Not all the way, where any window ends too.
        scrollBy(-60f)
        val before = placeOf(last)

        scenario.goThrough(TALL)
        assertNotEquals(before, placeOf(last))
        scenario.goThrough(SHORT)

        assertEquals(before, placeOf(last))
    }
}
