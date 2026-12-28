package dev.nycocado.atlas.ui.component

import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService

// Whether a screen reader that explores by touch is on, as TalkBack, followed while the screen is open. Switch Access and
// Voice Access, which show what they reach on the screen, don't count.
// Handwritten: Material's own is internal, and Compose's AccessibilityManager only tells how long a message should stay.
@Composable
internal fun rememberTouchExploration(): State<Boolean> {
    val manager = LocalContext.current.getSystemService<AccessibilityManager>()
    return produceState(manager?.isTouchExplorationEnabled == true, manager) {
        if (manager == null) return@produceState
        val listener = TouchExplorationStateChangeListener { value = it }
        manager.addTouchExplorationStateChangeListener(listener)
        // It may have changed before anyone listened.
        value = manager.isTouchExplorationEnabled
        awaitDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
}
