package dev.nycocado.atlas

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The picker as a card browser of its own. Names from assets/doomlings/classic/cards.json, and their made-up Portuguese
// from TestTranslations: Ice Age is "Era Glacial", Mass Extinction "Extinção em Massa", and the others have none.
@HiltAndroidTest
class CatastrophePickerTest : ScoreBehaviorTest() {
    private val search get() = compose.onNode(hasSetTextAction())
    private val title: SemanticsNodeInteraction
        get() =
            compose.onNode(
                isHeading() and hasText(context.getString(R.string.nth_catastrophe, string(R.string.ordinal_1))),
            )

    private fun catastrophe(name: String) = compose.onNodeWithContentDescription(name)

    private fun openThePicker() =
        openScore().also {
            startGame()
            openPicker(1)
        }

    // Nothing found

    private fun saysThatNothingWasFound(
        message: String,
        why: String,
    ) {
        openThePicker()

        // A trait, so no catastrophe has it.
        search.performTextInput("Adorable")

        val said = compose.onNode(hasText(message) and hasText(why)).assertIsDisplayed()
        // What TalkBack reads out as it appears.
        said.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        // The set's name comes from the scored sets.
        assert(TEST_BASE_SET in why)
    }

    @Test
    fun aSearchThatFindsNothingSaysSoAndWhy() =
        saysThatNothingWasFound(
            "No catastrophe matches your search.",
            "For now, only catastrophes from the Test Base set count.",
        )

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp-xxhdpi")
    fun aSearchThatFindsNothingSaysSoAndWhyInPortuguese() =
        saysThatNothingWasFound(
            "Nenhuma catastrophe corresponde à sua busca.",
            "Por enquanto, só contam as catastrophes da coleção Test Base.",
        )

    @Test
    @Config(qualifiers = "es-rMX-w411dp-h891dp-xxhdpi")
    fun aSearchThatFindsNothingSaysSoAndWhyInSpanish() =
        saysThatNothingWasFound(
            "Ninguna catastrophe coincide con tu búsqueda.",
            "Por ahora, solo cuentan las catastrophes de la colección Test Base.",
        )

    @Test
    fun nothingIsSaidWhileTheCardsLoad() {
        val scenario = openThePicker()
        search.performTextInput("Adorable")
        val nothing = text(R.string.no_results_catastrophes)
        nothing.assertIsDisplayed()

        killAndRestore(scenario) {
            search.assertTextEquals("Adorable")
            nothing.assertDoesNotExist()
        }

        nothing.assertIsDisplayed()
    }

    // The keyboard

    @Test
    fun scrollingClosesTheKeyboardAndReachesTheLastCard() {
        openThePicker()
        search.performClick()
        search.assertIsFocused()

        compose.onNode(scrollingList).performTouchInput { swipeUp() }

        search.assertIsNotFocused()
        scrollToEnd(hasContentDescription("The Four Horsemen"))
        catastrophe("The Four Horsemen").assertIsDisplayed()
    }

    // The order

    private fun SemanticsNodeInteraction.place(): Rect = fetchSemanticsNode().boundsInRoot

    // By the printed names, Glacial Meltdown and Grey Goo come before Ice Age and Mass Extinction.
    @Test
    fun theNamesComeInTheOrderOfTheCardLanguage() {
        useCardLanguage("pt")
        openThePicker()

        val rows =
            listOf("AI Takeover", "Deus Ex Machina", "Era Glacial", "Extinção em Massa", "Glacial Meltdown", "Grey Goo")
                .map { catastrophe(it).place() }
                .chunked(2)
        rows.forEach { (left, right) -> assert(left.right < right.left) }
        rows.zipWithNext { above, below -> assert(above.maxOf { it.bottom } < below.minOf { it.top }) }
    }

    // "Glacial" starts the name of Glacial Meltdown and is the second word of "Era Glacial".
    @Test
    fun aSearchStillPutsItsBestMatchFirst() {
        useCardLanguage("pt")
        openThePicker()

        search.performTextInput("glacial")

        assert(catastrophe("Glacial Meltdown").place().left < catastrophe("Era Glacial").place().left)
    }

    // The place

    @Test
    fun aNewSearchStartsAtTheTopUnderTheOpenHeader() {
        openThePicker()
        compose.onNode(scrollingList).performTouchInput { repeat(3) { swipeUp() } }
        title.assertIsNotDisplayed()

        search.performTextInput("e")

        title.assertIsDisplayed()
        val first = compose.onNode(scrollingList).fetchSemanticsNode()
        assertEquals(0f, first.config[SemanticsProperties.VerticalScrollAxisRange].value(), 0f)
    }

    @Test
    fun theListComesBackToItsPlaceAfterAndroidClosesTheApp() {
        val scenario = openThePicker()
        scrollToEnd(hasContentDescription("The Four Horsemen"))
        val place = catastrophe("The Four Horsemen").place()

        killAndRestore(scenario) { title.assertIsNotDisplayed() }

        assertEquals(place, catastrophe("The Four Horsemen").assertIsDisplayed().place())
        title.assertIsNotDisplayed()
    }

    @Test
    fun eachTimeItOpensWithNothingTypedAndLeavesTheCardsTabAlone() {
        val scenario = launchPastNotice()
        search.performTextInput("Antlers")
        button(R.string.dock_score).performClick()
        startGame()
        openPicker(1)
        search.assertTextEquals(string(R.string.search_catastrophe), includeEditableText = false)
        search.performTextInput("Grey")
        button(R.string.back).performClick()

        openPicker(1)
        search.assertTextEquals(string(R.string.search_catastrophe), includeEditableText = false)
        catastrophe("AI Takeover").assertIsDisplayed()

        button(R.string.back).performClick()
        pressBack(scenario)
        button(R.string.dock_cards).performClick()
        search.assertTextEquals("Antlers")
        search.performTextClearance()
        card("Adorable").assertIsDisplayed()
    }

    // Slides back out over the game, which is where the rotation finds it.
    @Test
    fun aRotationWhileItLeavesDoesNotKeepWhatWasTyped() {
        val scenario = openThePicker()
        search.performTextInput("Grey")
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        button(R.string.back).performClick()
        compose.mainClock.advanceTimeBy(50)
        search.assertExists()
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        scenario.recreate()
        compose.mainClock.autoAdvance = true
        RuntimeEnvironment.setQualifiers(UPRIGHT)
        scenario.recreate()
        openPicker(1)

        search.assertTextEquals(string(R.string.search_catastrophe), includeEditableText = false)
        catastrophe("AI Takeover").assertIsDisplayed()
    }

    @Test
    fun aRotationKeepsWhatWasTypedAndWhatItFound() {
        val scenario = openThePicker()
        search.performTextInput("Grey")
        compose.waitForIdle()

        listOf(SIDEWAYS, UPRIGHT).forEach {
            RuntimeEnvironment.setQualifiers(it)
            scenario.recreate()

            search.assertTextEquals("Grey")
            catastrophe("Grey Goo").assertExists()
            catastrophe("AI Takeover").assertDoesNotExist()
        }
    }

    // The first frames

    @Test
    fun theCardsAreThereFromItsFirstFrame() {
        openScore()
        startGame()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        slot(1).performClick()
        repeat(10) {
            if (compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty()) {
                compose.mainClock.advanceTimeByFrame()
            }
        }

        search.assertExists()
        catastrophe("AI Takeover").assertExists()
    }

    // Android's bars

    private fun openOnItsSide(bar: NavigationBarSide) {
        showBars(bar)
        val scenario = openThePicker()
        compose.waitForIdle()
        RuntimeEnvironment.setQualifiers(SIDEWAYS)
        scenario.recreate()
    }

    @Test
    fun itIsClearOfABarAtTheRight() {
        openOnItsSide(NavigationBarSide.Right)

        assertClearOfBars()
        scrollToEnd(hasContentDescription("The Four Horsemen"))
        assertClearOfBars()
    }

    // The header's back button isn't clear of a bar at this side yet, so only the list is checked.
    @Test
    fun itsListIsClearOfABarAtTheLeft() {
        openOnItsSide(NavigationBarSide.Left)

        val bar = with(compose.density) { 48.dp.toPx() }
        listOf("AI Takeover", "Deus Ex Machina").forEach { assert(catastrophe(it).place().left >= bar) }
        search.performTextInput("Adorable")
        assert(text(R.string.no_results_catastrophes).assertIsDisplayed().place().left >= bar)
    }
}

private const val UPRIGHT = "w411dp-h891dp-port-xxhdpi"
private const val SIDEWAYS = "w800dp-h360dp-land-xhdpi"

// As many columns as the cards tab has in the same room.
@HiltAndroidTest
class CatastrophePickerWideWindowTest : ScoreBehaviorTest() {
    // Opened upright, then turned: the slots are a scroll away on a window this low.
    private fun cardsInTheFirstRow(window: String): Int {
        val scenario = openScore()
        startGame()
        openPicker(1)
        compose.waitForIdle()
        RuntimeEnvironment.setQualifiers(window)
        scenario.recreate()
        val cards =
            compose
                .onAllNodes(hasContentDescription("", substring = true) and isCard)
                .fetchSemanticsNodes()
        val top = cards.minOf { it.boundsInRoot.top }
        return cards.count { it.boundsInRoot.top < top + it.size.height / 2 }
    }

    private val isCard =
        SemanticsMatcher("is a catastrophe") { node ->
            node.config
                .getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
                .any { it in names }
        }

    // From assets/doomlings/classic/cards.json, by name.
    private val names =
        listOf(
            "AI Takeover",
            "Deus Ex Machina",
            "Glacial Meltdown",
            "Grey Goo",
            "Ice Age",
            "Mass Extinction",
            "Mega Tsunami",
            "Nuclear Winter",
        )

    @Test
    fun aTabletShowsSixColumns() = assertEquals(6, cardsInTheFirstRow("w1280dp-h800dp-land-xhdpi"))

    @Test
    fun aPhoneOnItsSideShowsFive() = assertEquals(5, cardsInTheFirstRow(SIDEWAYS))

    @Test
    fun aPhoneShowsTwo() = assertEquals(2, cardsInTheFirstRow(UPRIGHT))
}
