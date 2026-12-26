package dev.nycocado.atlas.ui.component

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusTarget

// Before Android 9 a window with nothing focused gives the focus to the first thing that takes it in touch mode, which
// is a text field, and the keyboard opens over the screen. Around the content of a window that has one, this takes that
// focus instead: it shows nothing, and Tab goes on from it to the first control.
internal fun Modifier.takesFirstFocus(): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) focusTarget() else this
