package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.Effect
import dev.nycocado.atlas.card.face
import dev.nycocado.atlas.carddetail.BlockBubble
import dev.nycocado.atlas.carddetail.FishCollector
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The data writes a negative number with a hyphen, and the app draws it with the minus of its own numbers.
@HiltAndroidTest
class MinusTest : AtlasBehaviorTest() {
    @Test
    fun theDetailDrawsTheMinusAndTheSearchStillReadsTheHyphen() {
        launchPastNotice()
        text(R.string.kind_catastrophes).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("-1 for every red trait")
        compose.onNode(hasContentDescription("Ice Age")).performClick()

        compose.onNodeWithText("\u22121 for every red trait in your trait pile.").assertIsDisplayed()
    }

    // No card cites a name right after a negative number, so a made-up trait cites the real Heat Vision.
    @Test
    fun aNameCitedRightAfterANegativeNumberKeepsItsLink() {
        val trait =
            FishCollector.copy(effects = listOf(Effect(text = "Receive -1 Heat Vision, for 3-5 turns.")))
        val library =
            CardLibrary.decode(
                context.assets
                    .open("cards/cards.json")
                    .bufferedReader()
                    .use { it.readText() },
            )
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    BlockBubble(trait.face().blocks.first(), CardLanguage.English, trait, trait.colors, library)
                }
            }
        }

        val text =
            compose
                .onNode(hasText("Receive", substring = true))
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .single()
        // The name is drawn with a no-break space, and a word joiner before its arrow.
        val link = text.getLinkAnnotations(0, text.length).single()
        assertEquals("Heat\u00A0Vision", text.substring(link.start, link.end).substringBefore('\u2060'))
        assertEquals("Receive \u22121 ", text.substring(0, link.start))
        assertTrue(text.endsWith(", for 3-5 turns."))
    }
}
