package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardLanguage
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
                .onAllNodes(hasClickAction() and hasContentDescription(",", substring = true))
                .fetchSemanticsNodes()
                .map { it.boundsInRoot }
        assertTrue("$second is not beside $first", second.left > first.center.x && second.top < first.center.y)
    }

    @Test
    fun aNameThatBreaksAtItsHyphenIsReadAsItIs() {
        val name = "Hyper-Intelligence"
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    NameText(tagged(name, CardLanguage.English), AtlasTypography.headline, Modifier.width(120.dp))
                }
            }
        }

        val layouts = mutableListOf<TextLayoutResult>()
        val read = compose.onNodeWithText(name)
        read.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(2, layouts.single().lineCount)
        assertEquals(LocaleList("en"), read.language())
    }

    private fun SemanticsNodeInteraction.language() =
        fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .single()
            .spanStyles
            .single()
            .item.localeList
}
