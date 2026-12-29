package dev.nycocado.atlas

import android.view.KeyEvent
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

// Back with a text field in use: the keyboard's first, then the sheet's or the screen's.
@HiltAndroidTest
class SheetKeyboardTest : ScoreBehaviorTest() {
    private val field get() = compose.onNode(hasSetTextAction())

    // Robolectric has no keyboard, so this is all it does here: as Android's own does from Android 13 on, it asks for back as it
    // shows, at the priority the sheet asks at too, where the last to ask gets it.
    private var closed = 0
    private val keyboard = OnBackInvokedCallback { closed++ }

    private val dispatcher: OnBackInvokedDispatcher
        get() =
            ShadowDialog
                .getLatestDialog()
                .window!!
                .decorView
                .findOnBackInvokedDispatcher()!!

    // Whoever Android would give back to. The method is hidden.
    private val first: OnBackInvokedCallback
        get() = ReflectionHelpers.callInstanceMethod(dispatcher, "getTopCallback")

    private fun back() {
        compose.waitForIdle()
        first.onBackInvoked()
        compose.waitForIdle()
    }

    // The manifest asks for it, but Robolectric doesn't read that, and then nothing gets back this way. The method is hidden.
    private fun ActivityScenario<MainActivity>.givesBackAsAndroid13() =
        onActivity {
            ReflectionHelpers.callInstanceMethod<Unit>(
                it.applicationInfo,
                "setEnableOnBackInvokedCallback",
                ClassParameter.from(Boolean::class.javaPrimitiveType, true),
            )
        }

    private fun touchMode() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    // The earliest a keyboard can show, long before the sheet is half open and Material asks for back.
    private fun showKeyboardAsItOpens(
        open: SemanticsNodeInteraction,
        ready: SemanticsMatcher,
    ) {
        startOpening(open, ready)
        // Too early to close anything.
        back()
        compose.onNode(ready).assertExists()
        dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, keyboard)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    // With the clock held once it is ready.
    private fun startOpening(
        open: SemanticsNodeInteraction,
        ready: SemanticsMatcher,
    ) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        open.performClick()
        var frames = 0
        while (compose.onAllNodes(ready).fetchSemanticsNodes().isEmpty() && frames++ < 60) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.onNode(ready).assertExists()
    }

    private fun assertTheKeyboardClosesFirst(ready: SemanticsMatcher) {
        back()
        assertEquals("backs the keyboard got", 1, closed)
        compose.onNode(ready).assertExists()

        dispatcher.unregisterOnBackInvokedCallback(keyboard)
        back()
        compose.onNode(ready).assertDoesNotExist()
    }

    @Test
    @Config(sdk = [33, 36])
    fun theKeyboardThatShowsAsTheSheetOpensClosesFirst() {
        openScore().givesBackAsAndroid13()
        button(R.string.new_game).performClick()

        showKeyboardAsItOpens(button(R.string.add_player).performScrollTo(), hasSetTextAction() and isFocused())
        field.performTextInput("Ana")

        assertTheKeyboardClosesFirst(hasSetTextAction() and hasText("Ana"))
    }

    // Material asks for back again as the app returns.
    @Test
    fun theKeyboardStillClosesFirstOnceTheAppIsBack() {
        val scenario = openScore()
        scenario.givesBackAsAndroid13()
        button(R.string.new_game).performClick()
        button(R.string.add_player).performScrollTo().performClick()
        field.performTextInput("Ana")
        dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, keyboard)

        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)

        assertTheKeyboardClosesFirst(hasSetTextAction() and hasText("Ana"))
    }

    // It has no field, but opens over the search, whose keyboard may still be there.
    @Test
    fun theKeyboardClosesBeforeTheSheetOfSets() {
        launchPastNotice().givesBackAsAndroid13()
        field.performClick()
        val sets = hasContentDescription(string(R.string.close_sets))
        showKeyboardAsItOpens(text(R.string.sets_filter), sets)

        assertTheKeyboardClosesFirst(sets)
    }

    @Test
    fun aGestureFromBeforeHalfWayUpClosesNothing() {
        launchPastNotice().givesBackAsAndroid13()
        val sets = hasContentDescription(string(R.string.close_sets))
        startOpening(text(R.string.sets_filter), sets)
        val gesture = first as OnBackAnimationCallback
        gesture.onBackStarted(BackEvent(0f, 0f, 0f, BackEvent.EDGE_LEFT))
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        gesture.onBackInvoked()
        compose.waitForIdle()
        compose.onNode(sets).assertExists()

        back()
        compose.onNode(sets).assertDoesNotExist()
    }

    // Before Android 13 the keyboard takes the key itself, and the app only sees the ones after.
    @Test
    @Config(sdk = [26, 28])
    fun onceTheKeyboardIsClosedOneBackClosesTheSheet() {
        touchMode()
        openScore()
        button(R.string.new_game).performClick()
        button(R.string.add_player).performScrollTo().performClick()
        field.assertIsFocused()
        field.performTextReplacement("Ana")

        pressBack { ShadowDialog.getLatestDialog().dispatchKeyEvent(it) }

        field.assertDoesNotExist()
    }

    @Test
    @Config(sdk = [26, 28])
    fun onceTheKeyboardIsClosedOneBackLeavesTheCompendium() {
        touchMode()
        val scenario = launchPastNotice()
        field.performClick()
        field.assertIsFocused()

        pressBack(scenario)

        scenario.onActivity { assertTrue(it.isFinishing) }
    }

    @Test
    @Config(sdk = [26, 28])
    fun onceTheKeyboardIsClosedOneBackClosesThePicker() {
        touchMode()
        val scenario = openScore()
        button(R.string.new_game).performClick()
        openPicker(1)
        field.performClick()
        field.assertIsFocused()

        pressBack(scenario)

        field.assertDoesNotExist()
        button(R.string.add_player).assertExists()
    }

    @Test
    @Config(sdk = [26, 28])
    fun escapeLeavesTheSearchInUse() {
        touchMode()
        val scenario = launchPastNotice()
        field.performClick()

        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { action ->
            scenario.onActivity { it.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_ESCAPE)) }
        }
        compose.waitForIdle()

        field.assertIsFocused()
    }
}
