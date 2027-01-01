package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.carddetail.CardDetailContent
import dev.nycocado.atlas.carddetail.FishCollector
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val SIDEWAYS = "w914dp-h411dp-land-xhdpi"

// Where a card, its badge and its texts go in windows of each width.
@HiltAndroidTest
@Config(qualifiers = SIDEWAYS)
class CardLayoutTest : AtlasBehaviorTest() {
    private val density get() = Density(context.resources.displayMetrics.density)

    private fun px(dp: Int) = with(density) { dp.dp.toPx() }

    // Level, for its sides to be found in the pixels.
    private fun open(onBack: () -> Unit = {}): ActivityScenario<MainActivity> {
        val scenario = launchPastNotice()
        scenario.onActivity {
            it.setContent { AtlasTheme { CardDetailContent(FishCollector, tilt = 0f, onBack) } }
        }
        compose.waitForIdle()
        return scenario
    }

    private val screen get() = compose.onAllNodes(isRoot()).onFirst()

    private fun pixels(): PixelMap = screen.captureToImage().toPixelMap()

    private fun PixelMap.leftOf(column: Int) = IntArray(column * height) { this[it % column, it / column].hashCode() }

    private val scroll
        get() =
            compose
                .onNode(cardPage)
                .fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
                .value()

    private val nameTop
        get() =
            detailOf(FishCollector.name)
                .fetchSemanticsNode()
                .positionInRoot.y

    private val badge get() = compose.onNode(pointsBadge).fetchSemanticsNode().boundsInRoot

    private fun swipeUpFrom(place: Offset) {
        screen.performTouchInput {
            down(place)
            repeat(10) { moveBy(Offset(0f, -px(10))) }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun theTextScrollsWhileTheCardItsBadgeAndTheBackButtonStay() {
        RuntimeEnvironment.setFontScale(2f)
        open()
        val before = pixels()
        val top = nameTop

        swipeUpFrom(Offset(before.width * 3f / 4, before.height / 2f))

        assertTrue("the text stays at $top", nameTop < top)
        // As far as the badge goes past the panel, with its shadow.
        val still = before.width / 2 + px(33).toInt()
        assertArrayEquals(before.leftOf(still), pixels().leftOf(still))
    }

    @Test
    fun aSwipeOnThePanelScrollsTheTextToo() {
        RuntimeEnvironment.setFontScale(2f)
        open()
        val top = nameTop

        swipeUpFrom(Offset(px(100), px(350)))

        assertTrue("the text stays at $top", nameTop < top)
        assertTrue(scroll > 0f)
    }

    // A touch on what moves only stops it. The panel stops the text too, and the button, which stays, takes the tap.
    @Test
    fun aTapOnTheBackButtonClosesTheCardWhileItsTextStillMoves() {
        RuntimeEnvironment.setQualifiers("w840dp-h240dp-land-xhdpi")
        RuntimeEnvironment.setFontScale(2f)
        listOf(false, true).forEach { onTheButton ->
            var closed = false
            val scenario = open { closed = true }
            val back = button(R.string.back).fetchSemanticsNode().boundsInRoot.center
            val end =
                compose
                    .onNode(cardPage)
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange]
                    .maxValue()
            compose.mainClock.autoAdvance = false
            screen.performTouchInput {
                down(Offset(width * 3f / 4, height * 0.8f))
                repeat(6) { moveBy(Offset(0f, -px(12)), 8) }
                up()
            }
            compose.mainClock.advanceTimeBy(100)
            val before = scroll
            compose.mainClock.advanceTimeBy(32)
            assertTrue("it doesn't move", scroll > before)

            screen.performTouchInput {
                down(if (onTheButton) back else Offset(px(300), px(220)))
                advanceEventTime(40)
                up()
            }
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()

            assertEquals(onTheButton, closed)
            // At its end, or stopped on the way.
            assertEquals(onTheButton, scroll == end)
            scenario.close()
        }
    }

    // By the ink of its outline, from the middle of the panel.
    private fun PixelMap.cardSides(): Rect {
        fun outline(step: Offset): Offset {
            var at = Offset(width / 4f, height / 2f)
            while (this[at.x.toInt(), at.y.toInt()] != Ink) at += step
            return at + step * px(3)
        }
        return Rect(
            outline(Offset(-1f, 0f)).x,
            outline(Offset(0f, -1f)).y,
            outline(Offset(1f, 0f)).x,
            outline(Offset(0f, 1f)).y,
        )
    }

    @Test
    fun theCardIsWholeInEachWindowWithTheNameStartingAtItsTop() {
        // 320dp at most, 144dp less than the panel, and what the height leaves.
        mapOf(
            "w1280dp-h800dp-land-hdpi" to 320f,
            "w840dp-h800dp-land-hdpi" to 276f,
            "w914dp-h411dp-land-hdpi" to 271f,
            "w840dp-h240dp-land-hdpi" to 149f,
        ).forEach { (window, width) ->
            RuntimeEnvironment.setQualifiers(window)
            val scenario = open()

            val sides = pixels().cardSides()

            assertEquals(window, width, sides.width / density.density, 2f)
            assertEquals(window, 541f / 756, sides.width / sides.height, 0.02f)
            assertEquals(window, sides.top, nameTop, px(2))
            assertEquals(window, 0f, scroll)
            scenario.close()
        }
    }

    @Test
    fun theBadgeIsLevelWithTheFirstLineOfTheNameAndNeverOverTheText() {
        // How far down the text the middle of that line is, in dp, at each size of the text.
        for ((fontScale, line) in listOf(1f to 22f, 2f to 26f)) {
            for (window in listOf("w1280dp-h800dp-land-xhdpi", SIDEWAYS)) {
                RuntimeEnvironment.setQualifiers(window)
                RuntimeEnvironment.setFontScale(fontScale)
                val scenario = open()

                assertEquals("$window $fontScale", line, (badge.center.y - nameTop) / density.density, 2f)
                compose
                    .onAllNodes(hasAnyAncestor(cardPage))
                    .fetchSemanticsNodes()
                    .map { it.boundsInRoot }
                    .filterNot { it.isEmpty }
                    .forEach { assertTrue("$window $fontScale: $it", it.left > badge.right + px(3)) }
                scenario.close()
            }
        }
    }

    private val SemanticsNodeInteraction.sides get() = fetchSemanticsNode().run { Rect(positionInRoot, size.toSize()) }

    // In dp from the left, of a text large enough to wrap, 18dp inside its bubble.
    private fun textSides(): Pair<Float, Float> {
        val text = compose.onNode(hasText("Steal", substring = true)).sides
        return text.left / density.density - 18 to text.right / density.density + 18
    }

    @Test
    fun theTextUnderTheCardIsAColumnInTheMiddleOfWhatTheBarsLeave() {
        mapOf(
            ("w800dp-h1280dp-port-xhdpi" to NavigationBarSide.Gestures) to (80f to 720f),
            // Its bar takes 48dp.
            ("w800dp-h500dp-land-xhdpi" to NavigationBarSide.Left) to (104f to 744f),
            ("w800dp-h500dp-land-xhdpi" to NavigationBarSide.Right) to (56f to 696f),
            // No wider than the column.
            ("w600dp-h900dp-port-xhdpi" to NavigationBarSide.Gestures) to (0f to 600f),
        ).forEach { (window, column) ->
            RuntimeEnvironment.setQualifiers(window.first)
            RuntimeEnvironment.setFontScale(2f)
            showBars(window.second)
            val scenario = open()

            assertEquals("$window", column.first + 20 to column.second - 20, textSides())
            assertEquals("$window", column.second - 64, badge.right / density.density, 1f)
            assertClearOfBars()
            scenario.close()
        }
    }

    @Test
    fun theTextBesideTheCardEndsClearOfWhatIsAtTheSidesAndIsNeverWiderThanAColumn() {
        mapOf(
            (SIDEWAYS to NavigationBarSide.Left) to (457f + 48 to 914f - 20),
            (SIDEWAYS to NavigationBarSide.Right) to (457f + 48 to 914f - 48 - 20),
            ("w1600dp-h900dp-land-xhdpi" to NavigationBarSide.Gestures) to (800f + 48 to 800f + 640 - 20),
        ).forEach { (window, text) ->
            RuntimeEnvironment.setQualifiers(window.first)
            RuntimeEnvironment.setFontScale(2f)
            showBars(window.second)
            val scenario = open()

            assertEquals("$window", text, textSides())
            assertClearOfBars()
            val left = if (window.second == NavigationBarSide.Left) 48f else 0f
            assertEquals("$window", left + 16, button(R.string.back).sides.left / density.density)
            scenario.close()
        }
    }
}

private val Ink = Color(0xFF23173B)
