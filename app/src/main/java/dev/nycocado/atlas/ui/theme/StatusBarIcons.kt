package dev.nycocado.atlas.ui.theme

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// For each screen, as one can have a top that isn't a dark header (see MainActivity).
@Composable
fun StatusBarIcons(
    dark: Boolean,
    stays: Boolean = screenStays(),
) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    if (!stays) return
    // Android's edge to edge sets its own again as the configuration changes.
    DisposableEffect(window, dark, LocalConfiguration.current) {
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = dark
        onDispose {}
    }
}

// Whether the screens of a scene have the icons. ClosingScreens says it.
internal val LocalHasIcons = compositionLocalOf<Boolean> { error("Not in a scene of ClosingScreens") }

@Composable
internal fun screenStays(): Boolean = LocalHasIcons.current
