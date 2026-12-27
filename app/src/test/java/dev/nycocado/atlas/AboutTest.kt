package dev.nycocado.atlas

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val UPRIGHT = "w411dp-h891dp-port-notnight-xxhdpi"
private const val SIDEWAYS = "w891dp-h411dp-land-notnight-xxhdpi"

// The licenses on About. The app's own, the GPL, is by far the longest: its text comes from assets/licenses/LICENSE.
@HiltAndroidTest
class AboutTest : AtlasBehaviorTest() {
    // Two rows of the list, and a heading near the end of the first's text.
    private val app = hasText("Doomlings Atlas") and hasClickAction()
    private val font = hasText("Fredoka") and hasClickAction()
    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.about)))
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

    @Test
    fun aProcessDeathKeepsThePlaceInAnOpenLicense() {
        val scenario = openAbout()
        compose.onNode(app).performClick()
        bringToTheTop(nearTheEnd)

        killAndRestore(scenario)
        compose.waitUntil("the licenses", 10_000) {
            compose
                .onAllNodes(
                    hasText(string(R.string.licenses_app).uppercase()) or nearTheEnd,
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.waitForIdle()

        assertAtTheTop(nearTheEnd)
    }

    // The text above the row goes away, and what is left above it doesn't fill the screen down to where it was.
    @Test
    fun openingAnotherLicenseFromLowOnTheScreenOpensTheHeaderOverTheTopOfTheList() {
        openAbout()
        compose.onNode(app).performClick()
        scrollListTo(font)
        scrollBy(topOf(font) - listTop() - 1_950f)
        title.assertIsNotDisplayed()

        compose.onNode(font).performClick()
        compose.waitForIdle()

        compose.onNode(app).assertIsDisplayed()
        title.assertIsDisplayed()
        compose.onNode(font).assertIsDisplayed()
    }

    // Tall enough for the row with the list at its top and the header closed, and not with it open.
    @Test
    @Config(qualifiers = "w411dp-h575dp-port-notnight-xxhdpi")
    fun openingAnotherLicenseFromTheBottomOfAShortScreenKeepsItsRowInSight() = keepsItsRowInSight(covered = 0.dp)

    // Tall enough for the row with the header open too, but for Android's bar.
    @Test
    @Config(qualifiers = "w411dp-h692dp-port-notnight-xxhdpi")
    fun openingAnotherLicenseFromTheBottomOfAShortScreenKeepsItsRowAboveAndroidsBar() {
        showBars(NavigationBarSide.Below)
        keepsItsRowInSight(covered = 48.dp)
    }

    private fun keepsItsRowInSight(covered: Dp) {
        openAbout()
        compose.onNode(app).performClick()
        scrollListTo(font)
        scrollBy(
            topOf(font) - (
                listBottom() -
                    compose
                        .onNode(font)
                        .fetchSemanticsNode()
                        .size.height - 20f
            ),
        )
        title.assertIsNotDisplayed()

        compose.onNode(font).performClick()
        compose.waitForIdle()

        assertEquals("the list's place", 0f, listPlace())
        val row = compose.onNode(font).fetchSemanticsNode()
        val bottom = row.positionInRoot.y + row.size.height
        val end = listBottom() - with(compose.density) { covered.toPx() }
        assertTrue("$bottom of $end", bottom <= end)
    }

    // The header stays as the player left it when the list was at its top already.
    @Test
    fun openingALicenseUnderTheClosedHeaderAtTheTopMovesNothing() {
        openAbout()
        compose.onNode(scrollingList).performTouchInput {
            down(center)
            moveBy(Offset(0f, -viewConfiguration.touchSlop - 288f))
            // Still before it lifts, or the list goes on.
            advanceEventTime(500)
            move()
            up()
        }
        compose.waitForIdle()
        title.assertIsNotDisplayed()
        assertEquals("the list's place", 0f, listPlace())
        val before = topOf(font)

        compose.onNode(font).performClick()
        compose.waitForIdle()

        assertEquals(before, topOf(font), 1f)
        title.assertIsNotDisplayed()
    }

    @Test
    fun aTapOnTheTextOfALicenseClosesItAndShowsItsRow() {
        openAbout()
        compose.onNode(app).performClick()
        bringToTheTop(nearTheEnd)

        compose.onNode(nearTheEnd).performTouchInput { click() }
        compose.waitForIdle()

        compose.onNode(app).assertIsDisplayed()
        compose.onNode(font).assertIsDisplayed()
        assertEquals(string(R.string.state_collapsed), stateOf(app))
    }

    // TalkBack loses its place as the text it is on goes away, and goes where the focus does.
    @Test
    fun closingALicenseFromItsTextWithTalkBackGivesTheFocusToItsRow() {
        turnTalkBackOn()
        openAbout()
        compose.onNode(font).performClick()
        val paragraph = hasText("SIL Open Font License", substring = true, ignoreCase = true) and !hasClickAction()

        scrollBy(topOf(font) - listTop() - 900f)
        title.assertIsNotDisplayed()
        val before = topOf(font)

        compose.onAllNodes(paragraph).onFirst().performTouchInput { click() }

        assertAndroidFindsTheFocusOn(font)
        assertEquals("the row's place", before, topOf(font), 1f)
        title.assertIsNotDisplayed()
    }

    @Test
    fun closingALicenseFromFarDownItsTextWithTalkBackGivesTheFocusToItsRow() {
        turnTalkBackOn()
        openAbout()
        compose.onNode(app).performClick()
        bringToTheTop(nearTheEnd)

        compose.onNode(nearTheEnd).performTouchInput { click() }

        assertAndroidFindsTheFocusOn(app)
        compose.onNode(app).assertIsDisplayed()
    }

    private fun turnTalkBackOn() =
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).run {
            setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
            setEnabled(true)
            setTouchExplorationEnabled(true)
        }

    private fun assertAndroidFindsTheFocusOn(closed: SemanticsMatcher) {
        // Compose tells Android what changed every tenth of a second.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val row = compose.onNode(closed).fetchSemanticsNode()
        val nodes = (row.root as ViewRootForTest).view.accessibilityNodeProvider
        assertTrue("the row has the focus", nodes.createAccessibilityNodeInfo(row.id)!!.isFocused)
        assertEquals(string(R.string.state_collapsed), nodes.findFocus(FOCUS_INPUT)?.stateDescription)
    }

    @Test
    fun closingALicenseFromItsTextWithAFingerLeavesTheFocusAlone() {
        openAbout()
        compose.onNode(app).performClick()
        bringToTheTop(nearTheEnd)

        compose.onNode(nearTheEnd).performTouchInput { click() }
        compose.waitForIdle()

        compose.onNode(app).assertIsNotFocused()
    }

    @Test
    fun aFingerThatRestsOnTheTextOfALicenseLeavesItOpen() {
        openAbout()
        compose.onNode(app).performClick()
        bringToTheTop(nearTheEnd)

        compose.onNode(nearTheEnd).performTouchInput { longClick() }
        compose.waitForIdle()

        assertAtTheTop(nearTheEnd)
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

    private fun listBottom() =
        listTop() +
            compose
                .onNode(scrollingList)
                .fetchSemanticsNode()
                .size.height

    private fun listPlace() =
        compose
            .onNode(scrollingList)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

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
