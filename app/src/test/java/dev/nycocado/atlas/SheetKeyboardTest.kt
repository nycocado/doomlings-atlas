package dev.nycocado.atlas

import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

// Back in a sheet with a text field in use: the keyboard's first, then the sheet's.
@HiltAndroidTest
class SheetKeyboardTest : AtlasBehaviorTest() {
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

    // Whoever Android would give it to. The method is hidden.
    private fun back() {
        compose.waitForIdle()
        ReflectionHelpers.callInstanceMethod<OnBackInvokedCallback>(dispatcher, "getTopCallback").onBackInvoked()
        compose.waitForIdle()
    }

    private fun openTheStep() {
        // The manifest asks for it, but Robolectric doesn't read that, and then nothing gets back this way. The method is hidden.
        launchPastNotice().onActivity {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ReflectionHelpers.callInstanceMethod<Unit>(
                    it.applicationInfo,
                    "setEnableOnBackInvokedCallback",
                    ClassParameter.from(Boolean::class.javaPrimitiveType, true),
                )
            }
        }
        button(R.string.dock_score).performClick()
        button(R.string.new_game).performClick()
    }

    // The earliest a keyboard can show, long before the sheet is half open and Material asks for back.
    @Test
    fun theKeyboardThatShowsAsTheSheetOpensClosesFirst() {
        openTheStep()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        button(R.string.add_player).performScrollTo().performClick()
        var frames = 0
        while (compose.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes().isEmpty() &&
            frames++ < 60
        ) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        field.assertIsFocused()
        // Too early to close anything, as it always was.
        back()
        field.assertIsFocused()
        dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, keyboard)
        compose.mainClock.autoAdvance = true
        field.performTextInput("Ana")

        back()
        assertEquals("backs the keyboard got", 1, closed)
        field.assertTextEquals("Ana")

        dispatcher.unregisterOnBackInvokedCallback(keyboard)
        back()
        field.assertDoesNotExist()
    }

    // Before Android 13 the keyboard takes the key itself, and the sheet only sees the ones after.
    @Test
    @Config(sdk = [26])
    fun onceTheKeyboardIsClosedOneBackClosesTheSheet() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        openTheStep()
        button(R.string.add_player).performScrollTo().performClick()
        field.assertIsFocused()
        field.performTextReplacement("Ana")

        pressBack { ShadowDialog.getLatestDialog().dispatchKeyEvent(it) }

        field.assertDoesNotExist()
    }
}
