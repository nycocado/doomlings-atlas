package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

// The compendium's header in a narrow window, such as half of a tablet's that is split.
@HiltAndroidTest
class HeaderBesideCardTest : AtlasBehaviorTest() {
    private val named get() = compose.onNode(isHeading() and hasText(string(R.string.app_name)))
    private val logoSaysTheName get() = isHeading() and hasContentDescription(string(R.string.app_name))
    private val searchField get() = compose.onNode(hasSetTextAction())
    private val info get() = button(R.string.about)

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        return layouts.single()
    }

    // Its lines end only between words, inside the room it has.
    private fun TextLayoutResult.assertWholeWords(case: String) {
        val text = layoutInput.text.text
        val lines = (0 until lineCount).map { text.substring(getLineStart(it), getLineEnd(it)).trim() }
        assertEquals(case, text, lines.joinToString(" "))
        val widest = (0 until lineCount).maxOf { getLineRight(it) }
        assertTrue("$case: $widest in ${layoutInput.constraints}", widest <= layoutInput.constraints.maxWidth)
    }

    private fun apart(
        a: DpRect,
        b: DpRect,
    ) = a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top

    // Each window, with the languages of the interface and the sizes of text.
    private fun everywhere(check: (case: String, window: Dp) -> Unit) =
        listOf(420 to 700, 426 to 883, 446 to 411, 600 to 800, 640 to 800).forEach { (width, height) ->
            listOf("en-rUS", "pt-rBR", "es-rMX").forEach { language ->
                listOf(1f, 1.3f, 2f).forEach { scale ->
                    val land = if (width > height) "land" else "port"
                    RuntimeEnvironment.setQualifiers("$language-w${width}dp-h${height}dp-$land-xhdpi")
                    RuntimeEnvironment.setFontScale(scale)
                    val scenario = launchPastNotice()
                    check("$width, $language, $scale", width.dp)
                    scenario.close()
                    process.restart()
                }
            }
        }

    @Test
    fun itsNameSearchAndButtonAreWholeAndApart() =
        everywhere { case, window ->
            val button = info.assertIsDisplayed().getUnclippedBoundsInRoot()
            val search = searchField.assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$case: $button", button.width >= 48.dp && button.height >= 48.dp && button.right <= window)
            assertTrue("$case: $search", search.width >= 200.dp && search.left >= 0.dp && search.right <= window)
            assertTrue("$case: $button over $search", apart(button, search))
            val hint = compose.onNodeWithText(string(R.string.search_placeholder), useUnmergedTree = true).textLayout()
            assertFalse("$case: the hint is cut", hint.hasVisualOverflow || hint.isLineEllipsized(0))

            // In a single row the name can give way, and the logo says it.
            val given = compose.onAllNodes(logoSaysTheName).fetchSemanticsNodes().isNotEmpty()
            if (!given) {
                val name = named.assertIsDisplayed().getUnclippedBoundsInRoot()
                named.textLayout().assertWholeWords(case)
                assertTrue("$case: $name", name.left >= 0.dp && name.right <= window)
                assertTrue("$case: $name over $button", apart(name, button))
                assertTrue("$case: $name over $search", apart(name, search))
            }
        }
}
