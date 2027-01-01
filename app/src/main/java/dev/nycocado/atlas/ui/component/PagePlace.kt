package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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

// The same for a list: its first item in sight and how far up that one is.
@Composable
internal fun rememberListPlace(firstItem: Int = 0): ListPlace {
    val density = LocalDensity.current
    val saver =
        remember(density) {
            listSaver<ListPlace, Any>(
                { listOf(it.place.first, it.place.second) },
                { ListPlace(it[0] as Int to it[1] as Float, density) },
            )
        }
    return rememberSaveable(saver = saver) { ListPlace(firstItem to 0f, density) }
}

sealed class KeptPlace<T>(
    // In dp, as the player left it: a window with less to scroll shows another and changes nothing here.
    place: T,
    protected var density: Density,
) {
    var place = place
        private set
    private var laidOutIn: Any? = null
    private var put: Any? = null
    private var isPutting = false
    private var roomThen: Any? = null

    protected abstract val content: ScrollableState

    // In pixels.
    protected abstract val at: Any

    // What the window and the header leave it, and not its own length, which the player changes too.
    protected abstract val room: Any

    protected abstract fun read(): T

    protected abstract suspend fun put(place: T)

    // On what scrolls, with the header over it.
    @Composable
    internal fun Modifier.keepsPlace(header: HeaderCollapse? = null): Modifier {
        val bars = WindowInsets.androidBars
        // Another one before Android makes the activity again, for some frames.
        density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val scope = rememberCoroutineScope()
        return onGloballyPositioned {
            // Putting it lays it out again, and comes back here before it has ended.
            if (isPutting) return@onGloballyPositioned
            val window =
                listOf(it.findRootCoordinates().size, it.size.width, density.density, bars.sides(density, direction))
            if (window != laidOutIn) {
                laidOutIn = window
                // Before it is drawn.
                isPutting = true
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        // This stops a fling, at whose end the header would have gone to one of its own.
                        if (content.isScrollInProgress) header?.settles()
                        put(place)
                        header?.closesAgain()
                    } finally {
                        isPutting = false
                        isSeen()
                    }
                }
                return@onGloballyPositioned
            }
            // At its end more room moves it too, as when the header closes, or a bar goes some frames after the window changed.
            val isCut = room != roomThen && !content.canScrollForward && !content.isScrollInProgress
            if (at != put && !isCut) place = read()
            isSeen()
        }
    }

    private fun isSeen() {
        put = at
        roomThen = room
    }
}

class PagePlace internal constructor(
    place: Float,
    density: Density,
) : KeptPlace<Float>(place, density) {
    val scroll = ScrollState(place.toPixels(density))
    override val content get() = scroll
    override val at get() = scroll.value
    override val room get() = scroll.viewportSize

    override fun read() = scroll.value / density.density

    override suspend fun put(place: Float) {
        scroll.scrollTo(place.toPixels(density))
    }
}

internal class ListPlace(
    place: Pair<Int, Float>,
    density: Density,
) : KeptPlace<Pair<Int, Float>>(place, density) {
    val list = LazyListState(place.first, place.second.toPixels(density))
    override val content get() = list
    override val room get() = list.layoutInfo.run { viewportSize.height to afterContentPadding }
    override val at get() = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset

    override fun read() = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset / density.density

    override suspend fun put(place: Pair<Int, Float>) = list.scrollToItem(place.first, place.second.toPixels(density))
}

private fun Float.toPixels(density: Density) = (this * density.density).roundToInt()

// How much of each side they take. They can change after the first layout in a new window.
internal fun WindowInsets.sides(
    density: Density,
    direction: LayoutDirection,
) = listOf(getLeft(density, direction), getTop(density), getRight(density, direction), getBottom(density))
