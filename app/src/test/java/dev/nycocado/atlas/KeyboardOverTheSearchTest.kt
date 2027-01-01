package dev.nycocado.atlas

import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

// Android draws the keyboard over the app, which has to keep what is typed clear of it: on a phone on its side it takes two
// thirds of the window.
@HiltAndroidTest
class KeyboardOverTheSearchTest : WideScoreTest() {
    private val field get() = compose.onNode(hasSetTextAction())

    // Gboard's, on the emulator of a Pixel.
    private val onItsSide = 268.dp

    private val view: View
        get() =
            (
                compose
                    .onAllNodes(isRoot())
                    .onFirst()
                    .fetchSemanticsNode()
                    .root as ViewRootForTest
            ).view

    // Robolectric has none: only what Android says it covers.
    private fun showKeyboard(
        height: Dp,
        barBelow: Dp = 0.dp,
    ) {
        val covers = with(compose.density) { height.roundToPx() }
        val insets =
            WindowInsetsCompat
                .Builder(checkNotNull(ViewCompat.getRootWindowInsets(view)))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, covers))
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, with(compose.density) { barBelow.roundToPx() }),
                ).setVisible(WindowInsetsCompat.Type.ime(), covers > 0)
                .build()
        ViewCompat.dispatchApplyWindowInsets(view, insets)
        compose.waitForIdle()
    }

    private fun fieldsPlace() = field.fetchSemanticsNode().boundsInRoot

    private fun isInSight() = fieldsPlace().bottom <= view.height - with(compose.density) { onItsSide.toPx() }

    // Many cards, few, which fit without the header closing, one and none.
    private fun staysInSight(
        title: String,
        few: String,
        one: String,
    ) {
        shown(title).assertIsDisplayed()
        assertTrue("under the keyboard with the header open", !isInSight())

        field.performClick()
        showKeyboard(onItsSide)

        assertTrue("nothing typed", isInSight())
        listOf(few, one, "zzzz").forEach {
            field.performTextReplacement(it)
            compose.waitForIdle()
            assertTrue(it, isInSight())
        }
        field.performTextClearance()
        compose.waitForIdle()
        assertTrue("cleared", isInSight())

        showKeyboard(0.dp)
        shown(title).assertIsDisplayed()
    }

    private fun openTheTraits(window: String) =
        openGame(window, players = 2).also {
            button(R.string.step_piles).performClick()
            button(R.string.add_traits).performScrollTo().performClick()
            compose.waitForIdle()
        }

    @Test
    fun inTheTraitPickerWhatIsTypedStaysInSight() {
        openTheTraits(sideways)

        staysInSight(string(R.string.add_traits), few = "Kidney", one = "Antlers")
    }

    @Test
    fun soItDoesInTheCatastrophePicker() {
        openGame(sideways, players = 2)
        slot(1).performScrollTo().performClick()

        staysInSight(
            context.getString(R.string.nth_catastrophe, string(R.string.ordinal_1)),
            few = "Ice",
            one = "Ice Age",
        )
    }

    // Half of a screen. Beside a rail the header is one row, the search in it.
    @Test
    fun soItDoesInACompendiumWithoutARail() {
        RuntimeEnvironment.setQualifiers("w500dp-h360dp-land-xhdpi")
        launchPastNotice()

        staysInSight(string(R.string.app_name), few = "Kidney", one = "Antlers")
    }

    @Test
    fun theHeaderIsAsThePlayersScrollLeavesIt() {
        openTheTraits(sideways)
        field.performClick()
        showKeyboard(onItsSide)

        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 600f) }
        showKeyboard(0.dp)

        text(R.string.add_traits).assertIsNotDisplayed()
    }

    // As in a window that changes, whose bars come to their size over some frames.
    @Test
    fun theHeaderStaysClosedUnderTheKeyboardAsAndroidsBarsChange() {
        openTheTraits(sideways)
        field.performClick()
        showKeyboard(onItsSide)
        assertTrue(isInSight())

        showKeyboard(onItsSide, barBelow = 24.dp)

        assertTrue(isInSight())
        showKeyboard(0.dp)
        text(R.string.add_traits).assertIsDisplayed()
    }

    // The keyboard is gone from the activity made again, so nothing holds the header there.
    @Test
    fun theHeaderComesBackWholeFromARotation() {
        val scenario = openTheTraits(sideways)
        field.performClick()
        showKeyboard(onItsSide)
        text(R.string.add_traits).assertIsNotDisplayed()

        scenario.recreate()
        compose.waitForIdle()

        text(R.string.add_traits).assertIsDisplayed()
    }

    @Test
    fun aKeyboardClearOfTheSearchMovesNothing() {
        openTheTraits("w411dp-h891dp-xhdpi")
        val before = fieldsPlace()

        field.performClick()
        showKeyboard(320.dp)
        assertEquals(before, fieldsPlace())

        field.performTextInput("Antlers")
        compose.waitForIdle()
        assertEquals(before, fieldsPlace())
    }
}
