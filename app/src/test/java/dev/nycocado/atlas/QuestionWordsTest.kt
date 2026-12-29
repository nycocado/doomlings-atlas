package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.Answers
import dev.nycocado.atlas.scoring.Asked
import dev.nycocado.atlas.scoring.ChoiceShape
import dev.nycocado.atlas.scoring.GameCard
import dev.nycocado.atlas.scoring.Question
import dev.nycocado.atlas.scoring.SavedPlayer
import dev.nycocado.atlas.scoring.sampleCard
import dev.nycocado.atlas.scoring.sampleDetails
import dev.nycocado.atlas.scoring.sampleTrait
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// A question of a card that no words were written for, as one of an expansion's. No Classic card has such a rule, so Adorable,
// which asks nothing, stands for it.
@HiltAndroidTest
class QuestionWordsTest : AtlasBehaviorTest() {
    private fun ask(
        shape: ChoiceShape,
        id: String = sampleTrait("adorable"),
    ) {
        val asked = Asked.Choice(GameCard(sampleCard(id), sampleDetails(id).name), shape, null, missing = true)
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme { Question(asked, SavedPlayer(0, "Ana", ""), Answers({ _, _ -> }, {}, {}, {})) }
            }
        }
        compose.waitForIdle()
    }

    private fun says(
        text: String,
        times: Int,
    ) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).assertCountEquals(times)

    @Test
    fun aYesOrNoIsNotOfTheThirdCatastrophe() {
        ask(ChoiceShape.YesNo)

        // The small card and the title.
        says("Adorable", 2)
        says("3rd", 0)
    }

    @Test
    fun aCatastropheIsNotOfTheWorldsEnd() {
        ask(ChoiceShape.Catastrophe)

        // The small card and the title.
        says("Adorable", 2)
        says("World's End", 0)
    }

    @Test
    fun aTraitIsNotDrawn() {
        ask(ChoiceShape.Trait)

        // The small card and the title.
        says("Adorable", 2)
        says("draw", 0)
    }

    // "Não mudou" and "Mudou": one above the other, each on its line.
    @Test
    @Config(qualifiers = "pt-w360dp-h800dp-xhdpi")
    fun anAnswerOfTwoWordsStaysOnItsLine() {
        RuntimeEnvironment.setFontScale(2f)
        ask(ChoiceShape.ColorChange, sampleTrait("faith"))

        val (kept, changed) =
            listOf(R.string.color_kept, R.string.color_changed).map {
                compose.onNode(isSelectable() and hasText(string(it))).fetchSemanticsNode().boundsInRoot
            }

        assertTrue("$kept $changed", kept.bottom <= changed.top)
        assertEquals(changed.height, kept.height, 1f)
    }
}
