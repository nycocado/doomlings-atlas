package dev.nycocado.atlas.ui.component

import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.MotionEvent.ACTION_POINTER_UP
import android.view.MotionEvent.ACTION_UP
import android.view.Window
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
import androidx.compose.ui.layout.onPlaced

val LocalSecondTaps = staticCompositionLocalOf { SecondTaps(0f) { 0 } }

// Drops the second tap of a double tap on a button that puts something else under the finger: another screen, step or player.
// Times are those of the touches, so a click by a key or by TalkBack makes no tap wait.
class SecondTaps(
    // How far from the first tap a second one can be, in pixels.
    private val slop: Float,
    private val openScreens: () -> Int,
) {
    private var button = Rect.Zero
    private var leftAt: Long? = null
    private var lastUp: Long? = null
    private var lastPlace = Offset.Zero
    private var root: LayoutCoordinates? = null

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

    // A finger let go in a sheet, which is a window of its own. Without animations it is gone in a frame, and the second tap
    // falls on what was behind it.
    private fun upInASheet(
        onScreen: Offset,
        time: Long,
    ) {
        lastPlace = root?.takeIf { it.isAttached }?.screenToLocal(onScreen) ?: return
        lastUp = time
    }

    // Of the sheet's window, over all of it: the darkened area around the sheet is Material's own, and nothing in Compose sees
    // the touches of both.
    internal fun hears(sheet: Window): () -> Unit {
        val callback = sheet.callback ?: return {}
        sheet.callback =
            HearsTouches(callback) {
                if (it.actionMasked == ACTION_UP || it.actionMasked == ACTION_POINTER_UP) {
                    // Android gives only the first finger's place on the screen before version 10.
                    val finger = it.actionIndex
                    val toScreen = Offset(it.rawX - it.x, it.rawY - it.y)
                    upInASheet(Offset(it.getX(finger), it.getY(finger)) + toScreen, it.eventTime)
                }
            }
        return { sheet.callback = callback }
    }

    // For a card or a sheet, which may have been tapped anywhere on the screen. Only near it: a tap farther away is on
    // something else, seen there.
    internal fun leftWhereTapped() = left(Rect(lastPlace, slop))

    private fun isSecondTap(
        position: Offset,
        time: Long,
        timeout: Long,
    ) = position in button && leftAt.let { it != null && time - it < timeout }

    // For the root of the app, above all of its screens. Each finger by itself, as another may be resting on the screen.
    fun Modifier.dropsTheSecondTap() =
        onPlaced { root = it }.pointerInput(this@SecondTaps) {
            awaitPointerEventScope {
                val dropped = mutableSetOf<PointerId>()
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                        val timeout = viewConfiguration.doubleTapTimeoutMillis
                        if (it.changedToDown() && isSecondTap(it.position, it.uptimeMillis, timeout)) dropped += it.id
                        if (it.changedToUp()) {
                            lastUp = it.uptimeMillis
                            lastPlace = it.position
                        }
                        if (it.id in dropped) it.consume()
                        if (!it.pressed) dropped -= it.id
                    }
                }
            }
        }
}

private class HearsTouches(
    private val callback: Window.Callback,
    private val onTouch: (MotionEvent) -> Unit,
) : Window.Callback by callback {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        onTouch(event)
        return callback.dispatchTouchEvent(event)
    }

    // Kotlin leaves out the ones that have a body in Java.
    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>?,
        menu: Menu?,
        deviceId: Int,
    ) = callback.onProvideKeyboardShortcuts(data, menu, deviceId)

    override fun onPointerCaptureChanged(hasCapture: Boolean) = callback.onPointerCaptureChanged(hasCapture)
}
