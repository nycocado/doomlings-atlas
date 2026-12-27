package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.compendium.CardBrowsing
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.scoring.CatastrophePicker
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Card names come from assets/doomlings/classic/cards.json.
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
class SearchFieldTest : ScoreBehaviorTest() {
    private val field get() = compose.onNode(hasSetTextAction())

    private fun hint(id: Int): SemanticsNodeInteraction = compose.onNodeWithText(string(id), useUnmergedTree = true)

    // The magnifier has no semantics of its own: its middle is 21dp before the hint.
    private fun tapTheMagnifier(hint: Int) {
        val bounds = hint(hint).getUnclippedBoundsInRoot()
        compose.onRoot().performTouchInput {
            click(Offset((bounds.left - 21.dp).toPx(), ((bounds.top + bounds.bottom) / 2).toPx()))
        }
    }

    @Test
    fun aTapOnTheMagnifierStartsTyping() {
        launchPastNotice()

        tapTheMagnifier(R.string.search_placeholder)

        field.assertIsFocused()
    }

    @Test
    fun aTapOnThePickersMagnifierStartsTyping() {
        openScore()
        startGame()
        openPicker(1)

        tapTheMagnifier(R.string.search_catastrophe)

        field.assertIsFocused()
    }

    @Test
    fun theButtonThatClearsTheSearchBringsTheListBackAndKeepsTyping() {
        launchPastNotice()
        button(R.string.clear_search).assertDoesNotExist()
        field.performClick()
        field.performTextInput("Altruistic")
        card("Adorable").assertDoesNotExist()

        button(R.string.clear_search).performClick()

        field.assertTextEquals(string(R.string.search_placeholder), includeEditableText = false)
        card("Adorable").assertIsDisplayed()
        field.assertIsFocused()
        button(R.string.clear_search).assertDoesNotExist()
    }

    @Test
    fun clearingASearchThatIsNotInUseOpensNoKeyboard() {
        launchPastNotice()
        field.performTextInput("Altruistic")
        card("Altruistic").performClick()
        button(R.string.back).performClick()
        field.assertIsNotFocused()

        button(R.string.clear_search).performClick()

        field.assertIsNotFocused()
    }

    // The keyboard goes with the focus, as About starts to show and not once the compendium has faded.
    @Test
    fun openingAboutClosesTheKeyboard() = closesTheKeyboard { button(R.string.about).performClick() }

    @Test
    fun openingTheScoreTabClosesTheKeyboard() = closesTheKeyboard { button(R.string.dock_score).performClick() }

    @Test
    fun goingBackFromThePickerClosesTheKeyboard() =
        closesTheKeyboardOfThePicker { button(R.string.back).performClick() }

    // Ice Age is a catastrophe (assets/doomlings/classic/cards.json).
    @Test
    fun pickingACatastropheClosesTheKeyboard() =
        closesTheKeyboardOfThePicker { compose.onNodeWithContentDescription("Ice Age").performClick() }

    private fun closesTheKeyboardOfThePicker(leave: () -> Unit) {
        openScore()
        startGame()
        openPicker(1)
        field.performClick()
        field.performTextInput("Ice Age")
        field.assertIsFocused()
        compose.mainClock.autoAdvance = false

        leave()
        compose.mainClock.advanceTimeByFrame()

        field.assertIsNotFocused()
        compose.mainClock.autoAdvance = true
    }

    private fun closesTheKeyboard(open: () -> Unit) {
        launchPastNotice()
        field.performClick()
        field.assertIsFocused()
        compose.mainClock.autoAdvance = false

        open()
        compose.mainClock.advanceTimeByFrame()

        field.assertIsNotFocused()
        compose.mainClock.autoAdvance = true
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun touchingTheCardBesideTheListClosesTheKeyboard() =
        closesTheKeyboardBesideACard { detailOf("Adorable").performTouchInput { click() } }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun scrollingTheCardBesideTheListClosesTheKeyboard() =
        closesTheKeyboardBesideACard { detailOf("Adorable").performTouchInput { swipeUp() } }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun scrollingTheCardBesideTheListWithAMouseClosesTheKeyboard() =
        closesTheKeyboardBesideACard {
            detailOf("Adorable").performMouseInput {
                moveTo(center)
                scroll(1f)
            }
        }

    private fun closesTheKeyboardBesideACard(touch: () -> Unit) {
        launchPastNotice()
        card("Adorable").performClick()
        field.performClick()
        field.assertIsFocused()

        touch()

        field.assertIsNotFocused()
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun touchingTheCardKeepsTheFocusOfANameCitedInIt() =
        keepsTheFocusOfACitedName { detailOf("Age of Dracula").performTouchInput { click() } }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun scrollingTheCardWithAMouseKeepsTheFocusOfANameCitedInIt() =
        keepsTheFocusOfACitedName {
            detailOf("Age of Dracula").performMouseInput {
                moveTo(center)
                scroll(1f)
            }
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun scrollingTheCardTakesTheFocusOfTheButtonThatClearsTheSearch() =
        withAPhysicalKeyboard {
            launchPastNotice()
            card("Adorable").performClick()
            field.performTextInput("Adorable")
            val clear = button(R.string.clear_search)
            clear.requestFocus().assertIsFocused()

            text(R.string.unofficial_notice).performMouseInput {
                moveTo(center)
                scroll(1f)
            }

            clear.assertIsNotFocused()
        }

    // Age of Dracula cites Vampirism (assets/doomlings/classic/cards.json).
    private fun keepsTheFocusOfACitedName(touch: () -> Unit) =
        withAPhysicalKeyboard {
            launchPastNotice()
            text(R.string.kind_ages).performClick()
            compose.onNode(hasContentDescription("Age of Dracula")).performClick()
            val cited = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LinkTestMarker))
            cited.requestFocus().assertIsFocused()

            touch()

            cited.assertIsFocused()
        }

    // Links and buttons take the focus only from one.
    private fun withAPhysicalKeyboard(test: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            test()
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun theHintShowsWholeInLargeText() = assertHintsWhole()

    @Test
    @Config(qualifiers = "pt-rBR-w360dp-h640dp-xhdpi")
    fun theHintShowsWholeInLargeTextInPortuguese() = assertHintsWhole()

    @Test
    @Config(qualifiers = "es-rMX-w360dp-h640dp-xhdpi")
    fun theHintShowsWholeInLargeTextInSpanish() = assertHintsWhole()

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h640dp-xhdpi")
    fun theHintShowsWholeInLargeTextOnASmallPhone() = assertHintsWhole()

    private fun assertHintsWhole() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = launchPastNotice()
        assertWhole(R.string.search_placeholder)
        scenario.onActivity {
            it.setContent {
                AtlasTheme {
                    val filter = CompendiumFilter(CardKind.Catastrophe)
                    CatastrophePicker(
                        0,
                        CardBrowsing(filter, SearchResults(filter, emptyList()), {}, {}),
                        emptyList(),
                        emptyList(),
                        {},
                        {},
                    )
                }
            }
        }
        assertWhole(R.string.search_catastrophe)
    }

    private fun assertWhole(id: Int) {
        val layouts = mutableListOf<TextLayoutResult>()
        hint(id).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        val layout = layouts.single()
        assertFalse("cut", layout.isLineEllipsized(0) || layout.hasVisualOverflow)
        assertTrue(layout.lineCount == 1)
    }
}
