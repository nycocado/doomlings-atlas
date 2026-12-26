package dev.nycocado.atlas

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

private const val UPRIGHT = "w411dp-h891dp-port-notnight-xxhdpi"
private const val SIDEWAYS = "w891dp-h411dp-land-notnight-xxhdpi"

// The licenses on About. The app's own, the GPL, is by far the longest: its text comes from assets/licenses/LICENSE.
@HiltAndroidTest
class AboutTest : AtlasBehaviorTest() {
    // Two rows of the list, and a heading near the end of the first's text.
    private val app = hasText("Doomlings Atlas") and hasClickAction()
    private val font = hasText("Fredoka") and hasClickAction()
    private val nearTheEnd = hasText("Limitation of Liability", substring = true)

    @Test
    fun rotatingKeepsThePlaceInAnOpenLicense() = keepsThePlace(SIDEWAYS)

    @Test
    fun changingTheThemeKeepsThePlaceInAnOpenLicense() = keepsThePlace(UPRIGHT.replace("notnight", "night"))

    private fun keepsThePlace(qualifiers: String) {
        val scenario = openAbout()
        compose.onNode(app).performClick()
        bringToTheTop(nearTheEnd)

        turn(scenario, qualifiers)
        assertAtTheTop(nearTheEnd)

        turn(scenario, UPRIGHT)
        assertAtTheTop(nearTheEnd)
        scrollListTo(app)
        assertEquals(string(R.string.state_expanded), stateOf(app))
    }

    // With a keyboard: the row keeps the focus while the text scrolls.
    @Test
    fun closingALongLicenseFromItsMiddleShowsItsRow() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        openAbout()
        compose.onNode(app).performClick()
        compose.onNode(app).requestFocus().assertIsFocused()
        scrollBy(6_000f)

        compose.onNode(app).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        compose.onNode(app).assertIsDisplayed()
        compose.onNode(font).assertIsDisplayed()
        assertEquals(string(R.string.state_collapsed), stateOf(app))
    }

    @Test
    fun closingALicenseByTheEdgeOfItsRowShowsAllOfIt() {
        openAbout()
        compose.onNode(app).performClick()
        compose.waitForIdle()
        // Past the header's collapse too, until only the row's bottom edge is left.
        scrollBy(topOf(app) - listTop())
        scrollBy(topOf(app) - listTop() + 60f)
        assertTrue(topOf(app) < listTop())

        compose.onNode(app).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        assertTrue(topOf(app) >= listTop())
    }

    @Test
    fun openingAnotherLicenseLeavesItsRowInPlace() {
        openAbout()
        compose.onNode(app).performClick()
        scrollListTo(font)
        scrollBy(400f)
        val before = topOf(font)

        compose.onNode(font).performClick()
        compose.waitForIdle()

        assertEquals(before, topOf(font), 1f)
        assertEquals(string(R.string.state_expanded), stateOf(font))
    }

    @Test
    fun closingALicenseInSightMovesNothingAboveIt() {
        openAbout()
        val before = topOf(font)

        compose.onNode(font).performClick()
        compose.waitForIdle()
        assertEquals(before, topOf(font), 1f)
        compose.onNode(font).performClick()
        compose.waitForIdle()

        assertEquals(before, topOf(font), 1f)
    }

    @Test
    fun talkBackReadsTheRowAsAButtonAndTheTextApart() {
        openAbout()
        assertEquals(Role.Button, compose.onNode(app).fetchSemanticsNode().config[SemanticsProperties.Role])
        assertEquals(string(R.string.state_collapsed), stateOf(app))

        compose.onNode(app).performClick()

        assertEquals(string(R.string.state_expanded), stateOf(app))
        val row = compose.onNode(app).fetchSemanticsNode()
        assertFalse(row.config[SemanticsProperties.Text].any { "GNU GENERAL PUBLIC LICENSE" in it.text })
        val text = compose.onNode(hasText("GNU GENERAL PUBLIC LICENSE", substring = true)).fetchSemanticsNode()
        assertFalse(SemanticsActions.OnClick in text.config)
        assertAccessible()

        compose.onNode(app).performClick()
        assertEquals(string(R.string.state_collapsed), stateOf(app))
    }

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun openAbout(): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        button(R.string.about).performClick()
        // The licenses load off the main thread.
        compose.waitUntil(10_000) { compose.onAllNodes(app).fetchSemanticsNodes().isNotEmpty() }
        return scenario
    }

    private fun stateOf(row: SemanticsMatcher) =
        compose
            .onNode(row)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.StateDescription)

    private fun topOf(node: SemanticsMatcher) =
        compose
            .onNode(node)
            .fetchSemanticsNode()
            .positionInRoot.y

    private fun listTop() = topOf(scrollingList)

    private fun bringToTheTop(node: SemanticsMatcher) {
        scrollListTo(node)
        scrollBy(topOf(node) - listTop())
        assertAtTheTop(node)
    }

    // Within a few lines of it, as they wrap anew.
    private fun assertAtTheTop(node: SemanticsMatcher) {
        val from = topOf(node) - listTop()
        assertTrue("$from px from the top", from in -200f..200f)
    }

    private fun scrollBy(y: Float) {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

    private fun turn(
        scenario: ActivityScenario<MainActivity>,
        qualifiers: String,
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }
}
