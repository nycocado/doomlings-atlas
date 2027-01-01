package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.compendium.CardBrowsing
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.scoring.CatastrophePicker
import dev.nycocado.atlas.scoring.GameContent
import dev.nycocado.atlas.scoring.GameStep
import dev.nycocado.atlas.scoring.GameSummary
import dev.nycocado.atlas.scoring.MatchState
import dev.nycocado.atlas.scoring.NoActions
import dev.nycocado.atlas.scoring.NoPilesActions
import dev.nycocado.atlas.scoring.SamplePlayers
import dev.nycocado.atlas.scoring.ScoreHomeContent
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val UPRIGHT = "w411dp-h891dp-port-xxhdpi"

// Under 840dp, where the title leaves too.
private const val SIDEWAYS = "w800dp-h360dp-land-xxhdpi"

// The header of each screen follows its content as the content changes under it.
@HiltAndroidTest
class HeaderOverContentTest : AtlasBehaviorTest() {
    // Classic has no trait that is both blue and green.
    @Test
    fun theCompendiumsHeaderOpensOnceAFilterLeavesFewCards() {
        launchPastNotice()
        heading(R.string.app_name).assertIsDisplayed()
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center.copy(y = center.y - 130.dp.toPx()), endVelocity = 0f, durationMillis = 300)
        }
        heading(R.string.app_name).assertIsNotDisplayed()

        compose.onNode(isSelectable() and hasText(string(R.string.color_blue))).performClick()
        heading(R.string.app_name).assertIsNotDisplayed()
        compose.onNode(green).performClick()

        text(R.string.no_results_filters).assertIsDisplayed()
        heading(R.string.app_name).assertIsDisplayed()
    }

    // As TalkBack or Switch Access clicks: a finger stops the list first, and the header moves on to its end.
    @Test
    @Config(qualifiers = "w411dp-h891dp-xhdpi")
    fun aCardOpenedWhileTheHeaderClosesLeavesItWholeOnAPhone() {
        val scenario = launchPastNotice()
        val open = searchTop()
        compose.mainClock.autoAdvance = false
        compose.onNode(scrollingList).performTouchInput {
            swipeWithVelocity(center, center - Offset(0f, 90f), endVelocity = 300f, durationMillis = 120)
        }
        assertTrue("the header is still open", searchTop() < open)

        card("Adorable").performSemanticsAction(SemanticsActions.OnClick)
        repeat(60) { compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.autoAdvance = true
        detailOf("Adorable").assertIsDisplayed()
        pressBack(scenario)

        assertEquals(open, searchTop())
    }

    private fun searchTop() =
        compose
            .onNode(hasSetTextAction())
            .fetchSemanticsNode()
            .positionInRoot.y

    @Test
    fun thePickersHeaderOpensOnceItsListFits() {
        var count by mutableStateOf(20)
        show {
            PickerOf(count)
        }
        closeHeader(R.string.nth_catastrophe, string(R.string.ordinal_1))

        count = 2

        heading(R.string.nth_catastrophe, string(R.string.ordinal_1)).assertIsDisplayed()
    }

    @Test
    fun thePickersHeaderOpensOverAnEmptyList() {
        var count by mutableStateOf(20)
        show {
            PickerOf(count)
        }
        closeHeader(R.string.nth_catastrophe, string(R.string.ordinal_1))

        count = 0

        heading(R.string.nth_catastrophe, string(R.string.ordinal_1)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h740dp-xhdpi")
    fun theScoreTabsHeaderOpensOnceItsPageFits() {
        var players by mutableStateOf(twelvePlayers)
        show {
            val summary = GameSummary(players, listOf(null, null, null), GameStep.Match, null)
            ScoreHomeContent(summary, emptyList(), 1f, {}, {}, {})
        }
        closeHeader(R.string.score_title)

        players = emptyList()

        heading(R.string.score_title).assertIsDisplayed()
    }

    // Tall enough for the list with no players, and not for a full table.
    @Test
    @Config(qualifiers = "w411dp-h1000dp-xhdpi")
    fun theGamesHeaderOpensOnceItsListFits() {
        var players by mutableStateOf(twelvePlayers.take(6))
        show {
            val match = MatchState(players, listOf(null, null, null), emptyList(), emptyList())
            GameContent(GameStep.Match, {}, {}, null, match, NoActions, NoPilesActions)
        }
        closeHeader(R.string.game_title)

        players = emptyList()

        heading(R.string.game_title).assertIsDisplayed()
    }

    @Test
    fun closedOnItsSideTheScoreTabsHeaderOpensUprightWhereThePageFits() {
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        val scenario = launchPastNotice()
        button(R.string.dock_score).performClick()
        closeHeader(R.string.score_title)

        RuntimeEnvironment.setQualifiers(UPRIGHT)
        scenario.recreate()

        heading(R.string.score_title).assertIsDisplayed()
    }

    private val twelvePlayers =
        List(12) { id ->
            val entry = SamplePlayers[id % SamplePlayers.size]
            entry.copy(player = entry.player.copy(id = id))
        }

    private fun show(content: @Composable () -> Unit) {
        launchPastNotice().onActivity { it.setContent { AtlasTheme(content = content) } }
    }

    private fun closeHeader(
        title: Int,
        vararg args: String,
    ) {
        heading(title, *args).assertIsDisplayed()
        compose.onNode(scrollingList).performTouchInput { swipeUp(startY = centerY) }
        heading(title, *args).assertIsNotDisplayed()
    }

    private fun heading(
        title: Int,
        vararg args: String,
    ): SemanticsNodeInteraction = compose.onNode(isHeading() and hasText(context.getString(title, *args)))
}

@Composable
private fun PickerOf(count: Int) {
    val filter = CompendiumFilter(CardKind.Catastrophe)
    val cards =
        List(count) { CompendiumEntry.Single(Catastrophe("$it", "classic", "", "Catastrophe $it", emptyList(), 0)) }
    CatastrophePicker(
        0,
        CardBrowsing(filter, SearchResults(filter, cards.toGridCells(emptySet())), {}, {}),
        emptyList(),
        emptyList(),
        {},
        {},
    )
}
