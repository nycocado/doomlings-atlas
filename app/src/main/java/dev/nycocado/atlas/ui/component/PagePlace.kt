package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.nycocado.atlas.ui.theme.Sizes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import java.io.Serializable
import kotlin.math.roundToInt

// The scroll of a page that comes back to where the player was reading as the window changes, made again for it or not. Compose's
// own is in pixels, which are another place in another density, and stays where the window with the least to scroll left it: at the
// top after one where the page fits.
@Composable
internal fun rememberPagePlace(): PagePlace {
    val density = LocalDensity.current
    val saver =
        remember(density) {
            Saver<PagePlace, Place>({ it.place }, { PagePlace(it, density) })
        }
    return rememberSaveable(saver = saver) { PagePlace(Place(), density) }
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

// The texts of a page that a window can lay out in two ways, where the same place is another distance from the top.
internal class PageTexts(
    val beside: Boolean,
    // How far down the window they show, in pixels.
    val shownFrom: Int,
    // In pixels from the top of the page, in order.
    val bounds: () -> List<Rect>,
)

class Place internal constructor(
    // In dp.
    val fromTop: Float = 0f,
    // The way the page was laid out then.
    val beside: Boolean = false,
    // The first text in sight, none for a page that has only one way.
    val text: Int = NO_TEXT,
    // The share of that text that was scrolled past, or how far down the window it starts, as a negative number of dp.
    val read: Float = 0f,
    // Where the player left the page laid out the other way, if only its texts changed since.
    val otherWay: Place? = null,
) : Serializable

private const val NO_TEXT = -1

sealed class KeptPlace<T>(
    // In dp, as the player left it: a window with less to scroll shows another and changes nothing here.
    place: T,
    protected var density: Density,
) {
    private var left = place

    // Where the texts that the player opened or closed since leave it instead. Apart, as one closed again changes nothing.
    private var withTexts: T? = null
    val place get() = withTexts ?: left
    private var laidOutIn: Any? = null
    private var put: Any? = null
    private var isPutting = false
    private var roomThen: Any? = null
    private var lengthsThen: Any? = null

    protected abstract val content: ScrollableState

    // How much of the window's end Android covers.
    protected var below = 0
        private set

    // In pixels.
    protected abstract val at: Any

    // What the window and the header leave it, and not its own length, which the player changes too.
    protected abstract val room: Any

    // How long each text is.
    protected open val lengths: Any? get() = null

    // Where put would take it now, as far as there is to scroll.
    protected open fun goesTo(place: T): Any = at

    // Whether what it is read from can have changed where it is.
    protected open fun readsAgain(place: T) = false

    protected abstract fun read(): T

    // As the texts changed, and not the player's place.
    protected open fun readAfter(left: T) = read()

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
            val sides = bars.sides(density, direction)
            val window =
                listOf(it.findRootCoordinates().size, it.size.width, density.density, sides)
            if (window != laidOutIn) {
                laidOutIn = window
                leave(place)
                below = sides.last()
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
            if (at != put && !isCut) {
                leave(read())
            } else {
                withTexts = if (lengths != lengthsThen && goesTo(left) != at) readAfter(left) else null
            }
            isSeen()
        }
    }

    private fun leave(place: T) {
        left = place
        withTexts = null
        lengthsThen = lengths
    }

    private fun isSeen() {
        if (readsAgain(left)) leave(readAfter(left))
        put = at
        roomThen = room
    }
}

class PagePlace internal constructor(
    place: Place,
    density: Density,
) : KeptPlace<Place>(place, density) {
    val scroll = ScrollState(place.fromTop.toPixels(density))
    override val content get() = scroll
    override val at get() = scroll.value
    override val room get() = scroll.viewportSize
    private var texts: PageTexts? = null
    override val lengths get() = texts?.bounds?.invoke()?.map { it.height }

    override fun goesTo(place: Place) = start(place).coerceAtMost(scroll.maxValue)

    // The texts can get longer where they are.
    override fun readsAgain(place: Place) =
        texts?.let { place.text == NO_TEXT || (it.beside == place.beside && at == place.fromTop.toPixels(density)) } ==
            true

    @Composable
    internal fun Modifier.keepsPlace(texts: PageTexts): Modifier {
        SideEffect { this@PagePlace.texts = texts }
        return keepsPlace()
    }

    override fun read(): Place {
        val fromTop = scroll.value / density.density
        val texts = texts
        val bounds = texts?.bounds?.invoke().orEmpty()
        if (texts == null || bounds.isEmpty()) return Place(fromTop)
        val top = scroll.value + texts.shownFrom
        val glimpse = Sizes.touchTarget.value * density.density
        val first =
            bounds.indexOfFirst { it.bottom - top >= minOf(glimpse, it.height) }.takeIf { it >= 0 } ?: bounds.lastIndex
        val past = top - bounds[first].top
        return Place(
            fromTop,
            texts.beside,
            first,
            if (past > 0) past / bounds[first].height else past / density.density,
        )
    }

    override fun readAfter(left: Place): Place {
        val now = read()
        val other = if (left.beside == now.beside) left.otherWay else left.run { Place(fromTop, beside, text, read) }
        return Place(now.fromTop, now.beside, now.text, now.read, other?.takeIf { it.text != NO_TEXT })
    }

    override suspend fun put(place: Place) {
        scroll.scrollTo(start(place))
    }

    // In a page laid out the other way, where the text that was being read is as far down the window.
    private fun start(place: Place): Int {
        val left = place.otherWay?.takeIf { it.beside == texts?.beside } ?: place
        val same = left.fromTop.toPixels(density)
        val texts = texts
        val bounds = texts?.bounds?.invoke().orEmpty()
        if (texts == null || bounds.isEmpty() || left.text == NO_TEXT || texts.beside == left.beside) return same
        // What starts the page is at its top in both, if it shows there.
        if (same == 0 && bounds.first().bottom <= scroll.viewportSize - below) return 0
        val text = bounds[left.text.coerceAtMost(bounds.lastIndex)]
        val past = if (left.read > 0) left.read * text.height else left.read * density.density
        return (text.top + past - texts.shownFrom).roundToInt().coerceAtLeast(0)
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
