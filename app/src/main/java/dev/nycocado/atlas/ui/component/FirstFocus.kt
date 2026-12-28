package dev.nycocado.atlas.ui.component

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager

// Around the content of a window, takes the focus that Android gives by itself, which would go to the first control: in the search
// or in another text field, it opens the on-screen keyboard. It shows nothing, and Tab goes on from it to the first control and
// then skips it. It does so before Android 9, where a window with nothing focused gives the focus to a field in touch mode too,
// and while something is about to take the focus, as waits tells.
@Composable
internal fun Modifier.takesFirstFocus(waits: (() -> Boolean)? = null): Modifier {
    val inTouchMode = Build.VERSION.SDK_INT < Build.VERSION_CODES.P
    if (!inTouchMode && waits == null) return this
    val inputMode = LocalInputModeManager.current
    val requester = remember { FocusRequester() }
    var holding by remember { mutableStateOf(false) }
    var takes by remember { mutableStateOf(false) }
    return focusRequester(requester)
        .onFocusChanged {
            holding = it.isFocused
            takes = false
        }.focusProperties {
            // Turning this off while it holds the focus would clear the focus, and the window would give it out again.
            canFocus = holding || takes || (inTouchMode && inputMode.inputMode == InputMode.Touch)
            onEnter = {
                // Android gives it in a direction, and what asks for it itself does without one.
                if (!holding && requestedFocusDirection != FocusDirection.Enter && waits?.invoke() == true) {
                    takes = true
                    requester.requestFocus()
                }
            }
        }.focusTarget()
}
