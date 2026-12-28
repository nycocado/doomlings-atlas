package dev.nycocado.atlas.ui.component

import android.os.Build
import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.toSize
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.inSight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// Reads a page of texts and controls with a keyboard's up and down arrows, where it doesn't fit its window: each text takes the
// focus in turn, with the controls in between, in the order they have on the page. An arrow goes to the next of them once at most
// half a window of scroll brings it into sight, and until then it scrolls, so that no line is passed without being shown and what
// has the focus is always in sight.
//
// Handwritten: Compose scrolls to what takes the focus however far that is, and Modifier.scrollsWithTheKeyboard is for a text
// without controls.
class PageReading internal constructor(
    internal val scroll: ScrollState,
    private val scope: CoroutineScope,
    // Which of them has the focus, from the top of the page, or NONE.
    private val last: MutableIntState,
) {
    // On top of the screens, and not only shown by a back gesture.
    internal var inUse = true

    // What had the focus as the page left the screen, until it has it again.
    private var comesBack = last.intValue

    // In sight with its ring, in pixels from the top of the window.
    internal var inSight: (viewport: Float) -> ClosedFloatingPointRange<Float> = { 0f..it }

    // How much of a text has to show, at least, for it to have the focus.
    internal var glimpse = 0f

    internal var keyboard by mutableStateOf(false)
    internal var playSound: (down: Boolean, again: Boolean) -> Unit = { _, _ -> }

    // Until the first layout, maxValue is the largest there is.
    private val reads get() = keyboard && scroll.maxValue in 1 until Int.MAX_VALUE

    private val stops = mutableListOf<Stop>()

    // The content that scrolls, so a place on it is the same wherever the page is.
    private var page: LayoutCoordinates? = null
    private var hasFocus = false

    // The left and right arrows go between controls, and past the texts to what is beside the page.
    private var sideways = false

    private var goal = 0
    private var moving: Job? = null
    private val at get() = if (moving?.isActive == true) goal else scroll.value

    internal inner class Stop(
        private val isText: Boolean,
    ) {
        val requester = FocusRequester()
        var place: LayoutCoordinates? = null
        var part: () -> Rect? = { place?.size?.toSize()?.toRect() }
        var hasFocus = false

        // How far down the page a text was read, for a control in it to have the focus once each way.
        private var read = Float.NEGATIVE_INFINITY

        // Whether an arrow of the page gives it the focus, and scrolls to it as well.
        var byArrow = false
            private set

        // A text that has it keeps it as the page gets to fit its window, or nothing would have it.
        val takesFocus: Boolean get() {
            if (hasFocus) return keyboard
            return reads && !(sideways && this@PageReading.hasFocus)
        }

        fun bounds(): Rect? {
            val page = page?.takeIf { it.isAttached } ?: return null
            val place = place?.takeIf { it.isAttached } ?: return null
            return part()?.translate(page.localPositionOf(place, Offset.Zero))
        }

        fun focusChanged(has: Boolean) {
            if (has && !hasFocus && !byArrow) read = Float.NEGATIVE_INFINITY
            hasFocus = has
            if (has && comesBack == NONE) last.intValue = ahead(1).indexOfFirst { it.stop === this }
        }

        fun takeFocus(
            direction: FocusDirection,
            read: Float,
        ) {
            byArrow = true
            this.read = read
            requester.requestFocus(direction)
            byArrow = false
        }

        // As the arrow sees it, which goes toward larger numbers: those of the page, or their opposites on the way up.
        inner class Ahead(
            val sign: Int,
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
        }
    }

    internal fun add(stop: Stop) = stops.add(stop)

    internal fun remove(stop: Stop) = stops.remove(stop)

    private fun ahead(sign: Int): List<Stop.Ahead> {
        val inOrder =
            stops
                .mapNotNull { stop -> stop.bounds()?.let { stop to it } }
                .sortedWith(compareBy({ (_, bounds) -> bounds.top }, { (_, bounds) -> bounds.left }))
                .map { (stop, bounds) -> stop.Ahead(sign, bounds) }
        return if (sign > 0) inOrder else inOrder.asReversed()
    }

    // The first and the last place in sight, as the arrow sees them.
    private fun window(sign: Int): Pair<Float, Float> {
        val clear = inSight(scroll.viewportSize.toFloat())
        val (top, bottom) = at + clear.start to at + clear.endInclusive
        return if (sign > 0) top to bottom else -bottom to -top
    }

    private fun move(
        down: Boolean,
        again: Boolean,
    ): Boolean {
        val sign = if (down) 1 else -1
        val stops = ahead(sign)
        val now = stops.lastOrNull { it.stop.hasFocus } ?: return false
        val (start, end) = window(sign)
        val left = (if (down) scroll.maxValue - at else at).toFloat()
        val step = minOf((end - start) / 2, left)

        // On the way up, what is in a text comes before it.
        val inside = stops.filter { it in now && it.near >= maxOf(now.read, start) }
        val after = inside + stops.drop(stops.indexOf(now) + 1).filter { it !in now }
        // A mouse's wheel can leave the focus out of sight: from there it goes to the first thing in sight.
        val gone = now.far <= start || now.near >= end
        val next = if (gone) stops.firstOrNull { it.far - it.glimpse >= start } else after.firstOrNull()

        fun go(
            to: Stop.Ahead,
            by: Float,
            read: Float = Float.NEGATIVE_INFINITY,
        ) {
            scrollTo(at + (by * sign).toInt())
            to.stop.takeFocus(if (down) FocusDirection.Down else FocusDirection.Up, read * sign)
            playSound(down, again)
        }

        // How far to go for it to be in sight, and for as much of it as fits.
        val needed =
            when {
                next == null -> Float.POSITIVE_INFINITY
                next.isText -> next.near + next.glimpse - end
                next.near < start -> next.near - start
                else -> next.far - end
            }
        val whole =
            when {
                next == null -> 0f
                !next.isText || next.near < start -> next.far - end
                else -> minOf(next.far - end, next.near - start)
            }
        // From the control of a text back to the text, which it is read on from.
        val read = if (next != null && now in next) now.far else Float.NEGATIVE_INFINITY
        if (next != null && needed <= step + 1) {
            val by = if (!next.isText && next.near < start) needed else whole.coerceIn(0f, step)
            go(next, by, read)
            return true
        }

        if (left > 0) {
            val then = start + step
            val stays = if (now.isText) now.far - then >= now.glimpse else now.near >= then
            if (stays) {
                if (now.isText) now.read = maxOf(now.read, then)
                scrollTo(at + (step * sign).toInt())
                return true
            }
            val around = stops.firstOrNull { now in it && it.far - then >= it.glimpse }
            if (around != null) {
                go(around, step, now.far)
                return true
            }
        }
        // Nothing to read before it, only the card's picture.
        if (next != null) go(next, maxOf(needed, whole), read)
        return next != null
    }

    private fun scrollTo(value: Int) {
        val target = value.coerceIn(0, scroll.maxValue)
        if (target == at) return
        goal = target
        moving =
            scope.launch {
                // Over the scroll by which Compose brings a control that takes the focus into sight, which goes less far.
                scroll.scroll(MutatePriority.UserInput) {
                    animate(scroll.value.toFloat(), target.toFloat(), animationSpec = Motion.spec()) { place, _ ->
                        scrollBy(place - scroll.value)
                    }
                }
            }
    }

    // The page got longer or shorter around what has the focus, which can be out of sight then: in a story that opens over the
    // control that opened it, the story has it.
    private fun keepsInSight() {
        if (!reads) return
        val stops = ahead(1)
        val now = stops.lastOrNull { it.stop.hasFocus } ?: return
        val (start, end) = window(1)
        val whole = now.near >= start - 1 && now.far <= end + 1
        if (whole || (now.isText && now.near < end && now.far > start)) return
        val around = stops.firstOrNull { now in it && it.near + it.glimpse <= end && it.far - it.glimpse >= start }
        if (around != null) {
            around.stop.takeFocus(FocusDirection.Down, Float.NEGATIVE_INFINITY)
        } else {
            scrollTo(at + (if (now.near < start) now.near - start else minOf(now.far - end, now.near - start)).toInt())
        }
    }

    internal suspend fun keepsWhatHasTheFocusInSight() {
        var viewport = scroll.viewportSize
        snapshotFlow { scroll.maxValue to scroll.viewportSize }.collect { (_, size) ->
            // In a window that shrinks, Compose does it.
            if (size == viewport) keepsInSight()
            viewport = size
        }
    }

    // A page that leaves loses its focus too, but by the next frame this is cancelled with it.
    private suspend fun forgets() {
        withFrameNanos {}
        if (!hasFocus && inUse) last.intValue = NONE
    }

    // As it comes back, from under a card opened over it or made again, Android gives the focus to the first thing that takes
    // it, not knowing which one had it.
    internal suspend fun givesTheFocusBack() {
        if (!inUse) {
            comesBack = last.intValue
            return
        }
        if (comesBack == NONE) return
        // Laid out.
        snapshotFlow { scroll.maxValue }.first { it < Int.MAX_VALUE }
        val stop = ahead(1).getOrNull(comesBack)?.stop
        comesBack = NONE
        if (keyboard) stop?.requester?.requestFocus() else last.intValue = NONE
    }

    private fun onKey(event: KeyEvent): Boolean {
        val down = event.key == Key.DirectionDown
        if (!reads || !(down || event.key == Key.DirectionUp)) return false
        return event.type == KeyEventType.KeyDown && move(down, event.nativeKeyEvent.repeatCount > 0)
    }

    internal fun scrolls() =
        Modifier
            .onFocusChanged {
                hasFocus = it.hasFocus
                if (!it.hasFocus && inUse) scope.launch { forgets() }
            }.onPreviewKeyEvent {
                sideways = it.key == Key.DirectionLeft || it.key == Key.DirectionRight
                false
            }.onKeyEvent(::onKey)
            .verticalScroll(scroll)
            .onPlaced { page = it }
}

private const val NONE = -1

internal val LocalPageReading = compositionLocalOf<PageReading?> { null }

// A page that is read so. Its texts say so by readsText, and its controls by readInTurn.
@Composable
internal fun ReadingColumn(
    reading: PageReading,
    // The window's, and what scrolls in it.
    modifier: Modifier,
    page: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val glimpse = with(LocalDensity.current) { Sizes.touchTarget.toPx() }
    val spec = LocalBringIntoViewSpec.current
    val view = LocalView.current
    SideEffect {
        reading.keyboard = keyboard
        reading.glimpse = glimpse
        reading.inSight = spec::inSight
        reading.playSound = view::playNavigationSound
    }
    LaunchedEffect(reading) { reading.keepsWhatHasTheFocusInSight() }
    CompositionLocalProvider(LocalPageReading provides reading) {
        Column(modifier.then(reading.scrolls()).then(page), content = content)
    }
}

@Composable
fun rememberPageReading(
    scroll: ScrollState = rememberScrollState(),
    inUse: Boolean = true,
): PageReading {
    val scope = rememberCoroutineScope()
    val last = rememberSaveable { mutableIntStateOf(NONE) }
    val reading = remember(scroll, scope) { PageReading(scroll, scope, last) }
    SideEffect { reading.inUse = inUse }
    LaunchedEffect(reading, inUse) { reading.givesTheFocusBack() }
    return reading
}

// As Compose plays it for the arrows it answers.
private fun View.playNavigationSound(
    down: Boolean,
    again: Boolean,
) {
    val direction = if (down) View.FOCUS_DOWN else View.FOCUS_UP
    playSoundEffect(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SoundEffectConstants.getConstantForFocusDirection(direction, again)
        } else {
            SoundEffectConstants.getContantForFocusDirection(direction)
        },
    )
}

// A control of the page, or a text's link: part is where it is in what this is on.
@Composable
internal fun Modifier.readInTurn(part: (() -> Rect?)? = null): Modifier {
    val reading = LocalPageReading.current ?: return this
    val stop = reading.rememberStop(isText = false)
    if (part != null) SideEffect { stop.part = part }
    return focusRequester(stop.requester)
        .onPlaced { stop.place = it }
        .onFocusChanged { stop.focusChanged(it.hasFocus) }
}

// The place of a text of the page, on its own and before the text's controls, so that none is in what has the focus: Compose's
// arrows would go into it. Not Modifier.focusable, which would tell TalkBack that the text is a control.
@Composable
internal fun Modifier.readsText(ring: FocusRing): Modifier {
    val reading = LocalPageReading.current ?: return this
    val stop = reading.rememberStop(isText = true)
    val interactions = remember { MutableInteractionSource() }
    val intoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        val focus = FocusInteraction.Focus()
        try {
            interactions.emit(focus)
            awaitCancellation()
        } finally {
            interactions.tryEmit(FocusInteraction.Unfocus(focus))
        }
    }
    val scope = rememberCoroutineScope()
    return bringIntoViewRequester(intoView)
        .focusRequester(stop.requester)
        .onPlaced { stop.place = it }
        .onFocusChanged {
            stop.focusChanged(it.isFocused)
            focused = it.isFocused
            if (it.isFocused && !stop.byArrow) scope.launch { intoView.bringIntoView() }
        }.focusProperties { canFocus = stop.takesFocus }
        .focusTarget()
        .indication(interactions, ring)
}

@Composable
private fun PageReading.rememberStop(isText: Boolean): PageReading.Stop {
    val stop = remember(this) { Stop(isText) }
    DisposableEffect(stop) {
        add(stop)
        onDispose { remove(stop) }
    }
    return stop
}
