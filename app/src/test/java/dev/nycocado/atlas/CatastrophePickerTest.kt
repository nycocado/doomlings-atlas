package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.compendium.CardBrowsing
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.scoring.CatastrophePicker
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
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

    private fun catastrophe(name: String) = compose.onNode(described(name))

    private fun openThePicker() =
        openScore().also {
            startGame()
            openPicker(1)
        }

    // The picker alone, in a window that can change its width. The names are made up.
    private var width by mutableStateOf(400.dp)
    private var listed by mutableStateOf(0..7)

    private fun slidesOf(
        name: String,
        change: () -> Unit,
    ): List<Offset> {
        launchPastNotice().onActivity {
            it.setContent {
                val cards =
                    listed.map { n ->
                        CompendiumEntry.Single(Catastrophe("$n", "classic", "", "Card $n", emptyList(), 0))
                    }
                AtlasTheme {
                    Box(Modifier.requiredWidth(width)) {
                        CatastrophePicker(
                            0,
                            CardBrowsing(
                                CompendiumFilter(),
                                SearchResults(CompendiumFilter(), cards.toGridCells(emptySet())),
                                {},
                                {},
                            ),
                            listOf(null, null, null),
                            emptyList(),
                            {},
                            {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val before = catastrophe(name).fetchSemanticsNode().positionInRoot
        compose.mainClock.autoAdvance = false
        change()
        // For longer than any motion of the app.
        val places =
            List(40) {
                compose.mainClock.advanceTimeByFrame()
                catastrophe(name).fetchSemanticsNode().positionInRoot
            }
        assertNotEquals(before, places.last())
        return places.filterNot { it == before }.distinct()
    }

    @Test
    fun theCardsSlideWhenWhatIsListedChanges() {
        val places = slidesOf("Card 3") { listed = 1..7 }

        assertTrue("$places", places.size > 5)
    }

    @Test
    fun theCardsTakeTheirPlacesAtOnceWhenOnlyTheWindowChanges() {
        val places = slidesOf("Card 3") { width = 360.dp }

        assertEquals("$places", 1, places.size)
    }

    // Holding a card

    private val sheet get() = button(R.string.close_details)

    @Test
    fun holdingACatastropheShowsItWithoutPickingIt() {
        openThePicker()
        search.performTextInput("Ice Age")

        catastrophe("Ice Age").performTouchInput { longClick() }

        button(string(R.string.choose)).assertIsDisplayed()
        // What is only true of Prepper's choice.
        text(R.string.only_worlds_end_counts).assertDoesNotExist()
        assertAccessible()
        sheet.performClick()
        title.assertIsDisplayed()

        catastrophe("Ice Age").performTouchInput { longClick() }
        button(string(R.string.choose)).performClick()

        title.assertDoesNotExist()
        slot(1).assert(hasText("Ice Age", substring = true))
    }

    @Test
    fun theSheetSwapsAsATapDoesAndSaysWhichIsAlreadyThere() {
        openScore()
        startGame()
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        openPicker(1)

        search.performTextInput("Ice Age")
        catastrophe("Ice Age").performTouchInput { longClick() }
        text(R.string.already_chosen).assertIsDisplayed()
        shown(context.getString(R.string.nth_of_the_game, string(R.string.ordinal_1))).assertIsDisplayed()
        sheet.performClick()

        search.performTextClearance()
        search.performTextInput("Grey Goo")
        val taken = described(context.getString(R.string.catastrophe_taken, "Grey Goo", string(R.string.ordinal_2)))
        compose.onNode(taken).performTouchInput { longClick() }
        button("Swap").performClick()

        slot(1).assert(hasText("Grey Goo", substring = true))
        slot(2).assert(hasText("Ice Age", substring = true))
    }

    private fun showsItWithoutPickingIt(open: SemanticsNodeInteraction.() -> Unit) {
        openThePicker()
        search.performTextInput("Ice Age")

        catastrophe("Ice Age").open()

        button(string(R.string.choose)).assertIsDisplayed()
        sheet.performClick()
        title.assertIsDisplayed()
        button(R.string.back).performClick()
        slot(1).assert(hasText("Ice Age", substring = true).not())
    }

    @Test
    fun itsActionShowsItToo() =
        showsItWithoutPickingIt {
            val action =
                fetchSemanticsNode().config[SemanticsActions.CustomActions].single {
                    it.label == string(R.string.card_details)
                }
            compose.runOnIdle { action.action() }
        }

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun holdingEnterShowsItToo() {
        // With a finger on the screen nothing takes the focus.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        showsItWithoutPickingIt {
            requestFocus()
            performKeyInput { keyDown(Key.Enter) }
            compose.mainClock.advanceTimeBy(1_000)
            sheet.letGoOfEnter()
        }
    }

    // The picker leaves at the first tap, and the second falls on the step.
    private fun aDoubleTapOnlyPicksIt(apart: Long) {
        openThePicker()
        // Where the button that builds the piles is.
        button(R.string.back).performClick()
        val button = button(string(R.string.build_piles)).fetchSemanticsNode().boundsInRoot
        openPicker(1)
        val card =
            compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().first {
                val place = it.boundsInRoot.intersect(button)
                !place.isEmpty && place.height > 20 && it.config.getOrNull(SemanticsProperties.Text) != null
            }
        val at = card.boundsInRoot.intersect(button).center

        tapTwiceAt(at, apart)

        slot(1).assert(hasText(card.config[SemanticsProperties.Text].single().text, substring = true))
    }

    @Test
    fun aDoubleTapOnACatastropheOnlyPicksIt() = aDoubleTapOnlyPicksIt(apart = 60)

    @Test
    fun aSlowOneToo() = aDoubleTapOnlyPicksIt(apart = 260)

    // Without animations the sheet is gone in a frame.
    @Test
    fun aDoubleTapInItsSheetOnlyPicksIt() {
        openThePicker()
        search.performTextInput("Ice Age")
        animations.scaleFactor = 0f
        catastrophe("Ice Age").performTouchInput { longClick() }

        button(string(R.string.choose)).tapTwiceInASheet()

        slot(1).assert(hasText("Ice Age", substring = true))
    }

    // On the darkened area, over a catastrophe.
    @Test
    fun aDoubleTapOutsideItsSheetOnlyClosesIt() {
        openThePicker()
        val cards = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
        val places = cards.fetchSemanticsNodes().map { it.boundsInRoot }
        animations.scaleFactor = 0f
        cards.onFirst().performTouchInput { longClick() }
        val above = button(R.string.close_details).fetchSemanticsNode().boundsInRoot.top - 60
        val at = places.map { Offset(it.center.x, above) }.first { spot -> places.any { spot in it } }

        // Long after the finger that held the card, which was there too.
        compose.mainClock.advanceTimeBy(1_000)
        tapTwiceOverASheet(at)

        title.assertIsDisplayed()
    }

    @Test
    fun itsSheetComesBackAfterAndroidClosesTheApp() {
        val scenario = openThePicker()
        search.performTextInput("Ice Age")
        catastrophe("Ice Age").performTouchInput { longClick() }

        killAndRestore(scenario)

        button(string(R.string.choose)).assertExists()
    }

    @Test
    fun aCardHeldAsThePickerLeavesOpensNoSheet() {
        openThePicker()
        search.performTextInput("Ice Age")
        val card = catastrophe("Ice Age").fetchSemanticsNode().boundsInRoot.center
        val back = button(R.string.back).fetchSemanticsNode().boundsInRoot.center
        val root = compose.onAllNodes(isRoot()).onFirst()
        compose.mainClock.autoAdvance = false
        root.performTouchInput { down(0, card) }
        compose.mainClock.advanceTimeBy(300)

        root.performTouchInput {
            down(1, back)
            advanceEventTime(30)
            up(1)
        }

        repeat(20) {
            compose.mainClock.advanceTimeBy(32)
            button(string(R.string.choose)).assertDoesNotExist()
        }
        compose.mainClock.autoAdvance = true
    }

    // A control by what it says, whether shown or only spoken.
    private fun button(says: String) =
        compose.onNode(hasClickAction() and (hasText(says) or hasContentDescription(says)))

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
        scrollToEnd(described("The Four Horsemen"))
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
        scrollToEnd(described("The Four Horsemen"))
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
        scrollToEnd(described("The Four Horsemen"))
        assertClearOfBars()
    }

    @Test
    fun itSaysNothingWasFoundClearOfABarAtTheLeft() {
        openOnItsSide(NavigationBarSide.Left)
        search.performTextInput("Adorable")

        text(R.string.no_results_catastrophes).assertIsDisplayed()
        assertClearOfBars()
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
                .onAllNodes(isCard)
                .fetchSemanticsNodes()
        val top = cards.minOf { it.boundsInRoot.top }
        return cards.count { it.boundsInRoot.top < top + it.size.height / 2 }
    }

    private val isCard =
        SemanticsMatcher("is a catastrophe") { it.description in names }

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
