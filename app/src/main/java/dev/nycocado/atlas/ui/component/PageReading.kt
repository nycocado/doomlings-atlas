package dev.nycocado.atlas.ui.component

import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.toSize
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.inSight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Reads a page of texts and controls with a keyboard's up and down arrows, where it doesn't fit its window: each text takes the
// focus in turn, with the controls in between, in the order they have on the page. An arrow goes to the next of them once at most
// half a window of scroll brings it into sight, and until then it scrolls, so that no line is passed without being shown and what
// has the focus is always in sight.
//
// The left and right arrows go only between controls side by side.
//
// Handwritten: Compose scrolls to what takes the focus however far that is, and Modifier.scrollsWithTheKeyboard is for a text
// without controls.
class PageReading internal constructor(
    private val arrows: ArrowScroll,
    private val scope: CoroutineScope,
    private val input: InputModeManager,
    private val view: View,
    private val places: FocusPlaces,
    private val id: Int,
) {
    internal val scroll get() = arrows.scroll
    private val at get() = arrows.at

    // On top of the screens, and not only shown by a back gesture.
    internal var inUse = true

    // In sight with its ring, in pixels from the top of the window.
    internal var inSight: (viewport: Float) -> ClosedFloatingPointRange<Float> = { 0f..it }

    // How much of a text has to show, at least, for it to have the focus.
    internal var glimpse = 0f

    private val keyboard get() = input.inputMode == InputMode.Keyboard

    // Until the first layout, maxValue is the largest there is.
    private val reads get() = keyboard && scroll.maxValue in 1 until Int.MAX_VALUE

    private val stops = mutableListOf<Stop>()

    // Compose's own arrows don't find what scrolls from a control beside it, so they go through here also where the page fits.
    private val moves get() = reads || (keyboard && stops.any { it.stays })

    // The content that scrolls, so a place on it is the same wherever the page is.
    private var page: LayoutCoordinates? = null

    internal inner class Stop(
        val isText: Boolean,
        // Beside what scrolls, and read before all of it.
        val stays: Boolean,
    ) {
        val requester = FocusRequester()
        var place: LayoutCoordinates? = null
        var part: () -> Rect? = { place?.size?.toSize()?.toRect() }
        var hasFocus = false

        // How far down the page a text was read, for a control in it to have the focus once each way.
        private var read = Float.NEGATIVE_INFINITY

        // A text that has it keeps it as the page gets to fit its window, or nothing would have it.
        val takesFocus get() = if (hasFocus) keyboard else reads

        fun bounds(): Rect? {
            if (stays) return Rect(0f, Float.NEGATIVE_INFINITY, 0f, Float.NEGATIVE_INFINITY)
            val page = page?.takeIf { it.isAttached } ?: return null
            val place = place?.takeIf { it.isAttached } ?: return null
            return part()?.translate(page.localPositionOf(place, Offset.Zero))
        }

        fun focusChanged(has: Boolean) {
            if (has && !hasFocus) read = Float.NEGATIVE_INFINITY
            hasFocus = has
            if (has) places[id] = ahead(1).indexOfFirst { it.stop === this }
        }

        fun takeFocus(
            direction: FocusDirection,
            read: Float = Float.NEGATIVE_INFINITY,
            scrollTo: Int = at,
            held: Boolean = false,
        ) {
            requester.requestFocus(direction)
            this.read = read
            // Also to where the page is: last, it ends the scroll by which Compose brings what takes the focus into sight.
            arrows.to(scrollTo, held)
        }

        // As the arrow sees it, which goes toward larger numbers: those of the page, or their opposites on the way up.
        inner class Ahead(
            private val sign: Int,
            bounds: Rect,
        ) {
            val stop get() = this@Stop
            val isText get() = this@Stop.isText
            val near = if (sign > 0) bounds.top else -bounds.bottom
            val far = if (sign > 0) bounds.bottom else -bounds.top
            val glimpse get() = if (isText) minOf(far - near, this@PageReading.glimpse) else far - near
            var read: Float
                get() = this@Stop.read * sign
                set(value) {
                    this@Stop.read = value * sign
                }

            operator fun contains(other: Ahead) = isText && !other.isText && other.near >= near && other.far <= far

            fun isBeside(other: Ahead) = !isText && !other.isText && near < other.far && far > other.near
        }
    }

    internal fun add(stop: Stop) = stops.add(stop)

    internal fun remove(stop: Stop) = stops.remove(stop)

    // From the left where they are side by side.
    private fun ahead(sign: Int): List<Stop.Ahead> =
        stops
            .mapNotNull { stop -> stop.bounds()?.let { stop to it } }
            .sortedWith(compareBy({ (_, bounds) -> bounds.top * sign }, { (_, bounds) -> bounds.left }))
            .map { (stop, bounds) -> stop.Ahead(sign, bounds) }

    // The first and the last place in sight, as the arrow sees them.
    private fun window(sign: Int): Pair<Float, Float> {
        val clear = inSight(scroll.viewportSize.toFloat())
        val (top, bottom) = at + clear.start to at + clear.endInclusive
        return if (sign > 0) top to bottom else -bottom to -top
    }

    private fun move(
        down: Boolean,
        held: Boolean,
    ): Boolean {
        if (arrows.keepsGoing(held)) return true
        val sign = if (down) 1 else -1
        // A text takes none where the page fits.
        val stops = ahead(sign).filter { reads || !it.isText || it.stop.hasFocus }
        val now = stops.lastOrNull { it.stop.hasFocus } ?: return false
        val (start, end) = window(sign)
        val left = (if (down) scroll.maxValue - at else at).toFloat()
        val step = minOf(arrows.step(held), (end - start) / 2, left)
        val then = start + step

        // On the way up, what is in a text comes before it.
        val inside = stops.filter { it in now && it.near >= maxOf(now.read, start) }
        val after = inside + stops.drop(stops.indexOf(now) + 1).filter { it !in now && !it.isBeside(now) }
        // A mouse's wheel can leave the focus out of sight: from there it goes to the first thing in sight.
        val gone = now.far <= start || now.near >= end
        val next = if (gone) stops.firstOrNull { it.far - it.glimpse >= start } else after.firstOrNull()

        fun go(
            to: Stop.Ahead,
            by: Float,
        ) {
            // From the control of a text back to the text, which it is read on from.
            val read = if (now in to) now.far else Float.NEGATIVE_INFINITY
            to.stop.takeFocus(
                if (down) FocusDirection.Down else FocusDirection.Up,
                read * sign,
                at + (by * sign).toInt(),
                held,
            )
            sounds(if (down) View.FOCUS_DOWN else View.FOCUS_UP)
        }

        // Beside the page, wherever that is: from there to the first thing in sight, as much of it as fits.
        if (now.stop.stays) {
            if (down && next != null) go(next, minOf(next.far - end, next.near - start).coerceAtLeast(0f))
            return true
        }

        // How far to go for it to be in sight, and for as much of it as fits.
        val behind = next != null && next.near < start
        val needed =
            when {
                next == null -> Float.POSITIVE_INFINITY
                next.isText -> next.near + next.glimpse - end
                behind -> next.near - start
                else -> next.far - end
            }
        val whole =
            when {
                next == null -> 0f
                !next.isText || behind -> next.far - end
                else -> minOf(next.far - end, next.near - start)
            }
        // Up to a window of scroll passes no line unseen, so a text comes whole, or as much of it as fits.
        if (next != null && needed <= step + 1 && whole <= end - start) {
            go(next, if (behind && !next.isText) needed else whole.coerceIn(0f, if (behind) step else end - start))
            return true
        }

        if (left > 0) {
            val stays = if (now.isText) now.far - then >= now.glimpse else now.near >= then
            if (stays) {
                if (now.isText) now.read = maxOf(now.read, then)
                arrows.to(at + (step * sign).toInt(), held)
                return true
            }
            // The text of either control, with lines between the two.
            val around =
                stops.firstOrNull {
                    (now in it || (next != null && next in it)) && it.far - then >= it.glimpse
                }
            if (around != null) {
                go(around, step)
                return true
            }
        }
        // Nothing to read before it, only the card's picture.
        if (next != null) go(next, maxOf(needed, whole))
        return next != null
    }

    private fun moveAside(toLeft: Boolean): Boolean {
        val stops = ahead(1)
        val now = stops.lastOrNull { it.stop.hasFocus } ?: return false
        // The page is at its right, or its left in a language read from there.
        if (now.stop.stays &&
            toLeft == (view.layoutDirection == View.LAYOUT_DIRECTION_RTL)
        ) {
            return move(down = true, held = false)
        }
        val beside = stops.filter { it.isBeside(now) }
        val next = beside.getOrNull(beside.indexOf(now) + if (toLeft) -1 else 1)
        val aside = next?.stop?.requester ?: return true
        aside.requestFocus(if (toLeft) FocusDirection.Left else FocusDirection.Right)
        sounds(if (toLeft) View.FOCUS_LEFT else View.FOCUS_RIGHT)
        return true
    }

    // As Compose does for the arrows it answers.
    private fun sounds(direction: Int) =
        view.playSoundEffect(SoundEffectConstants.getContantForFocusDirection(direction))

    // What has the focus can be out of sight as the page gets longer or shorter. A story that opens over the control that opened
    // it takes the focus.
    private fun keepsInSight(longer: Boolean) {
        if (!reads) return
        val stops = ahead(1)
        val now = stops.lastOrNull { it.stop.hasFocus }?.takeIf { !it.stop.stays } ?: return
        val (start, end) = window(1)
        val whole = now.near >= start - 1 && now.far <= end + 1
        if (whole || (now.isText && now.near < end && now.far > start)) return
        val around = stops.firstOrNull { now in it && it.near + it.glimpse <= end && it.far - it.glimpse >= start }
        if (longer && around != null) {
            around.stop.takeFocus(FocusDirection.Down)
        } else {
            arrows.to(at + now.outOfSight())
        }
    }

    // How far to scroll down for it to be whole in sight, or for its start where it doesn't fit.
    private fun Stop.Ahead.outOfSight(): Int {
        val (start, end) = window(1)
        return (if (near < start) near - start else minOf(maxOf(far - end, 0f), near - start)).toInt()
    }

    internal suspend fun keepsWhatHasTheFocusInSight() {
        var before = scroll.maxValue to scroll.viewportSize
        snapshotFlow { scroll.maxValue to scroll.viewportSize }.collect { (length, viewport) ->
            // In a window that shrinks, Compose does it.
            if (viewport == before.second) keepsInSight(longer = length > before.first)
            before = length to viewport
        }
    }

    // The player took the focus elsewhere. A page that leaves loses it too, but by the next frame this is cancelled with it.
    private suspend fun forgets() {
        withFrameNanos {}
        if (inUse && !places.isAwaitedBy(id) && stops.none { it.hasFocus }) places.leave()
    }

    // In pixels from the top of the page, in order.
    internal fun textBounds(): List<Rect> = stops.filter { it.isText }.mapNotNull { it.bounds() }.sortedBy { it.top }

    // Through another arrangement of its texts and controls, in which the one with the focus loses it.
    @Composable
    internal fun KeepsTheFocusIn(arrangement: Any) {
        val before = remember { arrayOf(arrangement) }
        // While it is composed: once it is in place, Android has already given the focus to the first control.
        val held = remember(arrangement) { if (before[0] == arrangement) null else places.nowIn(id) }
        SideEffect { before[0] = arrangement }
        if (held != null) {
            LaunchedEffect(arrangement) {
                withFrameNanos {}
                places.awaits(id, held)
                takesTheFocus()
            }
        }
    }

    // As it opens over another card, or comes back from under one or made again.
    internal suspend fun takesTheFocus() {
        if (!inUse) return
        // Laid out.
        snapshotFlow { scroll.maxValue }.first { it < Int.MAX_VALUE }
        if (!places.isAwaitedBy(id)) return
        val place = places[id] ?: return
        if (!keyboard) return places.leave()
        val stops = ahead(1)
        // A text doesn't take it where the page now fits.
        val requesters = stops.map { it.stop.requester }
        if (requesters.getOrNull(place)?.requestFocus() != true) requesters.firstOrNull()?.requestFocus()
        // Compose brings only what takes the focus into sight, which can leave the text around it cut. A text longer than the
        // window stays where it was read.
        val now = stops.lastOrNull { it.stop.hasFocus } ?: return
        val (start, end) = window(1)
        val whole = stops.filter { now in it || it === now }.firstOrNull { it.far - it.near <= end - start }
        if (whole != null) arrows.to(at + whole.outOfSight())
    }

    internal fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        return when (event.key) {
            Key.DirectionDown -> moves && move(down = true, event.isRepeat)
            Key.DirectionUp -> moves && move(down = false, event.isRepeat)
            Key.DirectionLeft -> moveAside(toLeft = true)
            Key.DirectionRight -> moveAside(toLeft = false)
            else -> false
        }
    }

    internal fun focusChanged(has: Boolean) {
        if (!has) scope.launch { forgets() }
    }

    internal fun scrolled(content: LayoutCoordinates) {
        page = content
    }
}

internal val LocalPageReading = compositionLocalOf<PageReading?> { null }

// A page that is read so. Its texts say so by readsText, and its controls by readInTurn.
@Composable
internal fun ReadingColumn(
    reading: PageReading,
    // The window's, and what scrolls in it.
    modifier: Modifier,
    page: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Reads(reading) {
    Column(modifier.takesTheKeysOf(reading).scrolls(reading, rememberOverscrollEffect()).then(page), content = content)
}

// Where only a part of the page scrolls, which says so by scrolls. The rest stays, with its controls.
@Composable
internal fun ReadingArea(
    reading: PageReading,
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Reads(reading) { Box(modifier.takesTheKeysOf(reading)) { content() } }

@Composable
private fun Reads(
    reading: PageReading,
    content: @Composable () -> Unit,
) {
    val glimpse = with(LocalDensity.current) { Sizes.touchTarget.toPx() }
    val spec = LocalBringIntoViewSpec.current
    SideEffect {
        reading.glimpse = glimpse
        reading.inSight = spec::inSight
    }
    LaunchedEffect(reading) { reading.keepsWhatHasTheFocusInSight() }
    CompositionLocalProvider(LocalPageReading provides reading, content)
}

private fun Modifier.takesTheKeysOf(reading: PageReading) =
    onFocusChanged { reading.focusChanged(it.hasFocus) }.onKeyEvent(reading::onKey)

internal fun Modifier.scrolls(
    reading: PageReading,
    overscroll: OverscrollEffect?,
) = verticalScroll(reading.scroll, overscroll).onPlaced(reading::scrolled)

@Composable
fun rememberPageReading(
    scroll: ScrollState = rememberScrollState(),
    inUse: Boolean = true,
    places: FocusPlaces = rememberFocusPlaces(),
    id: Int = 0,
): PageReading {
    val scope = rememberCoroutineScope()
    val input = LocalInputModeManager.current
    val view = LocalView.current
    val arrows = rememberArrowScroll(scroll)
    val reading = remember(arrows, scope, input, view) { PageReading(arrows, scope, input, view, places, id) }
    SideEffect { reading.inUse = inUse }
    LaunchedEffect(reading, inUse) { reading.takesTheFocus() }
    return reading
}

// A control of the page, or a text's link: part is where it is in what this is on.
@Composable
internal fun Modifier.readInTurn(
    // Outside what scrolls.
    stays: Boolean = false,
    part: (() -> Rect?)? = null,
): Modifier {
    val reading = LocalPageReading.current ?: return this
    val stop = reading.rememberStop(isText = false, stays)
    if (part != null) SideEffect { stop.part = part }
    return focusRequester(stop.requester)
        .onPlaced { stop.place = it }
        .onFocusChanged { stop.focusChanged(it.hasFocus) }
}

// The place of a text of the page, on its own and before the text's controls, so that none is in what has the focus: Compose's
// arrows would go into it. TalkBack would read it as a control.
@Composable
internal fun Modifier.readsText(ring: FocusRing): Modifier {
    val reading = LocalPageReading.current ?: return this
    val stop = reading.rememberStop(isText = true)
    val interactions = remember { MutableInteractionSource() }
    return clearAndSetSemantics {}
        .focusRequester(stop.requester)
        .onPlaced { stop.place = it }
        .onFocusChanged { stop.focusChanged(it.isFocused) }
        .focusProperties { canFocus = stop.takesFocus }
        .focusable(interactionSource = interactions)
        .indication(interactions, ring)
}

@Composable
private fun PageReading.rememberStop(
    isText: Boolean,
    stays: Boolean = false,
): PageReading.Stop {
    val stop = remember(this, stays) { Stop(isText, stays) }
    DisposableEffect(stop) {
        add(stop)
        onDispose { remove(stop) }
    }
    return stop
}
