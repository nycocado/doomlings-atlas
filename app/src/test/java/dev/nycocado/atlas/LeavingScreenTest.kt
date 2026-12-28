package dev.nycocado.atlas

import androidx.activity.BackEventCompat
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Test

// While one screen gives way to another both are there, and only the one the player is going to may act. Card names come
// from assets/doomlings/classic/cards.json.
@HiltAndroidTest
class LeavingScreenTest : ScoreBehaviorTest() {
    private val vampirism get() = compose.onNode(hasText("Vampirism", substring = true))

    private val newGame get() = button(R.string.new_game)

    // Two docks are there while a tab changes: the first is the one of the screen under the other.
    private fun dock(
        @StringRes tab: Int,
    ) = compose.onAllNodes(hasContentDescription(string(tab))).onFirst()

    private fun openAgeOfDracula() {
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).performClick()
    }

    // Lets the first act and its screen start to change, then the second one finds what is leaving.
    private fun quickly(
        first: () -> Unit,
        second: () -> Unit,
    ) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        first()
        // By frame: advanced in one go, the clock would leave the new screen to be composed only after the second.
        repeat(4) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        second()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    // As TalkBack and a keyboard press it, which reach a control another screen covers.
    private fun SemanticsNodeInteraction.press() = performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun aCitedNameTappedTwiceNeedsOneBack() {
        val scenario = launchPastNotice()
        openAgeOfDracula()

        quickly({ vampirism.performFirstLinkClick() }) {
            compose.onNode(hasText("is in your trait pile", substring = true)).performFirstLinkClick()
        }

        detailOf("Vampirism").assertIsDisplayed()
        pressBack(scenario)
        detailOf("Age of Dracula").assertIsDisplayed()
    }

    @Test
    fun twoSlotsTappedQuicklyOpenOnePickerAndPickingReturnsToTheGame() {
        openScore()
        startGame()

        quickly({ slot(1).press() }, { slot(2).press() })

        compose.onNode(described("AI Takeover")).performClick()
        text(R.string.game_title).assertIsDisplayed()
        slot(1).assertDescriptionContains("AI Takeover")
    }

    @Test
    fun aCatastropheTappedAfterGoingBackIsNotPicked() {
        openScore()
        startGame()
        openPicker(1)

        quickly({ button(R.string.back).press() }, { compose.onNode(described("AI Takeover")).press() })

        slot(1).assertDescriptionContains(string(R.string.pick_catastrophe))
    }

    @Test
    fun aCardTappedAfterTheSwitchToTheScoreTabOpensNothing() {
        val scenario = launchPastNotice()

        quickly({ button(R.string.dock_score).performClick() }, { card("Adorable").press() })

        compose.onNode(cardPage).assertDoesNotExist()
        newGame.assertIsDisplayed()
        pressBack(scenario)
        card("Adorable").assertIsDisplayed()
    }

    @Test
    fun aGameTappedAfterTheSwitchToTheCardsOpensNothing() {
        openScore()

        quickly({ button(R.string.dock_cards).performClick() }, { newGame.press() })

        text(R.string.game_title).assertDoesNotExist()
        card("Adorable").assertIsDisplayed()
        button(R.string.dock_cards).assertIsSelected()
    }

    // The game slides in from the right, so the dock under it still takes taps.
    @Test
    fun theDockWorksFromATabThatIsLeavingForTheGame() {
        openScore()

        quickly({
            newGame.press()
        }, { dock(R.string.dock_cards).press() })

        text(R.string.game_title).assertDoesNotExist()
        card("Adorable").assertIsDisplayed()
        button(R.string.dock_cards).assertIsSelected()
    }

    @Test
    fun theDockOfTheListWorksWhileTheListLeavesForTheScoreTab() {
        launchPastNotice()
        scrollListTo(cardNamed("Woody Stems"))

        quickly({ button(R.string.dock_score).performClick() }) {
            // The list's dock and the tab's are both there: each one has to bring the cards back.
            dock(R.string.dock_cards).press()
        }

        button(R.string.dock_cards).assertIsSelected()
        card("Woody Stems").assertIsDisplayed()
    }

    @Test
    fun theSetsAskedForByTheLeavingListAreNotThereOnTheWayBack() {
        val scenario = launchPastNotice()
        val sets = compose.onNode(hasClickAction() and hasText(string(R.string.sets_filter)))

        quickly({ button(R.string.dock_score).performClick() }, { sets.press() })

        button(R.string.close_sets).assertDoesNotExist()
        pressBack(scenario)
        card("Adorable").assertIsDisplayed()
        button(R.string.close_sets).assertDoesNotExist()
    }

    @Test
    fun aPlayerAskedForByTheLeavingGameIsNotThereOnTheWayBack() {
        openScore()
        startGame()

        quickly({ slot(1).press() }, { button(R.string.add_player).press() })

        nameField.assertExists()
        button(R.string.back).performClick()
        text(R.string.game_title).assertIsDisplayed()
        nameField.assertDoesNotExist()
    }

    // Both before the sheet of the first is drawn, as quick fingers on a slow phone.
    private fun atOnce(vararg taps: SemanticsNodeInteraction) {
        compose.waitForIdle()
        val clicks = taps.map { it.fetchSemanticsNode().config[SemanticsActions.OnClick].action!! }
        compose.runOnUiThread { clicks.forEach { it() } }
        compose.waitForIdle()
    }

    @Test
    fun ofAPlayerAndASlotTappedQuicklyOnlyThePlayerOpens() {
        openScore()
        startGame()

        atOnce(button(R.string.add_player), slot(1))
        nameField.assertExists()
        button(R.string.add).assertExists()
        text(R.string.search_catastrophe).assertDoesNotExist()
        button(R.string.cancel).performClick()

        quickly({ button(R.string.add_player).press() }, { slot(1).press() })
        button(R.string.add).assertExists()
        text(R.string.search_catastrophe).assertDoesNotExist()
    }

    @Test
    fun aStepTappedRightAfterAPlayerStaysUnderTheSheet() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_orange)

        listOf(R.string.build_piles, R.string.step_piles).forEach { step ->
            atOnce(token("Ana"), button(step))

            nameField.assertTextContains("Ana")
            button(R.string.cancel).performClick()
            text(R.string.who_played).assertExists()
        }
    }

    @Test
    fun ofTwoPlayersTappedQuicklyTheFirstOpens() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_orange)

        atOnce(token("Ana"), token("Bruno"))

        nameField.assertTextContains("Ana")
    }

    @Test
    fun theQuestionAskedForByTheLeavingScoreTabIsNotThereOnTheWayBack() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        button(R.string.back).performClick()

        quickly({ button(R.string.continue_game).press() }, { button(R.string.end_game).press() })

        text(R.string.replace_game_question).assertDoesNotExist()
        button(R.string.back).performClick()
        text(R.string.replace_game_question).assertDoesNotExist()
        token("Ana").assertExists()
    }

    @Test
    fun goingBackByGestureToACardTheDataDoesNotHaveEndsOnTheList() {
        val scenario = launchPastNotice()
        openAgeOfDracula()
        vampirism.performFirstLinkClick()
        cardsLeftOutOfTheData += "classic/ages/age-of-dracula"

        try {
            val restored = killAndRestore(scenario)
            detailOf("Vampirism").assertIsDisplayed()
            restored.runOnUiThread {
                val back = restored.onBackPressedDispatcher
                back.dispatchOnBackStarted(BackEventCompat(0.1f, 0.5f, 0f, BackEventCompat.EDGE_LEFT))
                back.dispatchOnBackProgressed(BackEventCompat(0.3f, 0.5f, 0.3f, BackEventCompat.EDGE_LEFT))
            }
            compose.waitForIdle()
            restored.runOnUiThread { restored.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()

            text(R.string.search_placeholder).assertIsDisplayed()
        } finally {
            cardsLeftOutOfTheData.clear()
        }
    }

    @Test
    fun ofTwoCardsTappedQuicklyTheFirstOpens() {
        val scenario = launchPastNotice()

        quickly({ card("Adorable").press() }, { card("Altruistic").press() })

        detailOf("Adorable").assertIsDisplayed()
        pressBack(scenario)
        card("Altruistic").assertIsDisplayed()
    }

    @Test
    fun theScoreTabTappedAsTheGameSlidesInWins() {
        openScore()

        quickly({ newGame.press() }, { dock(R.string.dock_score).press() })

        text(R.string.game_title).assertDoesNotExist()
        newGame.assertIsDisplayed()
        button(R.string.dock_score).assertIsSelected()
    }

    // On the empty part under a short card, a real tap, which goes to what is drawn there.
    @Test
    fun aTapUnderAShortCardThatOpensReachesNothingBelow() {
        launchPastNotice()
        val dock = button(R.string.dock_score).getBoundsInRoot()
        val inTheList = card("Apex Predator").getBoundsInRoot()

        listOf(dock, inTheList).forEach { below ->
            quickly({ card("Adorable").press() }) {
                compose.onRoot().performTouchInput {
                    click(Offset((below.left + below.width / 2).toPx(), below.bottom.toPx() - 1.dp.toPx()))
                }
            }

            detailOf("Adorable").assertIsDisplayed()
            button(R.string.back).press()
            compose.waitForIdle()
        }
    }

    @Test
    fun theCardsTabTappedAsACardOpensBringsTheListBack() {
        launchPastNotice()
        scrollListTo(cardNamed("Woody Stems"))

        quickly({ card("Woody Stems").press() }, { dock(R.string.dock_cards).press() })

        compose.onNode(cardPage).assertDoesNotExist()
        card("Woody Stems").assertIsDisplayed()
    }

    @Test
    fun theScoreTabTappedAsAboutOpensHasTheListUnderIt() {
        launchPastNotice()

        quickly({ button(R.string.about).press() }, { dock(R.string.dock_score).press() })

        newGame.assertIsDisplayed()
        button(R.string.dock_cards).performClick()
        card("Adorable").assertIsDisplayed()
    }

    private val buildPiles get() = button(R.string.build_piles)

    @Test
    fun aStepTappedAsTheGameLeavesIsNotTheOneToContinue() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)

        quickly({ button(R.string.back).press() }, { buildPiles.press() })

        button(R.string.continue_game).performClick()
        button(R.string.step_match).assertIsSelected()
    }

    @Test
    fun aStepTappedAsThePickerOpensDoesNotChange() {
        openScore()
        startGame()

        quickly({ slot(1).press() }, { button(R.string.step_piles).press() })

        button(R.string.back).performClick()
        button(R.string.step_match).assertIsSelected()
    }

    @Test
    fun thePlayersOfTheStepThatSlidesOutOpenNoSheet() {
        openScore()
        startGame()

        quickly({ buildPiles.press() }, { button(R.string.add_player).press() })

        nameField.assertDoesNotExist()
        button(R.string.step_piles).assertIsSelected()
    }

    @Test
    fun theSlotsOfTheStepThatSlidesOutOpenNoPicker() {
        openScore()
        startGame()

        quickly({ buildPiles.press() }, { slot(1).press() })

        text(R.string.game_title).assertIsDisplayed()
        button(R.string.step_piles).assertIsSelected()
    }

    @Test
    fun theButtonOfTheStepThatSlidesOutDoesNotUndoTheStepTappedAfterIt() {
        openScore()
        startGame()

        quickly({ button(R.string.step_result).press() }, { buildPiles.press() })

        button(R.string.step_result).assertIsSelected()
    }
}
