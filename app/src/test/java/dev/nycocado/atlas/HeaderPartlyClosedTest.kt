package dev.nycocado.atlas

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// A mouse wheel leaves the header wherever it stops, unlike a finger, after which it goes to one of its ends.
@HiltAndroidTest
class HeaderPartlyClosedTest : AtlasBehaviorTest() {
    private fun searchTop() =
        compose
            .onNode(hasSetTextAction())
            .fetchSemanticsNode()
            .boundsInRoot.top

    @OptIn(ExperimentalTestApi::class)
    private fun wheel(by: Float) {
        compose.onNode(scrollingList).performMouseInput {
            moveTo(center)
            scroll(by)
        }
        compose.waitForIdle()
    }

    @Test
    fun itIsStillSoAsACardClosesAndAsTheScreenIsMadeAgain() {
        for (by in listOf(0.3f, 0.6f, 1f)) {
            val scenario = launchPastNotice()
            compose.waitForIdle()
            val open = searchTop()
            wheel(by)
            val left = searchTop()
            assertTrue("$left", left < open)

            card("Adorable").performClick()
            compose.waitForIdle()
            pressBack(scenario)
            assertEquals("$by, a card closed", left, searchTop())

            scenario.recreate()
            compose.waitForIdle()
            assertEquals("$by, made again", left, searchTop())
            scenario.close()
        }
    }
}
