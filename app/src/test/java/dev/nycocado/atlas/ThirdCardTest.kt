package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Test
import org.robolectric.annotation.Config

// A phone on its side: wide enough for a card beside the list, and too short for a whole card. Age of Dracula cites
// Vampirism (assets/doomlings/classic/cards.json).
@HiltAndroidTest
@Config(qualifiers = "w891dp-h411dp-land-xhdpi")
class ThirdCardTest : AtlasBehaviorTest() {
    @Test
    fun aCardOpenedInTheListAfterACitedOneStartsAtItsTop() {
        launchPastNotice()
        followTheNameCitedDownTheCard()

        openInTheList("Age of Peace")

        detailOf("Age of Peace").assertExists()
        button(R.string.back).assertIsDisplayed()
    }

    @Test
    fun theCiterOpenedAgainInTheListStartsAtItsTop() {
        launchPastNotice()
        followTheNameCitedDownTheCard()

        openInTheList("Age of Dracula")

        detailOf("Age of Dracula").assertExists()
        button(R.string.back).assertIsDisplayed()
    }

    @Test
    fun theCiterOpenedAgainAfterAThirdCardStartsAtItsTop() {
        launchPastNotice()
        followTheNameCitedDownTheCard()
        openInTheList("Age of Peace")

        openInTheList("Age of Dracula")

        detailOf("Age of Dracula").assertExists()
        button(R.string.back).assertIsDisplayed()
    }

    private fun followTheNameCitedDownTheCard() {
        text(R.string.kind_ages).performClick()
        openInTheList("Age of Dracula")
        button(R.string.back).assertIsDisplayed()
        text(R.string.unofficial_notice).performScrollTo()
        button(R.string.back).assertIsNotDisplayed()
        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()
        detailOf("Vampirism").assertExists()
    }

    private fun openInTheList(name: String) {
        val list = compose.onNode(hasScrollToNodeAction() and scrollingList)
        list.performScrollToNode(hasContentDescription(name))
        compose.onNode(hasContentDescription(name)).performClick()
    }
}
