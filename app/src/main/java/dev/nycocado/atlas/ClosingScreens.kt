package dev.nycocado.atlas

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import dev.nycocado.atlas.ui.theme.LocalSceneOnTop
import dev.nycocado.atlas.ui.theme.Motion

// The scenes of another strategy, in which a closed screen finishes its move over the one below, whichever way it is closed,
// and leaves it the taps from the first moment.
class ClosingScreens(
    private val strategy: SceneStrategy<NavKey>,
    // What its scenes depend on besides the back stack.
    private val settings: Any?,
    private val backStack: BackStack,
) : SceneStrategy<NavKey> {
    override fun SceneStrategyScope<NavKey>.calculateScene(entries: List<NavEntry<NavKey>>): Scene<NavKey>? =
        with(strategy) { calculateScene(entries) }?.let {
            // The entries are the bottom of the back stack: all of it, or what a back would leave.
            ClosingScene(it, settings, backStack.keys.take(entries.size), backStack)
        }
}

// Equal by what it shows. NavDisplay 1.2 wraps the entries anew each time the back stack changes, so by them the screen the
// back gesture was showing and the one there is once it is let go are never equal: it starts a second move between the two,
// and drops the screen that was leaving in the first.
private class ClosingScene(
    private val scene: Scene<NavKey>,
    private val settings: Any?,
    private val keys: List<NavKey>,
    private val backStack: BackStack,
) : Scene<NavKey> by scene {
    override val content: @Composable () -> Unit = {
        CompositionLocalProvider(LocalSceneOnTop provides (keys == backStack.keys)) {
            Closing(
                // A list is still open once the card beside it was closed.
                isOpen = keys.takeLast(scene.entries.size).any { it in backStack.keys },
                fades = NavDisplay.PredictivePopTransitionKey !in scene.metadata,
                scene.content,
            )
        }
    }

    override fun equals(other: Any?) =
        other is ClosingScene &&
            scene::class == other.scene::class &&
            scene.key == other.scene.key &&
            settings == other.settings &&
            keys == other.keys

    override fun hashCode() = keys.hashCode()
}

@Composable
private fun Closing(
    isOpen: Boolean,
    // The library's own gesture only shrinks the screen, which has to fade from where the finger let it go.
    fades: Boolean,
    content: @Composable () -> Unit,
) {
    val transition = LocalNavAnimatedContentScope.current.transition
    val leaving = transition.targetState != EnterExitState.Visible
    // Closed while it was still opening, it doesn't count as leaving until it is almost gone.
    val closed = !isOpen
    val held = leaving && isOpen
    val left by transition.animateFloat({ Motion.underFinger() }) { if (it == EnterExitState.Visible) 1f else 0f }
    // Null if it was closed by a button, which has a fade of its own. It stays while a screen that comes back before it was
    // gone fades in again.
    val gesture = remember { Gesture() }
    if (gesture.held && closed) gesture.letGoAt = left
    // By its place, as one that came back is never said to have arrived.
    if (!leaving && left == 1f) gesture.letGoAt = null
    gesture.held = held
    val letGoAt = gesture.letGoAt
    val drawn = rememberGraphicsLayer()
    Box(
        // Merged, as only so what is inside is hidden too.
        (if (closed) Modifier.semantics(mergeDescendants = true) { hideFromAccessibility() } else Modifier)
            .graphicsLayer {
                if (fades && letGoAt != null) alpha = if (left == 0f) 0f else (left / letGoAt).coerceAtMost(1f)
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

private class Gesture {
    var held = false
    var letGoAt: Float? = null
}

private val NoShape = GenericShape { _, _ -> }
