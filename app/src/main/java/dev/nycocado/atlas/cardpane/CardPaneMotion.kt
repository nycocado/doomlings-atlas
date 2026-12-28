package dev.nycocado.atlas.cardpane

import androidx.compose.animation.core.animateFloat
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.navigation3.LocalListDetailSceneScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import dev.nycocado.atlas.ui.theme.Motion
import kotlin.math.roundToInt

// Beside the list, the card's pane fades in and out where it is. The library slides a pane whose card is gone from the back
// stack out of the window, and takes no other way out for it, so this puts the pane back at each frame: also when another
// card opens before the slide has ended. drawnOver goes around what fades, at its place.
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun Modifier.fadesInPlace(drawnOver: Modifier = Modifier): Modifier {
    // None where the card fills the window.
    val scaffold = LocalListDetailSceneScope.current?.scaffoldTransitionScope ?: return this
    val role = ListDetailPaneScaffoldRole.Detail
    val transition = scaffold.scaffoldStateTransition
    val shown by transition.animateFloat({ Motion.spec() }) { if (it[role] == PaneAdaptedValue.Hidden) 0f else 1f }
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
    }.then(drawnOver).graphicsLayer { alpha = shown }
}
