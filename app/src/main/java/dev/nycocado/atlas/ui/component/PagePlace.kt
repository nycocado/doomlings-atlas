package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt

// The scroll of a page that comes back to where the player was reading as the window changes. Compose's own saves the pixels,
// which are another place in another density, and only those the last window had room for: none after one where the page fits.
@Composable
internal fun rememberPageScroll(): ScrollState {
    val density = LocalDensity.current
    val saver = remember(density) { Saver<PagePlace, Float>({ it.now(density) }, { PagePlace(it, density) }) }
    return rememberSaveable(saver = saver) { PagePlace(0f, density) }.scroll
}

private class PagePlace(
    // In dp from the top, as the player left it in the window before.
    private val left: Float,
    density: Density,
) {
    private val start = (left * density.density).roundToInt()
    val scroll = ScrollState(start)

    // Not moved in this window, the page is where it was left, or as near as it goes.
    fun now(density: Density) =
        if (scroll.value == minOf(start, scroll.maxValue)) left else scroll.value / density.density
}
