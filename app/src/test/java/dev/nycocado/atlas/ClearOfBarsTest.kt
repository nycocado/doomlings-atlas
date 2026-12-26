package dev.nycocado.atlas

import android.view.View
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

// Every screen, from its start to its end, with Android's three buttons where each kind of window has them.
abstract class ClearOfBarsTest(
    private val bar: NavigationBarSide,
) : ScoreBehaviorTest() {
    private fun open() {
        showBars(bar)
        launchPastNotice()
    }

    @Test
    fun theCompendium() {
        open()

        assertClearOfBars()
        scrollListTo(cardNamed("Woody Stems"))
        assertClearOfBars()
    }

    @Test
    fun aCard() {
        open()
        scrollListTo(cardNamed("Adorable"))
        card("Adorable").performClick()

        assertClearOfBars()
        text(R.string.unofficial_notice).performScrollTo()
        assertClearOfBars()
    }

    @Test
    fun about() {
        open()
        button(R.string.about).performClick()

        assertClearOfBars()
        scrollToEnd(hasText(lastLibrary()))
        assertClearOfBars()
    }

    @Test
    fun theScoreTab() {
        showBars(bar)
        openScore()

        assertClearOfBars()
        button(R.string.new_game).performScrollTo()
        assertClearOfBars()
    }

    @Test
    fun theGame() {
        showBars(bar)
        openScore()
        button(R.string.new_game).performScrollTo()
        startGame()

        assertClearOfBars()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        assertClearOfBars()
        button(R.string.add_player).performSemanticsAction(SemanticsActions.OnClick)
        assertClearOfBars()
    }

    @Test
    fun theCatastrophePicker() {
        showBars(bar)
        openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        openPicker(3)

        assertClearOfBars()
        scrollListTo(hasContentDescription("The Four Horsemen"))
        assertClearOfBars()
    }
}

@HiltAndroidTest
@Config(qualifiers = "w800dp-h360dp-land-xhdpi")
class ClearOfABarAtTheLeftTest : ClearOfBarsTest(NavigationBarSide.Left)

@HiltAndroidTest
@Config(qualifiers = "w800dp-h360dp-land-xhdpi")
class ClearOfABarAtTheRightTest : ClearOfBarsTest(NavigationBarSide.Right)

@HiltAndroidTest
@Config(qualifiers = "w640dp-h360dp-land-xhdpi")
class SmallPhoneClearOfABarAtTheLeftTest : ClearOfBarsTest(NavigationBarSide.Left)

@HiltAndroidTest
@Config(qualifiers = "w640dp-h360dp-land-xhdpi")
class SmallPhoneClearOfABarAtTheRightTest : ClearOfBarsTest(NavigationBarSide.Right)

// The card opens beside the list.
@HiltAndroidTest
@Config(qualifiers = "w1280dp-h800dp-xhdpi")
class WideWindowClearOfTheBarBelowTest : ClearOfBarsTest(NavigationBarSide.Below)

// The camera cutout, which Android's bars don't cover on a phone on its side.
@HiltAndroidTest
@Config(qualifiers = "w800dp-h360dp-land-xhdpi")
class ClearOfTheCutoutTest : ScoreBehaviorTest() {
    @Test
    fun theHeadersTheListAndACardAreClearOfTheCutout() {
        val scenario = launchPastNotice()
        val cutout = with(compose.density) { 60.dp.roundToPx() }
        scenario.onActivity {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(cutout, 0, 0, 0))
                    .build()
            // Of the view above the app's, so that every later pass gets them too.
            val parent = it.findViewById<View>(android.R.id.content)
            ViewCompat.setOnApplyWindowInsetsListener(parent) { _, _ -> insets }
            parent.requestApplyInsets()
        }

        fun SemanticsNodeInteraction.assertClear() =
            fetchSemanticsNode().let { assert(it.boundsInWindow.left >= cutout) { "$it at ${it.boundsInWindow}" } }

        text(R.string.app_name).assertClear()
        button(R.string.dock_cards).assertClear()
        scrollListTo(cardNamed("Adorable"))
        card("Adorable").assertClear()

        card("Adorable").performClick()
        button(R.string.back).assertClear()
        detailOf("Adorable").performScrollTo().assertClear()
    }
}

// Wide enough on its side for the card to open beside the list, where a bar at a side is over only one of the two.
@HiltAndroidTest
@Config(qualifiers = "w900dp-h400dp-land-xhdpi")
class BarBesideOneOfThePanesTest : AtlasBehaviorTest() {
    private fun openACard(bar: NavigationBarSide) {
        showBars(bar)
        launchPastNotice()
        card("Adorable").performClick()
        compose.waitForIdle()
        assertClearOfBars()
    }

    private val search get() = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()

    // Each pane is 450dp. The list keeps 20dp at its sides, and the sheet 12 and then 20 inside.
    @Test
    fun aBarAtTheRightTakesNoRoomFromTheList() {
        openACard(NavigationBarSide.Right)

        assertEquals(20f, search.left.value, 1f)
        assertEquals(430f, search.right.value, 1f)
    }

    @Test
    fun aBarAtTheLeftTakesNoRoomFromTheCard() {
        openACard(NavigationBarSide.Left)

        assertEquals(68f, search.left.value, 1f)
        assertEquals(482f, detailOf("Adorable").getUnclippedBoundsInRoot().left.value, 1f)
    }
}
