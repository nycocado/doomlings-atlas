package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollToNode
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Test
import org.robolectric.annotation.Config

// In a window too short for a whole card. Age of Dracula cites Vampirism (assets/doomlings/classic/cards.json).
@HiltAndroidTest
@Config(qualifiers = "w360dp-h560dp-xhdpi")
class ThirdCardTest : AtlasBehaviorTest() {
    @Test
    fun aCardOpenedInTheListAfterACitedOneStartsAtItsTop() {
        val scenario = launchPastNotice()
        followTheNameCitedDownTheCard()
        repeat(2) { pressBack(scenario) }

        openInTheList("Age of Peace")

        detailOf("Age of Peace").assertExists()
        button(R.string.back).assertIsDisplayed()
    }

    @Test
    fun theCiterOpenedAgainInTheListStartsAtItsTop() {
        val scenario = launchPastNotice()
        followTheNameCitedDownTheCard()
        repeat(2) { pressBack(scenario) }

        openInTheList("Age of Dracula")

        detailOf("Age of Dracula").assertExists()
        button(R.string.back).assertIsDisplayed()
    }

    @Test
    fun theCiterOpenedAgainAfterAThirdCardStartsAtItsTop() {
        val scenario = launchPastNotice()
        followTheNameCitedDownTheCard()
        repeat(2) { pressBack(scenario) }
        openInTheList("Age of Peace")
        pressBack(scenario)

        openInTheList("Age of Dracula")

        detailOf("Age of Dracula").assertExists()
        button(R.string.back).assertIsDisplayed()
    }

    private fun followTheNameCitedDownTheCard() {
        text(R.string.kind_ages).performClick()
        openInTheList("Age of Dracula")
        button(R.string.back).assertIsDisplayed()
        scrollCardToItsEnd()
        button(R.string.back).assertIsNotDisplayed()
        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()
        detailOf("Vampirism").assertExists()
    }

    private fun openInTheList(name: String) {
        val list = compose.onNode(hasScrollToNodeAction() and scrollingList)
        list.performScrollToNode(described(name))
        compose.onNode(described(name)).performClick()
    }
}
