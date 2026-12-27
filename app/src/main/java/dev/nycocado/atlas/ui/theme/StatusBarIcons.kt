package dev.nycocado.atlas.ui.theme

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.navigation3.ui.LocalNavAnimatedContentScope

// For each screen, as one can have a top that isn't a dark header (see MainActivity). They belong to the screen that comes
// from the moment another leaves, and while the back gesture is held to the one it shows below; a cancelled one gives them
// back to the screen on top.
@Composable
fun StatusBarIcons(
    dark: Boolean,
    stays: Boolean = screenStays(),
) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    if (!stays) return
    DisposableEffect(window, dark) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = dark
        onDispose {}
    }
}

// Whether the screen this is in is the one there will be once nothing moves.
@Composable
internal fun screenStays() = LocalNavAnimatedContentScope.current.transition.targetState == EnterExitState.Visible
