package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import dev.nycocado.atlas.R

// A screen's own back button. The screen below takes the taps as soon as this one closes, so the second tap of a double tap
// would reach what is there at the same place, like that screen's own back button.
@Composable
fun BackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    style: RoundButtonStyle = RoundButtonStyle.OnSurface,
) {
    val taps = LocalBackButtonTaps.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    RoundButton(
        R.drawable.ic_back,
        R.string.back,
        {
            place[0]?.let { taps.closedAt(it.boundsInRoot()) }
            onBack()
        },
        modifier.onPlaced { place[0] = it },
        style,
    )
}

val LocalBackButtonTaps = staticCompositionLocalOf { BackButtonTaps() }

// Times are those of the touches, so a click by a key or by TalkBack makes no tap wait.
class BackButtonTaps {
    private var button = Rect.Zero
    private var closedAt: Long? = null
    private var lastUp: Long? = null

    internal fun closedAt(button: Rect) {
        this.button = button
        closedAt = lastUp
    }

    private fun isSecondTap(
        position: Offset,
        time: Long,
        timeout: Long,
    ) = position in button && closedAt.let { it != null && time - it < timeout }

    // For the root of the app, above all of its screens.
    fun Modifier.dropsTheSecondTap() =
        pointerInput(this@BackButtonTaps) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (isSecondTap(down.position, down.uptimeMillis, viewConfiguration.doubleTapTimeoutMillis)) {
                    down.consume()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } else {
                    lastUp = waitForUpOrCancellation(PointerEventPass.Initial)?.uptimeMillis
                }
            }
        }
}
