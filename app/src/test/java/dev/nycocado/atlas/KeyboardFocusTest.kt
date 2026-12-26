package dev.nycocado.atlas

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The app with a real keyboard, a D-pad or switch access: buttons take the focus only there. Card names and group sizes come
// from assets/doomlings/classic/cards.json.
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
class KeyboardFocusTest : ScoreBehaviorTest() {
    private val search get() = compose.onNode(hasSetTextAction())

    @Before
    fun keyboard() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun focused() =
        compose
            .onAllNodes(isFocused())
            .fetchSemanticsNodes()
            // The notice is a window over the compendium's, each with a focus of its own.
            .last()
            .config
            .let { config ->
                config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            }

    // Everything that takes the focus until the dock does.
    private fun walkToTheDock(key: Key): List<String?> {
        val walked = mutableListOf<String?>()
        while (focused() != string(R.string.dock_cards)) {
            walked += focused()
            assertTrue("never at the dock: $walked", walked.size < 60)
            press(key)
        }
        return walked
    }

    @Test
    fun movingDownReachesTheCardsBelowTheFirstScreenAndTheDock() {
        launchPastNotice()
        text(R.string.kind_catastrophes).performClick()
        text(R.string.kind_catastrophes).requestFocus()

        val walked = walkToTheDock(Key.DirectionDown)

        // The last row of the 15 catastrophes, two to a row, holds one.
        assertTrue("$walked", "The Four Horsemen" in walked)
        assertEquals("$walked", 8, walked.count { it in Catastrophes })
    }

    @Test
    fun tabReachesEveryCardAndThenTheDock() {
        launchPastNotice()
        text(R.string.kind_catastrophes).performClick()
        text(R.string.kind_catastrophes).requestFocus()

        val walked = walkToTheDock(Key.Tab)

        assertEquals(Catastrophes, walked.filter { it in Catastrophes })
    }

    @Test
    fun movingDownThePickerReachesItsLastCard() {
        openScore()
        startGame()
        openPicker(1)
        compose.onNode(hasContentDescription(Catastrophes.first())).requestFocus()

        repeat(7) { press(Key.DirectionDown) }

        assertEquals(Catastrophes.last(), focused())
    }

    // Classic has 6 Kidneys.
    @Test
    fun openingAndClosingACardGroupKeepsTheFocusOnIt() {
        launchPastNotice()
        search.performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).requestFocus().assertIsFocused()

        press(Key.Enter)
        compose.onNode(openGroup("Kidney", 6)).assertIsFocused()

        press(Key.Enter)
        compose.onNode(collapsedStack("Kidney", 6)).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun openingACardBesideTheListKeepsTheFocusOnIt() {
        launchPastNotice()
        card("Adorable").requestFocus()

        press(Key.Enter)

        detailOf("Adorable").assertIsDisplayed()
        card("Adorable").assertIsFocused()
    }

    @Test
    fun theHeaderOpensForItsButtonThatTakesTheFocus() {
        launchPastNotice()
        scrollListTo(cardNamed("Altruistic"))
        compose.onNode(scrollingList).performTouchInput { swipeUp() }
        button(R.string.about).assertIsNotDisplayed()

        button(R.string.about).requestFocus()

        button(R.string.about).assertIsFocused().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h320dp-xhdpi")
    fun theNoticeScrollsWithTheKeyboardWhereItDoesNotFit() {
        RuntimeEnvironment.setFontScale(2f)
        launch()
        val text = compose.onNode(scrollingList and hasAnyDescendant(hasText(string(R.string.unofficial_explanation))))
        val scroll = { text.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange] }
        assertTrue("it fits", scroll().maxValue() > 0f)

        // The text is above the button, and gives the focus back to it once its end shows.
        pressInNotice(Key.DirectionUp)
        assertNotEquals(string(R.string.got_it), focused())
        repeat(40) { if (focused() != string(R.string.got_it)) pressInNotice(Key.DirectionDown) }

        assertEquals(string(R.string.got_it), focused())
        assertEquals(scroll().maxValue(), scroll().value())

        repeat(40) { if (scroll().value() > 0f) pressInNotice(Key.DirectionUp) }
        assertEquals(0f, scroll().value())
    }

    @Test
    fun aNoticeThatFitsHasOnlyItsButtonToFocus() {
        launch()
        compose.waitForIdle()

        repeat(3) {
            pressInNotice(Key.Tab)
            assertEquals(string(R.string.got_it), focused())
        }
    }

    private fun pressInNotice(key: Key) {
        compose
            .onNode(
                isRoot() and hasAnyDescendant(hasText(string(R.string.got_it))),
            ).performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }
}

private val Catastrophes =
    listOf(
        "AI Takeover",
        "Deus Ex Machina",
        "Glacial Meltdown",
        "Grey Goo",
        "Ice Age",
        "Mass Extinction",
        "Mega Tsunami",
        "Nuclear Winter",
        "Overpopulation",
        "Pulse Event",
        "Retrovirus",
        "Solar Flare",
        "Super Volcano",
        "The Big One",
        "The Four Horsemen",
    )
