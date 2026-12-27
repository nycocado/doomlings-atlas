package dev.nycocado.atlas.ui.component

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager

// Before Android 9 a window with nothing focused gives the focus to the first thing that takes it in touch mode, which
// is a text field, and the keyboard opens over the screen. Around the content of a window that has one, this takes that
// focus instead: it shows nothing, and Tab goes on from it to the first control and then skips it.
@Composable
internal fun Modifier.takesFirstFocus(): Modifier {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return this
    val inputMode = LocalInputModeManager.current
    var holding by remember { mutableStateOf(false) }
    return onFocusChanged { holding = it.isFocused }
        // Turning this off while it holds the focus would clear the focus, and the window would give it out again.
        .focusProperties { canFocus = holding || inputMode.inputMode == InputMode.Touch }
        .focusTarget()
}
