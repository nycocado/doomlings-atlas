package dev.nycocado.atlas.ui.theme

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.EnterExitState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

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

// Whether the scene a screen is in shows the top of the back stack. ClosingScreens says it.
internal val LocalSceneOnTop = compositionLocalOf<Boolean> { error("Not in a scene of ClosingScreens") }

// Whether the screen this is in is the one there will be once nothing moves. While the back gesture is held, that is the one it
// shows below. NavDisplay goes on saying so until a cancelled one has taken the screen on top all the way back, so by then the
// back stack answers.
@Composable
internal fun screenStays(): Boolean {
    val coming = LocalNavAnimatedContentScope.current.transition.targetState == EnterExitState.Visible
    val onTop = LocalSceneOnTop.current
    val gestures = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher ?: return coming
    val gesture = gestures.transitionState.collectAsState()
    // It changes with every move of the finger.
    val held by remember(gesture) { derivedStateOf { gesture.value is NavigationEventTransitionState.InProgress } }
    return if (held) coming else onTop
}
