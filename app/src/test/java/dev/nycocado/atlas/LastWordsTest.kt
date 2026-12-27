package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment

// In large text a sentence of the interface ends in a word alone only where the one before doesn't fit beside it.
// A button's label isn't here, as TalkBack gets it from the button: the images of ScoreHomeSummaryWhole and GameMatchWhole show it.
@HiltAndroidTest
class LastWordsTest : ScoreBehaviorTest() {
    private val alone = mutableListOf<String>()
    private val license =
        SemanticsMatcher("a license") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == string(R.string.show_license)
        }

    private fun everywhere(walk: ActivityScenario<MainActivity>.(look: () -> Unit) -> Unit) {
        listOf("en", "pt", "es").forEach { language ->
            listOf(320 to 2f, 360 to 2f, 411 to 2f, 320 to 1.3f).forEach { (width, font) ->
                // As tall as the longest page.
                RuntimeEnvironment.setQualifiers("+$language-w${width}dp-h2400dp-xhdpi")
                RuntimeEnvironment.setFontScale(font)
                gameFile.delete()
                val scenario = launchPastNotice()
                scenario.walk { alone += textsEndingInAWordAlone().map { "$language $width at $font: $it" } }
                scenario.close()
                process.restart()
            }
        }
        assertEquals("", alone.distinct().joinToString("\n"))
    }

    private fun textsEndingInAWordAlone(): List<String> {
        compose.waitForIdle()
        return compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            // A library's name isn't a sentence.
            .filter { node -> generateSequence(node) { it.parent }.none(license::matches) }
            .flatMap { node ->
                mutableListOf<TextLayoutResult>().also {
                    node.config[SemanticsActions.GetTextLayoutResult].action!!(it)
                }
                // What a card prints says its language.
            }.filter { layout ->
                layout.layoutInput.text.spanStyles
                    .none { it.item.localeList != null }
            }.filter { it.endsInAWordAlone() }
            .map { layout -> layout.lines().joinToString(" / ") }
    }

    private fun TextLayoutResult.lines() =
        (0 until lineCount).map { layoutInput.text.substring(getLineStart(it), getLineEnd(it, visibleEnd = true)) }

    private fun TextLayoutResult.endsInAWordAlone(): Boolean {
        val lines = lines()
        // In a title of three words, as Todos os traits, any line but one is a word alone.
        if (layoutInput.text.split(' ').size <= 3) return false
        // Not a sentence: Etapa 2 de 3 · Pilhas.
        if (lines[lines.size.coerceAtLeast(2) - 2].endsWith('·')) return false
        if (lines.size < 2 || lines.last().any { it == ' ' || it == '\u00A0' } ||
            ' ' !in lines[lines.size - 2]
        ) {
            return false
        }
        val before = getLineEnd(lineCount - 2, visibleEnd = true)
        val word = lines[lines.size - 2].substringAfterLast(' ')
        val wordWidth = getLineRight(lineCount - 2) - getHorizontalPosition(before - word.length, true)
        val space = layoutInput.style.fontSize.value * layoutInput.density.density * layoutInput.density.fontScale / 4
        return getLineRight(lineCount - 1) - getLineLeft(lineCount - 1) + space + wordWidth <=
            layoutInput.constraints.maxWidth
    }

    @Test
    fun inTheListAndAbout() =
        everywhere { look ->
            look()
            button(R.string.about).performClick()
            // They load off the main thread.
            compose.waitUntil(10_000) { compose.onAllNodes(license).fetchSemanticsNodes().isNotEmpty() }
            look()
        }

    @Test
    fun inTheScoreTabAndTheGame() =
        everywhere { look ->
            button(R.string.dock_score).performClick()
            look()
            startGame()
            look()
            button(R.string.add_player).performClick()
            look()
            nameField.performTextInput("Ana")
            button(R.string.gene_pool_blue).performClick()
            button(R.string.add).performClick()
            look()
            addPlayer("Bruno", R.string.gene_pool_pink)
            look()
            button(R.string.build_piles).performClick()
            look()
            pressBack(this)
            look()
            button(R.string.end_game).performClick()
            look()
        }

    @Test
    fun inThePicker() =
        everywhere { look ->
            button(R.string.dock_score).performClick()
            startGame()
            slot(1).performClick()
            look()
        }
}
