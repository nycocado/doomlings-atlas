package dev.nycocado.atlas.ui.component

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput

val LocalSecondTaps = staticCompositionLocalOf { SecondTaps { 0 } }

// Drops the second tap of a double tap on a button that puts something else under the finger: another screen, step or player.
// Times are those of the touches, so a click by a key or by TalkBack makes no tap wait.
class SecondTaps(
    private val openScreens: () -> Int,
) {
    private var button = Rect.Zero
    private var leftAt: Long? = null
    private var lastUp: Long? = null

    // The button of a screen that is covered or still arrives may close nothing, and then no tap waits.
    internal fun closing(
        button: Rect,
        onBack: () -> Unit,
    ) {
        val before = openScreens()
        onBack()
        if (openScreens() < before) left(button)
    }

    // The place of a button that always leaves something else there.
    internal fun left(button: Rect) {
        this.button = button
        leftAt = lastUp
    }

    // Of what was tapped, wherever it was.
    internal fun leftAnywhere() = left(Rect(0f, 0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY))

    private fun isSecondTap(
        position: Offset,
        time: Long,
        timeout: Long,
    ) = position in button && leftAt.let { it != null && time - it < timeout }

    // For the root of the app, above all of its screens. Each finger by itself, as another may be resting on the screen.
    fun Modifier.dropsTheSecondTap() =
        pointerInput(this@SecondTaps) {
            awaitPointerEventScope {
                val dropped = mutableSetOf<PointerId>()
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                        val timeout = viewConfiguration.doubleTapTimeoutMillis
                        if (it.changedToDown() && isSecondTap(it.position, it.uptimeMillis, timeout)) dropped += it.id
                        if (it.changedToUp()) lastUp = it.uptimeMillis
                        if (it.id in dropped) it.consume()
                        if (!it.pressed) dropped -= it.id
                    }
                }
            }
        }
}
