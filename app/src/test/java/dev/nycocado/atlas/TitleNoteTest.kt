package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Where the note of a section's title goes: at the end of its line, or under it as a subtitle.
@HiltAndroidTest
class TitleNoteTest : WideScoreTest() {
    private val languages = listOf("en", "pt", "es")

    private fun title(text: String) = compose.onNode(isHeading() and hasText(text, substring = true))

    private fun titlesOfTheStep() =
        listOf(
            title(string(R.string.who_played)) to text(R.string.clockwise),
            title("Catastrophes") to text(R.string.third_ends),
        )

    private fun titleOfTheSheet(): Pair<SemanticsNodeInteraction, SemanticsNodeInteraction> {
        // Not by touch: large text leaves the player under the button.
        token("Ana").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        return title(string(R.string.type_gene_pool)) to text(R.string.gene_pool_hint)
    }

    private fun assertOnOneLine(
        window: String,
        pair: Pair<SemanticsNodeInteraction, SemanticsNodeInteraction>,
    ) {
        val (title, note) = pair.toList().map(::place)
        assertTrue("$window: $title, $note", note.top < title.bottom && note.left > title.right)
    }

    private fun assertUnder(
        window: String,
        pair: Pair<SemanticsNodeInteraction, SemanticsNodeInteraction>,
    ) {
        val (title, note) = pair.toList().map(::place)
        assertTrue("$window: $title, $note", note.top >= title.bottom - 1.dp)
        assertNear(title.left, note.left)
    }

    @Test
    fun atNormalTextTheTitleAndItsNoteAreOnOneLineInEveryLanguage() =
        languages.forEach { language ->
            listOf("w360dp-h800dp-xhdpi", "w411dp-h891dp-xhdpi").forEach { size ->
                val window = "$language-$size"
                openTheTab(window)
                assertOnOneLine(
                    window,
                    title(string(R.string.game_in_progress)) to
                        compose.onNode(hasText(context.getString(R.string.started_today, ""), substring = true)),
                )
                button(R.string.continue_game).performScrollTo().performClick()
                compose.waitForIdle()
                titlesOfTheStep().forEach { assertOnOneLine(window, it) }
                assertOnOneLine(window, titleOfTheSheet())
                startOver()
            }
        }

    @Test
    fun aNoteThatDoesntFitBesideTheTitleStartsUnderItsStart() =
        languages.forEach { language ->
            val window = "$language-w320dp-h800dp-xhdpi"
            openGame(window, fontScale = 2f)
            titlesOfTheStep().forEach { assertUnder(window, it) }
            assertUnder(window, titleOfTheSheet())
            startOver()
        }

    // The ring is drawn 4dp inside the link's touch target.
    @Test
    fun theFocusRingOfALinkUnderATitleIsClearOfIt() {
        var under = 0
        val sizes = listOf("w320dp-h800dp-xhdpi" to 1f, "w320dp-h800dp-xhdpi" to 1.3f, "w360dp-h800dp-xhdpi" to 2f)
        languages.forEach { language ->
            sizes.forEach { (size, scale) ->
                val window = "$language-$size at $scale"
                openGame("$language-$size", fontScale = scale)
                token("Ana").performSemanticsAction(SemanticsActions.OnClick)
                compose.waitForIdle()
                val title = place(title(string(R.string.edit_player)))
                val link = place(button(R.string.change_seat))
                if ((link.top + link.bottom) / 2 > title.bottom) {
                    under++
                    assertTrue("$window: $title, $link", link.top + 4.dp > title.bottom)
                }
                startOver()
            }
        }
        assertTrue("$under", under >= 4)
    }

    // Beside "Catastrophes" the numbers of the slots already say that they are in order.
    @Test
    fun theTitleOfTheCatastrophesIsOnlyTheirNameAndTalkBackReadsItsNote() =
        languages.forEach { language ->
            openGame("$language-w411dp-h891dp-xhdpi")
            val title = title("Catastrophes").fetchSemanticsNode()
            assertEquals(listOf("Catastrophes"), title.config[SemanticsProperties.Text].map { it.text })
            text(R.string.third_ends).assertExists()
            startOver()
        }
}
