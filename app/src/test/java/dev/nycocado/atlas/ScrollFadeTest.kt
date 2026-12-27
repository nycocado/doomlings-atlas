package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange
import androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.component.scrollFade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.abs

// By what is drawn, at both edges of what scrolls. A line of pixels along the edge is told by how much ink it has, against the
// same line of the content where it shows whole.
@HiltAndroidTest
@Config(qualifiers = "w360dp-h320dp-xhdpi")
class ScrollFadeTest : ScoreBehaviorTest() {
    // Ink all over, so that every line says how much of it is left. In the notice and the question the lines nearest to the
    // edge are blank with this little hidden.
    @Test
    fun anEdgeIsMoreErasedTheMoreIsHidden() {
        launchPastNotice().onActivity {
            it.setContent {
                val scroll = rememberScrollState()
                Box(
                    Modifier
                        .background(Color.White)
                        .height(100.dp)
                        .fillMaxWidth()
                        .scrollFade(scroll)
                        .verticalScroll(scroll),
                ) { Box(Modifier.height(300.dp).fillMaxWidth().background(Color.Black)) }
            }
        }

        Edge.entries.forEach { edge ->
            val left =
                listOf(0, 1, 6, 12, 24, 48).map { hidden ->
                    val ink = compose.onNode(scrollingList).inkFrom(edge, hidden)
                    ink.take(FADE).average() / ink[FADE * 2]
                }
            assertEquals("$edge at rest", 1.0, left.first(), 0.0)
            assertTrue("$edge: $left", left.dropLast(1).zipWithNext().all { (less, more) -> more < less })
            assertEquals("$edge, whole from 24dp on", left[4], left[5], 0.0)
        }
    }

    @Test
    fun theFadeOfTheNoticeIsAsDeepAsWhatIsHidden() {
        RuntimeEnvironment.setFontScale(2f)
        launch()

        assertFadeGrows(
            compose.onNode(scrollingList and hasAnyDescendant(hasText(string(R.string.unofficial_explanation)))),
        )
    }

    @Test
    fun theFadeOfTheQuestionIsAsDeepAsWhatIsHidden() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        askToEndTheGame(scenario)

        assertFadeGrows(text(R.string.replace_game_question))
    }

    // The fade over the list's margins stays as it is, and the track's end goes into it.
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun theEndOfTheKindsFadesAsFarAsItIsInTheMargin() {
        launchPastNotice()
        val row =
            compose.onNode(
                SemanticsMatcher.keyIsDefined(HorizontalScrollAxisRange) and hasAnyDescendant(isSelectable()),
            )
        val surface = Color(0xFFFFF4E8)

        Edge.entries.forEach { edge ->
            val whole = row.inkFrom(edge, hidden = 0, HorizontalScrollAxisRange, surface)
            // But for the line that covers a sticker's edge, half of it outside.
            assertEquals("$edge at rest: ink in the margin", 0f, whole.take(MARGIN - 1).sum(), 0f)
            val left =
                listOf(0, 1, 6, 12, 24).map { hidden ->
                    val ink = row.inkFrom(edge, hidden, HorizontalScrollAxisRange, surface)
                    val lines = ink.zip(whole.drop(hidden * PX)).take(FADE * 2).withIndex()
                    lines.filter { (_, ink) -> ink.second > 5 }.forEach { (line, ink) ->
                        val expected = if (line < MARGIN) (line + 0.5f) / MARGIN else 1f
                        val here = "$edge, ${hidden}dp hidden, ${line / PX}dp in"
                        assertEquals(here, expected, ink.first / ink.second, 0.03f)
                    }
                    // Of the track's own first 24dp.
                    ink.take(MARGIN - hidden * PX + FADE).sum() / whole.take(MARGIN + FADE).sum()
                }
            assertTrue("$edge: $left", left.zipWithNext().all { (less, more) -> more < less })
        }
    }

    private fun assertFadeGrows(text: SemanticsNodeInteraction) =
        Edge.entries.forEach { edge ->
            // At rest there is no fade: with one, the rows that then move away from the edge would seem to gain ink.
            val whole = text.inkFrom(edge, hidden = 0)
            listOf(1, 6, 12, 24, 48).forEach { hidden ->
                val depth = minOf(hidden * PX, FADE)
                val rows = text.inkFrom(edge, hidden).zip(whole.drop(hidden * PX)).take(FADE)
                // Past the notice's own outline, which doesn't scroll, and where there is enough ink to tell.
                val inked = rows.withIndex().filter { (row, ink) -> row >= 3 * PX && ink.second > 5 }
                inked.forEach { (row, ink) ->
                    val erased = 1 - ink.first / ink.second
                    val expected = (1 - (row + 0.5f) / depth).coerceAtLeast(0f)
                    assertTrue(
                        "$edge, ${hidden}dp hidden: $erased erased at ${row / PX}dp, not $expected",
                        abs(erased - expected) < 0.03f,
                    )
                }
                assertTrue("$edge, ${hidden}dp hidden: no ink to tell", inked.isNotEmpty())
                val judged = hidden < 12 || inked.first().index < depth
                assertTrue("$edge, ${hidden}dp hidden: no ink in the fade", judged)
            }
        }

    private enum class Edge { Start, End }

    // How much ink each line of pixels has, from an edge inwards, with that many dp hidden past it.
    private fun SemanticsNodeInteraction.inkFrom(
        edge: Edge,
        hidden: Int,
        axis: SemanticsPropertyKey<ScrollAxisRange> = VerticalScrollAxisRange,
        paper: Color = Color.White,
    ): List<Float> {
        val range = { fetchSemanticsNode().config[axis] }
        val sideways = axis == HorizontalScrollAxisRange
        val to = if (edge == Edge.Start) hidden * PX.toFloat() else range().maxValue() - hidden * PX
        performSemanticsAction(SemanticsActions.ScrollBy) {
            val by = to - range().value()
            if (sideways) it(by, 0f) else it(0f, by)
        }
        compose.waitForIdle()
        assertEquals(to, range().value())

        val image = captureToImage().toPixelMap()

        // Not by luminance, which doesn't change evenly as a color is erased.
        fun ink(
            x: Int,
            y: Int,
        ) = image[x, y].run { abs(red - paper.red) + abs(green - paper.green) + abs(blue - paper.blue) }
        val lines =
            if (sideways) {
                List(image.width) { x -> (0 until image.height).map { y -> ink(x, y) }.sum() }
            } else {
                // Clear of the rounded corners.
                val columns = image.width / 5 until image.width * 4 / 5
                List(image.height) { y -> columns.map { x -> ink(x, y) }.sum() }
            }
        return if (edge == Edge.Start) lines else lines.reversed()
    }
}

// The pixels of a dp at xhdpi, of the 24dp of a whole fade and of the 20dp of the list's margin.
private const val PX = 2
private const val FADE = 24 * PX
private const val MARGIN = 20 * PX
