package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Space
import kotlinx.coroutines.launch

// The app's bottom sheet: Material 3's, as tall as its content, in surface with the panel's radius and a short handle.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtlasSheet(
    // Can come twice.
    onDismiss: () -> Unit,
    // What the handle says it does: it closes the sheet.
    closeLabel: String,
    state: SheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
    content: @Composable ColumnScope.() -> Unit,
) {
    // One that Android stops on its way out is dismissed there and then: right after, Android saves what is on the screen, to
    // make the activity again, and the sheet would come back. Its value is the open one until it is out of sight, or none
    // if it closes before it had opened: an animation runs then, unlike in one about to open. None is said to run as it
    // settles from a drag either, which reads just as a sheet that a finger holds past half way. Nothing in Material tells them
    // apart, hence the finger followed here.
    var handleTouched by remember { mutableStateOf(false) }
    var contentTouched by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val leaves =
            state.isAnimationRunning || (state.currentValue != SheetValue.Hidden && !handleTouched && !contentTouched)
        if (state.targetValue == SheetValue.Hidden && leaves) onDismiss()
    }
    val taps = LocalSecondTaps.current
    DisposableEffect(taps) { onDispose { taps.leftWhereTapped() } }
    val theme = AtlasTheme.colors
    val indication = LocalIndication.current
    val selection = LocalTextSelectionColors.current
    // AtlasTheme provides no MaterialTheme (ADR 0006), so everything the sheet would take from it is passed here. Its
    // motion has no parameter: only the theme gives it, and the theme brings Material's ripple and selection colors.
    MaterialTheme(motionScheme = SheetMotion) {
        CompositionLocalProvider(LocalIndication provides HandleRing, LocalTextSelectionColors provides selection) {
            ModalBottomSheet(
                onDismissRequest = onDismiss,
                // However tall, it stops under the status bar: what is behind the icons is always the darkened header of
                // the screen below, so they stay light.
                // No pointer input here: Material moves the sheet down inside it, so it would take the touches of the darkened
                // area above the sheet, which close it, and miss the ones of its lower part.
                modifier =
                    Modifier
                        .windowInsetsPadding(WindowInsets.androidBars.only(WindowInsetsSides.Top))
                        .ignoresKeysHeldBefore(),
                sheetState = state,
                shape = Radius.lg.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize),
                containerColor = theme.surface,
                contentColor = theme.onSurface,
                scrimColor = theme.inverseSurface.copy(alpha = 0.5f),
                dragHandle = { Box(Modifier.touched { handleTouched = it }) { SheetHandle(closeLabel) } },
                properties =
                    ModalBottomSheetProperties(
                        isAppearanceLightStatusBars = false,
                        isAppearanceLightNavigationBars = theme.onSurface.luminance() < 0.5f,
                    ),
                contentWindowInsets = { sheetPadding() },
                content = {
                    KeepsBackBelowTheKeyboard()
                    val view = LocalView.current
                    DisposableEffect(taps, view) {
                        val window = (view.parent as? DialogWindowProvider)?.window
                        val stop = window?.let { taps.hears(it) }
                        onDispose { stop?.invoke() }
                    }
                    CompositionLocalProvider(LocalIndication provides indication) {
                        Column(Modifier.touched { contentTouched = it }, content = content)
                    }
                },
            )
        }
    }
}

// A sheet with buttons of its own: it slides away before what they do happens, and they still answer a keyboard or TalkBack
// meanwhile. Only the first press counts, and once, also when the sheet is dismissed meanwhile.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActingSheet(
    onDismiss: () -> Unit,
    closeLabel: String,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf<(() -> Unit)?>(null) }
    var done by remember { mutableStateOf(false) }
    val finish = {
        if (!done) {
            done = true
            (pressed ?: onDismiss)()
        }
    }
    // Pressed right before Android stops the app: the sheet may not have started to move.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (pressed != null) finish() }
    AtlasSheet(finish, closeLabel, state) {
        content { then ->
            if (pressed == null) {
                pressed = then
                scope.launch { state.hide() }.invokeOnCompletion { finish() }
            }
        }
    }
}

// From Android 13 on, back goes to whoever asked for it last: the keyboard as it shows, or the sheet's window once a back
// handler in it is enabled. Material's is only from half way up, so a field that takes the focus as the sheet opens could have
// its keyboard ask first, and every back closed the sheet with the keyboard still open. This one is enabled from the start, so
// the window asks before any field in it has the focus, and never again.
// It does nothing with a back, so it has to be below Material's: the last one added is asked first, and Material adds its own in
// an effect, after everything is composed. So this one is added while composing, and removed also if that is never applied. A
// back gesture that starts before half way up is its own to the end, and closes nothing.
@Composable
private fun KeepsBackBelowTheKeyboard() {
    val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    remember(dispatcher) {
        object : RememberObserver {
            private val handler = IdleBackHandler().also { dispatcher.addHandler(it) }

            override fun onRemembered() = Unit

            override fun onForgotten() = handler.remove()

            override fun onAbandoned() = handler.remove()
        }
    }
}

private class IdleBackHandler :
    NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, isBackEnabled = true) {
    // The library throws without it.
    override fun onBackCompleted() = Unit
}

// A key that was already down as the sheet opened, as Enter held on a card, belongs to what opened it. Android goes on repeating
// it to the sheet, which would take its end as a press of what has the focus: the handle, which closes it.
@Composable
private fun Modifier.ignoresKeysHeldBefore(): Modifier {
    val pressedHere = remember { mutableSetOf<Key>() }
    return onPreviewKeyEvent {
        when (it.type) {
            KeyEventType.KeyDown -> {
                if (it.nativeKeyEvent.repeatCount == 0) pressedHere += it.key
                it.key !in pressedHere
            }

            KeyEventType.KeyUp -> {
                !pressedHere.remove(it.key)
            }

            else -> {
                false
            }
        }
    }
}

// Around what the sheet holds.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun sheetPadding() = BottomSheetDefaults.modalWindowInsets.union(barsOverTheSides())

// Whether a finger is on what it holds, or on the sheet's padding beside it: as wide as the sheet, with the padding inside
// instead of around it.
@Composable
private fun Modifier.touched(onChange: (Boolean) -> Unit): Modifier {
    val sides = sheetPadding().only(WindowInsetsSides.Horizontal)
    return layout { measurable, constraints ->
        val left = sides.getLeft(this, layoutDirection)
        val both = left + sides.getRight(this, layoutDirection)
        val placeable = measurable.measure(constraints.offset(horizontal = both))
        layout(placeable.width - both, placeable.height) { placeable.place(-left, 0) }
    }.then(Touched(onChange)).padding(sides.asPaddingValues())
}

// Handwritten: pointerInput can hear of a finger on what is placed outside its bounds too, as a page over the handle's end is,
// but only once its block runs, which starts with the first touch it gets. That one it would miss.
private data class Touched(
    val onChange: (Boolean) -> Unit,
) : ModifierNodeElement<TouchedNode>() {
    override fun create() = TouchedNode(onChange)

    override fun update(node: TouchedNode) {
        node.onChange = onChange
    }
}

private class TouchedNode(
    var onChange: (Boolean) -> Unit,
) : Modifier.Node(),
    PointerInputModifierNode {
    override fun interceptOutOfBoundsChildEvents() = true

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass == PointerEventPass.Initial) onChange(pointerEvent.changes.any { it.pressed })
    }

    override fun onCancelPointerInput() = onChange(false)
}

// The sheet makes its handle a clickable as wide as the sheet itself, and takes its ring from the default one: inside it, clear
// of what is below and of the sheet's round corners.
private val HandleRing = FocusRing(Dp.Infinity, sides = -Space.s6 - Space.s2, top = 0.dp)

// How much Android's bars at the sides cover of a sheet, which is centered and no wider than Material's limit.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun barsOverTheSides(): WindowInsets {
    val window = LocalWindowInfo.current.containerDpSize.width
    val aside = ((window - BottomSheetDefaults.SheetMaxWidth) / 2).coerceAtLeast(0.dp)
    val sides = WindowInsets.androidBars.only(WindowInsetsSides.Horizontal)
    return sides.exclude(WindowInsets(left = aside, right = aside))
}

// The app's motion for closing and for the scrim. The spring stays Material's own, as it opens the sheet and settles it
// when a drag is let go: an easing would drop the finger's speed, and a softer spring keeps the sheet's window over the
// list, taking its taps, after the sheet is out of sight.
private object SheetMotion : MotionScheme by MotionScheme.standard() {
    override fun <T> defaultEffectsSpec() = Motion.spec<T>()

    override fun <T> fastEffectsSpec() = Motion.spec<T>()
}

@Composable
fun SheetHandle(closeLabel: String) {
    // The sheet makes its handle slot a clickable that dismisses, and takes its label from what the slot holds.
    Box(
        Modifier.fillMaxWidth().padding(vertical = Space.s3).semantics { contentDescription = closeLabel },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).background(AtlasTheme.colors.outline, CircleShape))
    }
}

@PreviewLightDark
@Composable
internal fun SheetHandlePreview() =
    AtlasTheme {
        Column(Modifier.background(AtlasTheme.colors.surface)) {
            // As the sheet has it.
            Box(Modifier.clickable(null, HandleRing) {}) { SheetHandle("Close") }
            BasicText(
                "A title",
                Modifier.padding(horizontal = Space.s5),
                style = AtlasTypography.titleMd.copy(color = AtlasTheme.colors.onSurface),
            )
        }
    }
