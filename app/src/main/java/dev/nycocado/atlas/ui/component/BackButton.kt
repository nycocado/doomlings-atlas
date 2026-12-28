package dev.nycocado.atlas.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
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
        { taps.closing(place[0]?.boundsInRoot() ?: Rect.Zero, onBack) },
        modifier.onPlaced { place[0] = it },
        style,
    )
}

val LocalBackButtonTaps = staticCompositionLocalOf { BackButtonTaps { 0 } }

// Times are those of the touches, so a click by a key or by TalkBack makes no tap wait.
class BackButtonTaps(
    private val openScreens: () -> Int,
) {
    private var button = Rect.Zero
    private var closedAt: Long? = null
    private var lastUp: Long? = null

    // The button of a screen that is covered or still arrives may close nothing, and then no tap waits.
    internal fun closing(
        button: Rect,
        onBack: () -> Unit,
    ) {
        val before = openScreens()
        onBack()
        if (openScreens() < before) {
            this.button = button
            closedAt = lastUp
        }
    }

    private fun isSecondTap(
        position: Offset,
        time: Long,
        timeout: Long,
    ) = position in button && closedAt.let { it != null && time - it < timeout }

    // For the root of the app, above all of its screens. Each finger by itself, as another may be resting on the screen.
    fun Modifier.dropsTheSecondTap() =
        pointerInput(this@BackButtonTaps) {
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
