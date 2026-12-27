package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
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

// By what is drawn, at both edges of a text that scrolls. A row of pixels is told by how much ink it has, against the same row
// of the text where it shows whole.
@HiltAndroidTest
@Config(qualifiers = "w360dp-h320dp-xhdpi")
class ScrollFadeTest : ScoreBehaviorTest() {
    // Ink all over, so that every row says how much of it is left. In the notice and the question the rows nearest to the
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
                        .scrollFade(scroll, Orientation.Vertical)
                        .verticalScroll(scroll),
                ) { Box(Modifier.height(300.dp).fillMaxWidth().background(Color.Black)) }
            }
        }

        Edge.entries.forEach { edge ->
            val left =
                listOf(0, 1, 6, 12, 24, 48).map { hidden ->
                    val ink = compose.onNode(scrollingList).inkFrom(edge, hidden, paper = 0f)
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

    // How much ink each row of pixels has, from an edge inwards, with that many dp hidden past it.
    private fun SemanticsNodeInteraction.inkFrom(
        edge: Edge,
        hidden: Int,
        paper: Float? = null,
    ): List<Float> {
        val range = { fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange] }
        val to = if (edge == Edge.Start) hidden * PX.toFloat() else range().maxValue() - hidden * PX
        performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, to - range().value()) }
        compose.waitForIdle()
        assertEquals(to, range().value())

        val image = captureToImage().toPixelMap()
        // Clear of the rounded corners.
        val columns = image.width / 5 until image.width * 4 / 5
        // Not the luminance, which doesn't change evenly as a color is erased.
        val dark = List(image.height) { y -> columns.map { x -> image[x, y].run { 3 - red - green - blue } } }
        val lightest = paper ?: dark.minOf { it.min() }
        val rows = dark.map { row -> row.sumOf { (it - lightest).toDouble() }.toFloat() }
        return if (edge == Edge.Start) rows else rows.reversed()
    }
}

// The pixels of a dp at xhdpi, and of the 24dp of a whole fade.
private const val PX = 2
private const val FADE = 24 * PX
