package dev.nycocado.atlas

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

// From 840dp wide the card opens beside the list. Card names come from assets/doomlings/classic/cards.json.
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
@Config(qualifiers = "w1280dp-h800dp-xhdpi")
class WideWindowTest : AtlasBehaviorTest() {
    @Test
    fun aCardOpensBesideTheListWhichStaysVisible() {
        launchPastNotice()

        card("Adorable").performClick()

        detailOf("Adorable").assertIsDisplayed()
        card("Appealing").assertIsDisplayed()
        text(R.string.search_placeholder).assertIsDisplayed()
        button(R.string.about).assertIsDisplayed()
        text(R.string.unofficial_notice).assertDoesNotExist()
        assertAccessible()
    }

    @Test
    fun anotherCardReplacesTheOpenOneAndOneBackReturnsToTheList() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()

        card("Appealing").performClick()

        detailOf("Appealing").assertIsDisplayed()
        detailOf("Adorable").assertDoesNotExist()
        pressBack(scenario)
        compose.onNode(cardPage).assertDoesNotExist()
        text(R.string.search_placeholder).assertIsDisplayed()
        button(R.string.about).assertIsDisplayed()
    }

    @Test
    fun backClosesTheCardBesideTheList() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        pressBack(scenario)
        // The card's pane fades out.
        compose.waitUntilDoesNotExist(cardPage)

        text(R.string.search_placeholder).assertIsDisplayed()
        button(R.string.about).assertIsDisplayed()
    }

    @Test
    fun aboutOpensFromTheListBesideACardAndBackReturnsToBoth() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        // Down the list, far from the open card.
        val list = compose.onNode(scrollingList and !cardPage)
        list.performScrollToNode(cardNamed("Woody Stems"))
        val before = card("Woody Stems").getBoundsInRoot()

        listOf({ pressBack(scenario) }, { button(R.string.back).performClick() }).forEach { goBack ->
            button(R.string.about).performClick()
            text(R.string.about).assertIsDisplayed()
            compose.onNode(cardPage).assertDoesNotExist()
            assertAccessible()
            goBack()

            detailOf("Adorable").assertIsDisplayed()
            assertEquals(before, card("Woody Stems").assertIsDisplayed().getBoundsInRoot())
            button(R.string.about).assertIsDisplayed()
        }
    }

    @Test
    fun aboutOpenedBesideACardLeavesTheSearchAsItWas() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        searchField.performTextInput("Woody")
        card("Woody Stems").assertIsDisplayed()

        button(R.string.about).performClick()
        pressBack(scenario)

        searchField.assertTextContains("Woody").assertIsNotFocused()
        card("Woody Stems").assertIsDisplayed()
        detailOf("Adorable").assertIsDisplayed()
    }

    @Test
    fun aboutOverACardBesideTheListIsThereAfterAndroidClosesTheApp() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        button(R.string.about).performClick()

        val restored = killAndRestore(scenario)
        text(R.string.about).assertIsDisplayed()
        pressBack { restored.dispatchKeyEvent(it) }

        detailOf("Adorable").assertIsDisplayed()
        card("Appealing").assertIsDisplayed()
    }

    @Test
    fun theScoreTabOpensOverACardBesideTheListAndBackReturnsToBoth() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()

        button(R.string.dock_score).performClick()

        button(R.string.new_game).assertIsDisplayed()
        button(R.string.dock_score).assertIsSelected()
        text(R.string.search_placeholder).assertDoesNotExist()
        detailOf("Adorable").assertDoesNotExist()
        pressBack(scenario)
        detailOf("Adorable").assertIsDisplayed()
        card("Appealing").assertIsDisplayed()

        button(R.string.dock_score).performClick()
        button(R.string.dock_cards).performClick()
        detailOf("Adorable").assertIsDisplayed()
        button(R.string.dock_cards).assertIsSelected()
    }

    @Test
    fun nothingTakesFocusWhenTheAppOpens() {
        launchPastNotice()

        focused.assertCountEquals(0)
    }

    @Test
    fun nothingTakesFocusWhenTheCardBesideTheListCloses() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()

        pressBack(scenario)
        compose.waitUntilDoesNotExist(cardPage)

        focused.assertCountEquals(0)
    }

    @Test
    fun tappingTheSearchFieldFocusesIt() {
        launchPastNotice()

        searchField.performClick()

        searchField.assertIsFocused()
    }

    private val focused get() = compose.onAllNodes(isFocused())

    private val searchField get() = compose.onNode(hasSetTextAction())
}
