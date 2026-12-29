package dev.nycocado.atlas

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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

// The window changes its size, its density or both, as a tablet's does with another display size or a foldable's on its other
// screen, and the card and the list beside it are where the player was reading.
@HiltAndroidTest
@Config(qualifiers = WIDE)
class WindowChangeTest : AtlasBehaviorTest() {
    private val ageOfDracula get() = compose.onNode(described("Age of Dracula"))

    private fun open(listAt: Float = 0f): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, listAt) }
        compose.waitForIdle()
        ageOfDracula.performClick()
        compose.waitForIdle()
        return scenario
    }

    private fun ActivityScenario<MainActivity>.goThrough(vararg windows: String) =
        windows.forEach {
            RuntimeEnvironment.setQualifiers(it)
            recreate()
            compose.waitForIdle()
        }

    private fun scrollCardBy(y: Float) {
        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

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
    fun theCardStaysWhereItWasScrolledInTheWindowInBetween() {
        val scenario = open()
        scrollCardBy(90f)
        scenario.goThrough(NARROW)
        scrollCardBy(-10_000f)

        scenario.goThrough(WIDE)

        assertEquals(0f, cardPlace())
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
    fun theListScrolledInTheWindowInBetweenStaysThere() {
        val scenario = open()
        scenario.goThrough(WIDE_SMALL)
        val list = compose.onNode(scrollingList and !cardPage)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100f) }
        compose.waitForIdle()
        val scrolled = listPlace()

        scenario.goThrough(WIDE, WIDE_SMALL)

        assertEquals(scrolled, listPlace())
    }
}
