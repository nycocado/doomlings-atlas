package dev.nycocado.atlas.cardpane

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation3.LocalListDetailSceneScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.animationsAreOff
import kotlin.math.roundToInt

// Beside the list, the card's pane fades in and out where it is. The library slides a pane whose card is gone from the back
// stack out of the window, and takes no other way out for it, so this puts the pane back at each frame: also when another
// card opens before the slide has ended. drawnOver goes around what fades, at its place.
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun Modifier.fadesInPlace(
    fade: CardPaneFade,
    drawnOver: Modifier = Modifier,
): Modifier {
    // None where the card fills the window.
    val scaffold = LocalListDetailSceneScope.current?.scaffoldTransitionScope ?: return this
    val role = ListDetailPaneScaffoldRole.Detail
    val transition = scaffold.scaffoldStateTransition
    val shown = fade.of(transition, isShown = transition.currentState[role] != PaneAdaptedValue.Hidden)
    val shows = transition.targetState[role] != PaneAdaptedValue.Hidden
    LaunchedEffect(shown, shows) { shown.animateTo(if (shows) 1f else 0f, Motion.spec()) }
    val atOnce = animationsAreOff()
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            val slid = coordinates?.positionInRoot()?.x?.roundToInt()
            val place =
                scaffold.motionDataProvider[role].run {
                    if (transition.targetState[role] == PaneAdaptedValue.Hidden) originPosition else targetPosition
                }
            val moves = !isLookingAhead && transition.currentState != transition.targetState
            placeable.place(if (moves && slid != null) place.x - slid else 0, 0)
        }
    }.then(drawnOver).graphicsLayer {
        alpha =
            if (!atOnce) {
                shown.value
            } else if (shows) {
                1f
            } else {
                0f
            }
    }
}

// How much of the card's pane shows: one for the open card and for the placeholder that takes its place as it closes, so that
// each goes on from where the other was. The library's transition would give each its own, which stays at 0 with a card open when
// one was closed as it opened and another opened as that one closed.
internal class CardPaneFade {
    private var transition: Any? = null
    private var shown = Animatable(0f)

    // A new one as the screen comes back, with a card open or not.
    fun of(
        transition: Any,
        isShown: Boolean,
    ): Animatable<Float, AnimationVector1D> {
        if (this.transition !== transition) {
            this.transition = transition
            shown = Animatable(if (isShown) 1f else 0f)
        }
        return shown
    }
}
