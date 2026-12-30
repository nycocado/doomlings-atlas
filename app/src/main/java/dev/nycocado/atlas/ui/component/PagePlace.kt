package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.nycocado.atlas.ui.theme.Sizes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// The scroll of a page that comes back to where the player was reading as the window changes, made again for it or not. Compose's
// own is in pixels, which are another place in another density, and stays where the window with the least to scroll left it: at the
// top after one where the page fits.
@Composable
internal fun rememberPagePlace(): PagePlace {
    val density = LocalDensity.current
    val saver =
        remember(density) {
            listSaver<PagePlace, Any>(
                { it.left.run { listOf(fromTop, beside, text, read) } },
                { (fromTop, beside, text, read) ->
                    PagePlace(Place(fromTop as Float, beside as Boolean, text as Int, read as Float), density)
                },
            )
        }
    return rememberSaveable(saver = saver) { PagePlace(Place(), density) }
}

// The texts of a page that a window can lay out in two ways, where the same place is another distance from the top.
internal class PageTexts(
    val beside: Boolean,
    // How far down the window they show, in pixels.
    val shownFrom: Int,
    // In pixels from the top of the page, in order.
    val bounds: () -> List<Rect>,
)

internal class Place(
    // In dp.
    val fromTop: Float = 0f,
    // The way the page was laid out then.
    val beside: Boolean = false,
    // The first text in sight, none for a page that has only one way.
    val text: Int = NO_TEXT,
    // The share of that text that was scrolled past, or how far down the window it starts, as a negative number of dp.
    val read: Float = 0f,
)

private const val NO_TEXT = -1

class PagePlace internal constructor(
    // As the player left it: a window with less to scroll shows another and changes nothing here.
    left: Place,
    private val density: Density,
) {
    internal var left = left
        private set
    val scroll = ScrollState((left.fromTop * density.density).roundToInt())
    private var laidOutIn: Any? = null
    private var put = scroll.value

    // On what scrolls.
    @Composable
    internal fun Modifier.keepsPlace(texts: PageTexts? = null): Modifier {
        val bars = WindowInsets.androidBars
        val scope = rememberCoroutineScope()
        return onGloballyPositioned {
            val (above, below) = bars.getTop(density) to bars.getBottom(density)
            val window = listOf(it.findRootCoordinates().size, it.size.width, above, below, texts?.beside)
            if (window != laidOutIn) {
                laidOutIn = window
                val start = start(texts, scroll.viewportSize - below)
                // Before it is drawn.
                scope.launch(start = CoroutineStart.UNDISPATCHED) { scroll.scrollTo(start) }
            } else if (scroll.value != put) {
                left = here(texts)
            }
            // The texts can get longer where they are.
            if (texts != null && (left.text == NO_TEXT || isWhereItWasLeft(texts))) left = here(texts)
            put = scroll.value
        }
    }

    private fun isWhereItWasLeft(texts: PageTexts) =
        texts.beside == left.beside && scroll.value == (left.fromTop * density.density).roundToInt()

    private fun here(texts: PageTexts?): Place {
        val fromTop = scroll.value / density.density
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

    // In a page laid out the other way, where the text that was being read is as far down the window.
    private fun start(
        texts: PageTexts?,
        shownTo: Int,
    ): Int {
        val same = (left.fromTop * density.density).roundToInt()
        val bounds = texts?.bounds?.invoke().orEmpty()
        if (texts == null || bounds.isEmpty() || left.text == NO_TEXT || texts.beside == left.beside) return same
        // What starts the page is at its top in both, if it shows there.
        if (same == 0 && bounds.first().bottom <= shownTo) return 0
        val text = bounds[left.text.coerceAtMost(bounds.lastIndex)]
        val past = if (left.read > 0) left.read * text.height else left.read * density.density
        return (text.top + past - texts.shownFrom).roundToInt().coerceAtLeast(0)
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
