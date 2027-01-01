package dev.nycocado.atlas

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.Window
import androidx.activity.BackEventCompat
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.carddetail.CardDetailContent
import dev.nycocado.atlas.carddetail.FishCollector
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import kotlin.math.abs

private const val SHORT = "w360dp-h640dp-port-xhdpi"
private const val SHORT_AT_NIGHT = "w360dp-h640dp-port-night-xhdpi"
private const val WIDE = "w1280dp-h800dp-xhdpi"

// The clock and the battery read over what is drawn behind them. The icons themselves only show on a device: here it is
// the tone the app asks for, against the pixels under the bar. Card names come from assets/doomlings/classic/cards.json.
@HiltAndroidTest
@Config(qualifiers = SHORT)
class StatusBarTest : AtlasBehaviorTest() {
    @Test
    fun aboutKeepsItsHeaderUnderTheIconsOnceScrolled() {
        val scenario = launchBehindTheBar()
        button(R.string.about).performClick()
        // They load off the main thread.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Doomlings Atlas") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }

        scrollBy(3_000f)

        scenario.assertIcons(dark = false)
        scenario.assertIconsRead()
    }

    // Purple asks for light icons, and the page of the light theme for dark ones.
    @Test
    fun aDarkPanelHandsTheIconsToALightPage() {
        val scenario = open("Parasitic")
        scenario.assertIcons(dark = false)

        scrollBy(PASSING)
        scenario.assertIcons(dark = false)
        scenario.assertIconsRead()

        scrollBy(PAST)
        scenario.assertIcons(dark = true)
        scenario.assertIconsRead()

        scrollBy(-10 * PAST)
        scenario.assertIcons(dark = false)
    }

    @Test
    @Config(qualifiers = SHORT_AT_NIGHT)
    fun aLightPanelHandsTheIconsToADarkPage() {
        val scenario = open("Apex Predator")
        scenario.assertIcons(dark = true)

        scrollBy(PASSING)
        scenario.assertIcons(dark = true)
        scenario.assertIconsRead()

        scrollBy(PAST)
        scenario.assertIcons(dark = false)
        scenario.assertIconsRead()
    }

    // Only Classic is packaged in the tests, which has no trait of several colors.
    @Test
    fun theStripOfATraitOfSeveralColorsIsTheTopOfItsPanel() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = launchBehindTheBar()
        scenario.onActivity {
            it.setContent {
                AtlasTheme { CardDetailContent(FishCollector, tilt = -3f, onBack = {}) }
            }
        }
        compose.waitForIdle()
        // Between the dots, which the strip leaves out.
        val panel = scenario.underTheBar().first()

        scrollBy(PASSING)

        val strip = scenario.underTheBar().first()
        panel.zip(strip).forEachIndexed { x, (before, after) ->
            val far = listOf(Color::red, Color::green, Color::blue).maxOf { abs(it(before) - it(after)) }
            assertTrue("$far apart at $x", far <= 2)
        }
        scenario.assertIconsRead()
    }

    @Test
    fun aCardThatLeavesWhileItScrollsLeavesTheIconsToTheList() {
        val scenario = open("Parasitic")
        compose.mainClock.autoAdvance = false
        button(R.string.back).performClick()
        compose.mainClock.advanceTimeBy(50)

        // Its page would ask for dark icons.
        compose
            .onNode(cardPage)
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, PAST) }
        compose.mainClock.advanceTimeBy(50)
        detailOf("Parasitic").assertExists()
        scenario.assertIcons(dark = false)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNode(cardPage).assertDoesNotExist()
        scenario.assertIcons(dark = false)
    }

    @Test
    fun aCancelledBackGestureKeepsTheIconsOfAScrolledCard() {
        val scenario = open("Parasitic")
        scrollBy(PAST)
        scenario.assertIcons(dark = true)

        scenario.onActivity {
            val back = it.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0.1f, 0.5f, 0.2f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(0.3f, 0.5f, 0.5f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
        // Over the list's header, which shows behind the card.
        scenario.assertIcons(dark = false)
        scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()

        scenario.assertIcons(dark = true)
        scrollBy(-10 * PAST)
        scenario.assertIcons(dark = false)
    }

    @Test
    fun theIconsAreOfTheCardForAsLongAsABackGestureHasItUnderThem() {
        val scenario = open("Apex Predator")
        scenario.assertIcons(dark = true)
        scenario.onActivity {
            it.onBackPressedDispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0.5f, 0f, BackEventCompat.EDGE_LEFT))
        }

        val seen =
            listOf(0f, 0.01f, 0.02f, 0.05f, 0.1f, 0.3f, 0.9f, 0.3f, 0.1f, 0.05f, 0.02f, 0.01f, 0f).map { progress ->
                scenario.onActivity {
                    it.onBackPressedDispatcher.dispatchOnBackProgressed(
                        BackEventCompat(progress, 0.5f, progress, BackEventCompat.EDGE_LEFT),
                    )
                }
                compose.waitForIdle()
                scenario.assertIcons(dark = cardIsUnderTheIcons())
                cardIsUnderTheIcons()
            }

        // Both ways.
        assertEquals(listOf(true, false, true), seen.filterIndexed { i, under -> i == 0 || under != seen[i - 1] })
    }

    // Between the tabs nothing moves. The card was beside the list, and covers it as the window gets narrower.
    @Test
    @Config(qualifiers = WIDE)
    fun aBackGestureThatOnlyFadesHandsTheIconsOverHalfwayThrough() {
        val scenario = open("Apex Predator")
        button(R.string.dock_score).performClick()
        compose.waitForIdle()
        RuntimeEnvironment.setQualifiers(SHORT)
        scenario.recreate()
        compose.waitForIdle()
        scenario.assertIcons(dark = false)
        scenario.onActivity {
            it.onBackPressedDispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0.5f, 0f, BackEventCompat.EDGE_LEFT))
        }

        for ((progress, dark) in listOf(0.2f to false, 0.4f to false, 0.6f to true, 0.9f to true, 0.4f to false)) {
            scenario.onActivity {
                it.onBackPressedDispatcher.dispatchOnBackProgressed(
                    BackEventCompat(progress, 0.5f, progress, BackEventCompat.EDGE_LEFT),
                )
            }
            compose.waitForIdle()
            scenario.assertIcons(dark)
        }

        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        detailOf("Apex Predator").assertExists()
        scenario.assertIcons(dark = true)
    }

    // Android's own edge to edge sets its icons again then.
    @Test
    fun theIconsReadAfterTheWindowChangesUnderTheSameActivity() {
        val scenario = open("Apex Predator")
        scenario.assertIcons(dark = true)

        scenario.onActivity {
            val now = Configuration(it.resources.configuration).apply { screenHeightDp -= 20 }
            it.window.decorView.dispatchConfigurationChanged(now)
            assertEquals("set again", false, it.window.darkIcons())
        }
        compose.waitForIdle()

        scenario.assertIcons(dark = true)
    }

    // Before it has gone all the way back to its place, which on a slow phone shows.
    @Test
    fun aCancelledBackGestureGivesTheIconsBackAsTheCardIsUnderThem() {
        val scenario = open("Apex Predator")
        scenario.onActivity {
            val back = it.onBackPressedDispatcher
            back.dispatchOnBackStarted(BackEventCompat(0.1f, 0.5f, 0.2f, BackEventCompat.EDGE_LEFT))
            back.dispatchOnBackProgressed(BackEventCompat(0.8f, 0.5f, 0.9f, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
        scenario.assertIcons(dark = false)

        compose.mainClock.autoAdvance = false
        scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackCancelled() }
        compose.mainClock.advanceTimeUntil { cardIsUnderTheIcons() }
        // Known only once it is drawn there.
        repeat(3) { compose.mainClock.advanceTimeByFrame() }

        // Still on its way.
        text(R.string.search_placeholder).assertExists()
        scenario.assertIcons(dark = true)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        scenario.assertIcons(dark = true)
    }

    @Test
    fun theIconsReadOverTheShadeOfASheetAndComeBackWithTheList() {
        val scenario = launchBehindTheBar()

        text(R.string.sets_filter).performClick()
        compose.waitForIdle()

        val sheet = ShadowDialog.getLatestDialog().window!!
        assertEquals("dark icons", false, sheet.darkIcons())
        scenario.assertIconsRead(sheet)
        button(R.string.close_sets).performClick()
        button(R.string.close_sets).assertDoesNotExist()
        scenario.assertIcons(dark = false)
    }

    // Taller than the window, it stops under the bar.
    @Test
    fun theIconsReadOverATallSheet() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = launchBehindTheBar()
        button(R.string.dock_score).performClick()
        button(R.string.new_game).performScrollTo().performClick()
        button(R.string.add_player).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        val sheet = ShadowDialog.getLatestDialog().window!!
        assertEquals("dark icons", false, sheet.darkIcons())
        scenario.assertIconsRead(sheet)
    }

    @Test
    @Config(qualifiers = WIDE)
    fun besideTheListTheHeadersColorGoesAcrossTheWholeWindow() {
        val scenario = open("Altruistic")

        scenario.assertIconsRead()
        assertEquals(
            1,
            scenario
                .underTheBar()
                .flatten()
                .toSet()
                .size,
        )

        scrollCardBy(PAST)
        scenario.assertIcons(dark = false)
        assertEquals(
            1,
            scenario
                .underTheBar()
                .flatten()
                .toSet()
                .size,
        )
    }

    @Test
    fun aKeyboardGoingBackUpTheCardStopsClearOfTheStrip() = focusStopsClearOfTheStrip("Altruistic")

    @Test
    @Config(qualifiers = WIDE)
    fun aKeyboardGoingBackUpTheCardStopsClearOfTheStripBesideTheList() = focusStopsClearOfTheStrip("Altruistic")

    private fun focusStopsClearOfTheStrip(name: String) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            val scenario = open(name)
            scrollCardBy(PAST)
            // Another control of the page, as the back button can have the focus from the start.
            compose.onNode(isSelectable() and hasText("English")).requestFocus().assertIsFocused()
            compose.waitForIdle()
            button(R.string.back).assertIsNotDisplayed()

            button(R.string.back).requestFocus().assertIsFocused()
            compose.waitForIdle()

            // The ring reaches 9dp past the control.
            button(R.string.back).assertClearOfTheBar(scenario, ring = 18)
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    @Test
    fun talkBackGoingBackUpTheCardStopsClearOfTheStrip() = talkBackStopsClearOfTheStrip("Parasitic")

    @Test
    @Config(qualifiers = WIDE)
    fun talkBackGoingBackUpTheCardStopsClearOfTheStripBesideTheList() = talkBackStopsClearOfTheStrip("Altruistic")

    private fun talkBackStopsClearOfTheStrip(name: String) {
        val scenario = open(name)
        val back = button(R.string.back)
        // Half of it under the strip.
        val half = back.fetchSemanticsNode().run { positionInWindow.y + size.height / 2 } - barHeight(scenario)
        scrollCardBy(half)

        // What TalkBack asks for as it moves to something not wholly in sight.
        val node = back.fetchSemanticsNode()
        compose.runOnUiThread {
            (node.root as ViewRootForTest).view.accessibilityNodeProvider.performAction(
                node.id,
                android.R.id.accessibilityActionShowOnScreen,
                null,
            )
        }
        compose.waitForIdle()

        back.assertClearOfTheBar(scenario)
    }

    private fun SemanticsNodeInteraction.assertClearOfTheBar(
        scenario: ActivityScenario<MainActivity>,
        ring: Int = 0,
    ) {
        val top = fetchSemanticsNode().positionInWindow.y - ring
        assertTrue("$top", top >= barHeight(scenario))
        assertIsDisplayed()
    }

    private fun barHeight(scenario: ActivityScenario<MainActivity>): Int = scenario.underTheBar().size

    private fun launchBehindTheBar(): ActivityScenario<MainActivity> {
        showBars(NavigationBarSide.Below)
        return launchPastNotice()
    }

    // With text large enough, and enough of it, for the whole panel to scroll past.
    private fun open(name: String): ActivityScenario<MainActivity> {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = launchBehindTheBar()
        scrollListTo(cardNamed(name))
        card(name).performClick()
        compose.waitForIdle()
        compose.onNode(isHeading() and hasText(name)).assertExists()
        return scenario
    }

    private fun scrollCardBy(y: Float) {
        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

    private fun scrollBy(y: Float) {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, y) }
        compose.waitForIdle()
    }

    // To the middle of the bar, which is 48 pixels tall.
    private fun cardIsUnderTheIcons() =
        compose
            .onNode(cardPage)
            .fetchSemanticsNode()
            .positionInWindow.y <= 24f

    private fun Window.darkIcons() = WindowCompat.getInsetsController(this, decorView).isAppearanceLightStatusBars

    private fun ActivityScenario<MainActivity>.assertIcons(dark: Boolean) =
        onActivity { assertEquals("dark icons", dark, it.window.darkIcons()) }

    // Every glyph of the bar has the 3:1 the design asks of glyphs, wherever Android puts it.
    private fun ActivityScenario<MainActivity>.assertIconsRead(over: Window? = null) {
        var dark = false
        onActivity { dark = (over ?: it.window).darkIcons() }
        val icons = if (dark) Color.BLACK else Color.WHITE
        val worst = underTheBar(over).flatten().minOf { ColorUtils.calculateContrast(icons, it) }
        assertTrue("$worst:1 for ${if (dark) "dark" else "light"} icons", worst >= 3)
    }

    // The rows of pixels under the status bar, with what a window over the app's draws on them.
    private fun ActivityScenario<MainActivity>.underTheBar(over: Window? = null): List<List<Int>> {
        val rows = mutableListOf<List<Int>>()
        onActivity {
            val view = it.window.decorView
            val height =
                WindowInsetsCompat
                    .toWindowInsetsCompat(view.rootWindowInsets)
                    .getInsets(WindowInsetsCompat.Type.statusBars())
                    .top
            check(height > 0) { "No status bar" }
            val bar = Bitmap.createBitmap(view.width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bar)
            view.draw(canvas)
            over?.decorView?.draw(canvas)
            for (y in 0 until height) {
                val row = IntArray(bar.width)
                bar.getPixels(row, 0, bar.width, 0, y, bar.width, 1)
                rows += row.toList()
            }
        }
        return rows
    }
}

// Pixels at xhdpi: the panel is 840 tall under the bar. Part of it, and all of it.
private const val PASSING = 300f
private const val PAST = 900f
