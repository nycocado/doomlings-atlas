package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlin.math.abs

// How far a held arrow goes in a second, which the eye can still follow.
private val HeldSpeed = 600.dp

// Takes a page where the up and down arrows want it: a press in the app's motion, and an arrow held down at one speed. Once the
// key is let go, the page goes on to where the last repeat was taking it: for a third of a second at most, or until a text that
// has just taken the focus is whole.
//
// Handwritten: each repeat of the key would start an animation of Compose's from standing still.
internal class ArrowScroll(
    val scroll: ScrollState,
    private val scope: CoroutineScope,
    // In pixels a second.
    private val speed: Float,
) {
    private var goal = 0
    private var moving: Job? = null
    private var glides = false

    // Where it is or is going. A page that got shorter ends before that.
    val at get() = if (moving?.isActive == true) minOf(goal, scroll.maxValue) else scroll.value

    // How far an arrow goes at most: on the way when the next repeat comes, but not for long.
    fun step(held: Boolean): Float {
        val half = scroll.viewportSize / 2f
        return if (held) minOf(half, speed / 5) else half
    }

    // Whether an arrow has nothing to add, as a repeat that comes this early. A press after a held arrow counts from where the
    // page is, and not from where it was going.
    fun keepsGoing(held: Boolean): Boolean {
        if (!held && glides) goal = scroll.value
        return held && abs(at - scroll.value) > step(held) / 2
    }

    fun to(
        place: Int,
        held: Boolean = false,
    ) {
        goal = place.coerceIn(0, scroll.maxValue)
        val before = moving?.takeIf { it.isActive }
        if (held && glides && before != null) return
        glides = held
        moving =
            scope.launch {
                before?.cancelAndJoin()
                if (held) glide() else scroll.animateScrollTo(goal, Motion.spec())
            }
    }

    // Over the scroll by which Compose brings what takes the focus into sight.
    private suspend fun glide() =
        scroll.scroll(MutatePriority.UserInput) {
            var last = withFrameNanos { it }
            while (scroll.value != at) {
                val frame = withFrameNanos { it }
                val most = speed * (frame - last) / 1_000_000_000
                last = frame
                if (scrollBy((at - scroll.value).toFloat().coerceIn(-most, most)) == 0f) break
            }
        }
}

@Composable
internal fun rememberArrowScroll(scroll: ScrollState): ArrowScroll {
    val scope = rememberCoroutineScope()
    val speed = with(LocalDensity.current) { HeldSpeed.toPx() }
    return remember(scroll, scope, speed) { ArrowScroll(scroll, scope, speed) }
}

internal val KeyEvent.isRepeat get() = nativeKeyEvent.repeatCount > 0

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
    val arrows = rememberArrowScroll(scroll)
    if (!keyboard || !overflows) return this
    return onKeyEvent { event ->
        val down = event.key == Key.DirectionDown && scroll.canScrollForward
        val up = event.key == Key.DirectionUp && scroll.canScrollBackward
        if (event.type == KeyEventType.KeyDown && (down || up)) {
            val held = event.isRepeat
            val step = arrows.step(held).toInt()
            if (!arrows.keepsGoing(held)) arrows.to(arrows.at + if (down) step else -step, held)
        }
        down || up
    }.focusable(interactionSource = interactions)
        .indication(interactions, ring)
}
