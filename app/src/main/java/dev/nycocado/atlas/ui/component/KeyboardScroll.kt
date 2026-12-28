package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import kotlinx.coroutines.launch

// Compose scrolls with the keys only to reach a control, and this text has none: it takes the focus itself while there is
// more of it to see. At either end the arrow moves the focus on.
@Composable
internal fun Modifier.scrollsWithTheKeyboard(
    scroll: ScrollState,
    ring: FocusRing,
): Modifier {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    // Until the first layout, maxValue is the largest there is.
    val overflows = scroll.maxValue in 1 until Int.MAX_VALUE
    val interactions = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    if (!keyboard || !overflows) return this
    return onKeyEvent { event ->
        val down = event.key == Key.DirectionDown && scroll.canScrollForward
        val up = event.key == Key.DirectionUp && scroll.canScrollBackward
        if (event.type == KeyEventType.KeyDown && (down || up)) {
            scope.launch { scroll.byHalf(if (down) FocusDirection.Down else FocusDirection.Up) }
        }
        down || up
    }.focusable(interactionSource = interactions)
        .indication(interactions, ring)
}

// For a page with controls, whose text goes on past the last one: where no control of its own is further that way, the arrow
// scrolls the page and the focus stays where it is.
@Composable
internal fun Modifier.scrollsPastItsControls(scroll: ScrollState): Modifier {
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scrolls = { direction: FocusDirection ->
        when (direction) {
            FocusDirection.Down -> scroll.canScrollForward
            FocusDirection.Up -> scroll.canScrollBackward
            else -> false
        }
    }
    return onKeyEvent { event ->
        val direction =
            when (event.key) {
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionUp -> FocusDirection.Up
                else -> return@onKeyEvent false
            }
        if (!scrolls(direction)) return@onKeyEvent false
        if (event.type == KeyEventType.KeyDown && !focus.moveFocus(direction)) scope.launch { scroll.byHalf(direction) }
        true
    }.focusProperties { onExit = { if (scrolls(requestedFocusDirection)) cancelFocusChange() } }
        .focusGroup()
}

private suspend fun ScrollState.byHalf(direction: FocusDirection) {
    val step = viewportSize / 2f
    animateScrollBy(if (direction == FocusDirection.Down) step else -step, Motion.spec())
}
