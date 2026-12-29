package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// The scroll of a page that comes back to where the player was reading as the window changes, made again for it or not. Compose's
// own is in pixels, which are another place in another density, and stays where the window with the least to scroll left it: at the
// top after one where the page fits.
@Composable
internal fun rememberPagePlace(): PagePlace {
    val density = LocalDensity.current
    val saver = remember(density) { Saver<PagePlace, Float>({ it.place }, { PagePlace(it, density) }) }
    return rememberSaveable(saver = saver) { PagePlace(0f, density) }
}

class PagePlace internal constructor(
    // In dp from the top, as the player left it: a window with less to scroll shows another and changes nothing here.
    place: Float,
    private val density: Density,
) {
    var place = place
        private set
    private val start get() = (place * density.density).roundToInt()
    val scroll = ScrollState(start)
    private var laidOutIn: Any? = null
    private var put = start

    // On what scrolls.
    @Composable
    fun Modifier.keepsPlace(): Modifier {
        val bars = WindowInsets.androidBars
        val scope = rememberCoroutineScope()
        return onGloballyPositioned {
            val window =
                listOf(it.findRootCoordinates().size, it.size.width, bars.getTop(density), bars.getBottom(density))
            if (window != laidOutIn) {
                laidOutIn = window
                // Before it is drawn.
                scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.scrollTo(start) }
            } else if (scroll.value != put) {
                place = scroll.value / density.density
            }
            put = scroll.value
        }
    }
}

// The place of a list whose content no window shows whole: its first item in sight and how far up that one is, in dp, as Compose's
// own is in pixels.
@Composable
internal fun rememberListPlace(firstItem: Int = 0): LazyListState {
    val density = LocalDensity.current.density
    val saver =
        remember(density) {
            listSaver<LazyListState, Any>(
                { listOf(it.firstVisibleItemIndex, it.firstVisibleItemScrollOffset / density) },
                { LazyListState(it[0] as Int, ((it[1] as Float) * density).roundToInt()) },
            )
        }
    return rememberSaveable(saver = saver) { LazyListState(firstItem) }
}
