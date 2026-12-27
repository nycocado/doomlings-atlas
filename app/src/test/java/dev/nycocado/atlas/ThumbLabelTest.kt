package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.compendium.CardColumns
import dev.nycocado.atlas.compendium.CardMargin
import dev.nycocado.atlas.compendium.CellGapAcross
import dev.nycocado.atlas.compendium.GridSidePadding
import dev.nycocado.atlas.ui.component.ThumbLabel
import dev.nycocado.atlas.ui.component.tagged
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Where a card of the grid has its name: beside the glyphs of its colors, or below them.
@HiltAndroidTest
class ThumbLabelTest : AtlasBehaviorTest() {
    private var window by mutableStateOf(411.dp)
    private var name by mutableStateOf(SHORT)
    private var colors by mutableStateOf(listOf<CardColor?>(CardColor.Red))
    private var cards by mutableStateOf(1)

    private fun launchAtScale(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    LazyVerticalGrid(
                        CardColumns,
                        Modifier.requiredWidth(window),
                        contentPadding = PaddingValues(horizontal = GridSidePadding),
                        horizontalArrangement = Arrangement.spacedBy(CellGapAcross),
                    ) {
                        items(cards) {
                            ThumbLabel(
                                tagged(name, CardLanguage.English),
                                colors,
                                Modifier.padding(CardMargin).testTag("label"),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun isBelow(
        shown: String,
        of: List<CardColor?>,
    ): Boolean {
        name = shown
        colors = of
        val label = compose.onNodeWithTag("label").getBoundsInRoot()
        val text = compose.onNodeWithText(shown).getBoundsInRoot()
        val below = text.left - label.left < 1.dp
        val beside = (GlyphAndGap * of.size).value
        if (!below) assertEquals("$shown in $window", beside, (text.left - label.left).value, 0.5f)
        if (below) assertTrue("$shown in $window", text.top - label.top >= 15.5.dp)
        return below
    }

    private fun layoutOf(shown: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(shown).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private fun assertNamesBelowIn(windows: List<Dp> = emptyList()) =
        listOf(320.dp, 360.dp, 393.dp, 411.dp).forEach {
            window = it
            val below = Names.flatMap { name -> FewColors.map { colors -> isBelow(name, colors) } }.distinct()
            assertEquals("names below their glyphs in $it", listOf(it in windows), below)
        }

    @Test
    fun atTheUsualSizeEveryNameIsBesideItsGlyphs() {
        launchAtScale(1f)

        assertNamesBelowIn()
        assertEquals(listOf(false), Names.map { isBelow(it, CardColor.entries) }.distinct())
    }

    @Test
    fun aLittleLargerEveryNameIsBesideItsGlyphs() {
        launchAtScale(1.3f)

        assertNamesBelowIn()
    }

    @Test
    fun atHalfAsLargeAgainTheNarrowestPhoneHasEveryNameBelow() {
        launchAtScale(1.5f)

        assertNamesBelowIn(listOf(320.dp))
    }

    @Test
    fun atAlmostTheLargestASmallPhoneHasEveryNameBelow() {
        launchAtScale(1.8f)

        assertNamesBelowIn(listOf(320.dp, 360.dp))
    }

    @Test
    fun atTheLargestANarrowPhoneHasEveryNameBelow() {
        launchAtScale(2f)

        assertNamesBelowIn(listOf(320.dp, 360.dp, 393.dp))
        window = 360.dp
        assertEquals(listOf(true), Names.map { isBelow(it, CardColor.entries) }.distinct())
    }

    // Widths a pixel or two from the limit, that don't divide into whole columns.
    @Test
    @Config(qualifiers = "w700dp-h900dp-xhdpi")
    fun aRowHasAllItsNamesInTheSamePlace() {
        cards = 8
        mapOf(1.5f to listOf(348, 512), 1.8f to listOf(380, 560), 2f to listOf(401, 592)).forEach { (scale, widths) ->
            launchAtScale(scale)
            widths.flatMap { width -> (-4..4).map { (width + it / 2f).dp } }.forEach {
                window = it
                val labels = compose.onAllNodesWithTag("label").fetchSemanticsNodes()
                val names = compose.onAllNodesWithText(SHORT).fetchSemanticsNodes()
                val besides = labels.zip(names) { label, name -> name.positionInRoot.x - label.positionInRoot.x }
                assertEquals(cards, besides.size)
                assertEquals("$it at $scale: $besides", 1, besides.distinct().size)
            }
            closeScreens()
        }
    }

    @Test
    fun whereNamesAreBesideTheirGlyphsOnlyThatOfFourColorsGoesBelow() {
        launchAtScale(2f)

        assertEquals(false, isBelow(SHORT, CardColor.entries))
        assertEquals(true, isBelow("Amatoxins", CardColor.entries))
    }

    @Test
    fun belowItsGlyphsANameIsLargeAndItsWordsWhole() {
        launchAtScale(2f)
        window = 360.dp

        mapOf("Hyper-Intelligence" to 2, "Hyper-Myelination" to 2, SHORT to 1).forEach { (name, lines) ->
            isBelow(name, FewColors.first())
            val layout = layoutOf(name)
            assertEquals(name, lines, layout.lineCount)
            assertEquals(name, AtlasTypography.titleMd.fontSize, layout.layoutInput.style.fontSize)
        }
    }

    @Test
    fun aWordWiderThanTheThumbnailBreaksLarge() {
        launchAtScale(2f)
        window = 320.dp

        isBelow("Hyper-Intelligence", FewColors.first())
        val layout = layoutOf("Hyper-Intelligence")
        assertEquals(3, layout.lineCount)
        assertEquals(AtlasTypography.titleMd.fontSize, layout.layoutInput.style.fontSize)
    }

    private companion object {
        const val SHORT = "Wild"
        val GlyphAndGap = 22.dp
        val Names = listOf(SHORT, "Hyper-Intelligence", "Electroreception", "Random Fertilization")
        val FewColors = listOf(listOf(CardColor.Red), listOf(null), listOf(CardColor.Purple, CardColor.Red))
    }
}
