package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.scoring.PlayerTable
import dev.nycocado.atlas.scoring.SixPlayers
import dev.nycocado.atlas.ui.component.NameText
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Text at the sizes Android's setting gives, in windows that leave little room for it.
@HiltAndroidTest
class LargeTextTest : AtlasBehaviorTest() {
    private val appName get() = string(R.string.app_name)

    private fun title(matcher: SemanticsMatcher) = compose.onNode(isHeading() and matcher)

    private fun launchAtScale(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        launchPastNotice()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun theAppsNameGivesWayToTheSearchAndTheLogoSaysIt() {
        showBars(NavigationBarSide.Right)
        launchAtScale(1.5f)

        assertTrue(compose.onNode(hasSetTextAction()).getBoundsInRoot().width >= 200.dp)
        title(hasText(appName)).assertIsNotDisplayed()
        title(hasContentDescription(appName)).assertIsDisplayed()
        assertAccessible()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theAppsNameStaysWhereTheSearchHasRoom() {
        launchAtScale(1f)

        title(hasText(appName)).assertIsDisplayed()
        title(hasContentDescription(appName)).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theNarrowestPhoneShowsCardsSideBySide() {
        launchAtScale(1f)

        val (first, second) =
            compose
                .onAllNodes(hasClickAction() and described(",", substring = true))
                .fetchSemanticsNodes()
                .map { it.boundsInRoot }
        assertTrue("$second is not beside $first", second.left > first.center.x && second.top < first.center.y)
    }

    @Test
    fun aNameThatBreaksAtItsHyphenIsReadAsItIs() {
        val name = "Hyper-Intelligence"
        var width by mutableStateOf(200.dp)
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    NameText(tagged(name, CardLanguage.English), AtlasTypography.headline, Modifier.width(width))
                }
            }
        }

        // Of the narrower one, "Intelligence" is wider than the line, and breaks too.
        mapOf(200.dp to 2, 120.dp to 3).forEach { (room, lines) ->
            width = room
            val layouts = mutableListOf<TextLayoutResult>()
            val read = compose.onNodeWithText(name)
            read.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals("at $room", lines, layouts.single().lineCount)
            assertEquals(LocaleList("en"), read.language())
        }
    }

    @Test
    fun theTableGoesStraightFromOneHeightToAnother() {
        val players = mutableStateOf(SixPlayers.take(3))
        launchPastNotice().onActivity {
            it.setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f, 2f)) {
                    AtlasTheme {
                        // The room for the table on a phone 320dp wide.
                        Box(Modifier.width(280.dp).testTag("table")) { PlayerTable(players.value, null, {}, {}) }
                    }
                }
            }
        }
        val table = compose.onNodeWithTag("table")

        fun heights(now: Int): List<Int> {
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            players.value = SixPlayers.take(now)
            val heights =
                (0..30).map {
                    compose.mainClock.advanceTimeByFrame()
                    table.fetchSemanticsNode().size.height
                }
            compose.mainClock.autoAdvance = true
            return heights
        }

        listOf(4, 3).forEach { now ->
            val heights = heights(now)
            val ends = listOf(heights.first(), heights.last()).sorted()
            assertTrue("$heights leaves $ends", heights.all { it in ends[0] - 1..ends[1] + 1 })
        }
    }

    private fun SemanticsNodeInteraction.language() =
        fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .single()
            .spanStyles
            .single()
            .item.localeList
}
