package dev.nycocado.atlas

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.theme.LgRadius
import dev.nycocado.atlas.ui.theme.LocalHasIcons
import dev.nycocado.atlas.ui.theme.Motion
import kotlinx.coroutines.flow.conflate

// One screen at a time. A closed one finishes its move over the one below, whichever way it is closed, and leaves it the taps
// from the first moment.
internal class ClosingScreens(
    private val backStack: BackStack,
) : SceneStrategy<NavKey> {
    private val strategy = SinglePaneSceneStrategy<NavKey>()
    private val icons = IconsInGesture()

    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey> {
        val scene = with(strategy) { calculateScene(entries) }
        // The entries are the bottom of the back stack: all of it, or what a back would leave.
        return ClosingScene(scene, backStack.keys.take(entries.size), backStack, icons)
    }
}

// Equal by what it shows. NavDisplay 1.2 wraps the entries anew each time the back stack changes, so by them the screen the
// back gesture was showing and the one there is once it is let go are never equal: it starts a second move between the two,
// and drops the screen that was leaving in the first.
private class ClosingScene(
    private val scene: Scene<NavKey>,
    private val keys: List<NavKey>,
    private val backStack: BackStack,
    private val icons: IconsInGesture,
) : Scene<NavKey> by scene {
    override val content: @Composable () -> Unit = {
        val coming = LocalNavAnimatedContentScope.current.transition.targetState == EnterExitState.Visible
        // The screen that comes has them from the moment another leaves. While the back gesture is held, or takes a cancelled one
        // back, that is the screen below, and the one on top keeps them for as long as it is under them.
        val hasIcons = if (keys == backStack.keys) coming || !icons.areBelow else coming && icons.areBelow
        CompositionLocalProvider(LocalHasIcons provides hasIcons) {
            Closing(
                isOpen = keys.last() in backStack.keys,
                isOnTop = keys == backStack.keys,
                fades = NavDisplay.PredictivePopTransitionKey !in scene.metadata,
                onlyFades = OnlyFades in scene.metadata,
                icons,
                scene.content,
            )
        }
    }

    override fun equals(other: Any?) =
        other is ClosingScene &&
            scene.key == other.scene.key &&
            keys == other.keys

    override fun hashCode() = keys.hashCode()
}

@Composable
private fun Closing(
    isOpen: Boolean,
    // Of the back stack.
    isOnTop: Boolean,
    // The library's own gesture only shrinks the screen, which has to fade from where the finger let it go.
    fades: Boolean,
    // The gesture crossfades it with the screen below, and moves neither.
    onlyFades: Boolean,
    icons: IconsInGesture,
    content: @Composable () -> Unit,
) {
    val transition = LocalNavAnimatedContentScope.current.transition
    val leaving = transition.targetState != EnterExitState.Visible
    // Closed while it was still opening, it doesn't count as leaving until it is almost gone.
    val closed = !isOpen
    val left by transition.animateFloat({ Motion.underFinger() }) { if (it == EnterExitState.Visible) 1f else 0f }
    // Null if it was closed by a button, which has a fade of its own. It stays while a screen that comes back before it was
    // gone fades in again.
    val gesture = remember { Gesture() }
    // As it comes back before it was gone, it is on top and for a moment still leaving.
    gesture.covered = leaving && (gesture.covered || !isOnTop)
    val held = leaving && !gesture.covered
    if (gesture.held && closed) {
        gesture.letGoAt = left
        // Android's back button is a gesture that never moves.
        if (left == 1f) gesture.pulled = false
    }
    // By its place, as one that came back is never said to have arrived.
    if (!leaving && left == 1f) {
        gesture.letGoAt = null
        gesture.pulled = false
    }
    gesture.held = held
    if (held) gesture.pulled = true
    val letGoAt = gesture.letGoAt
    val rounds = gesture.pulled && !onlyFades
    val place = remember { arrayOf<LayoutCoordinates?>(null) }
    if (held) {
        val bars = WindowInsets.androidBars
        val density = LocalDensity.current
        LaunchedEffect(icons) {
            try {
                // Where it is drawn, which nothing tells of: a move only changes its layer, by the end of the frame.
                snapshotFlow { left }.conflate().collect {
                    withFrameNanos {}
                    place[0]?.takeIf { it.isAttached }?.let {
                        val clock = Offset(it.findRootCoordinates().size.width / 2f, bars.getTop(density) / 2f)
                        icons.areBelow = if (onlyFades) left < 0.5f else clock !in it.boundsInWindow()
                    }
                }
            } finally {
                icons.areBelow = false
            }
        }
    }
    val drawn = rememberGraphicsLayer()
    Box(
        // Merged, as only so what is inside is hidden too.
        Modifier
            .onPlaced {
                place[0] = it
            }.then(if (closed) Modifier.semantics(mergeDescendants = true) { hideFromAccessibility() } else Modifier)
            .graphicsLayer {
                if (fades && letGoAt != null) alpha = if (left == 0f) 0f else (left / letGoAt).coerceAtMost(1f)
                // A clip costs, so none at rest. What it cuts shows the screen below.
                if (rounds && left < 1f) {
                    clip = true
                    shape = RoundedCornerShape(LgRadius * ((1 - left) / ROUND_AT).coerceAtMost(1f))
                }
            }
            // Compose gives a tap to the screen drawn on top, and has no way to let it through. A layer that clips all of a
            // closed screen away leaves it no taps, so what it draws goes around that layer. It isn't moved out of the window
            // instead, as the dock it may share with the screen below would go with it.
            .drawWithContent {
                drawContent()
                if (closed) drawLayer(drawn)
            }.graphicsLayer {
                clip = closed
                shape = if (closed) NoShape else RectangleShape
            }.drawWithContent {
                if (closed) drawn.record { this@drawWithContent.drawContent() } else drawContent()
            },
        propagateMinConstraints = true,
    ) { content() }
}

// In the metadata of a screen whose own transition for the back gesture is a crossfade.
internal object OnlyFades : NavMetadataKey<Boolean>

// Whether the screen that a back gesture takes away has gone past the status bar's icons, or is half gone where it only fades.
// They are then over the one below.
internal class IconsInGesture {
    var areBelow by mutableStateOf(false)
}

// How much of the back gesture it takes for a screen's corners to be as round as they get.
private const val ROUND_AT = 0.1f

private class Gesture {
    var held = false

    // Under a screen that opened, or closed. Any other that leaves has the back gesture taking it.
    var covered = false

    // By the finger, until the screen is gone or back in its place: another move can take it from where the finger left it, and
    // square corners there would be a jump.
    var pulled = false
    var letGoAt: Float? = null
}

private val NoShape = GenericShape { _, _ -> }
