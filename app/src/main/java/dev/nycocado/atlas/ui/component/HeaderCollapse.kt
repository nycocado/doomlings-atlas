package dev.nycocado.atlas.ui.component

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.theme.Motion

internal val CollapseDistance = 96.dp

// A header collapse for a screen with nothing beside its list, kept across recreation. It collapses only while the
// content can scroll on, so a page that fits keeps its header whole and a short overflow collapses it only that far.
@Composable
internal fun rememberHeaderCollapse(canScrollForward: () -> Boolean): HeaderCollapse {
    val distance = with(LocalDensity.current) { CollapseDistance.toPx() }
    return rememberSaveable(distance, saver = HeaderCollapse.saver(distance)) { HeaderCollapse(distance) }
        .also { it.canScrollForward = canScrollForward }
}

// Collapses the header as the list scrolls down and expands it once the list is back at the top. Handwritten:
// Material 3's collapsing app bars come with their own TopAppBar, and the design system is our own (ADR 0006).
@Stable
internal class HeaderCollapse(
    private val distance: Float,
    initial: Float = 0f,
    rail: Boolean = false,
) : NestedScrollConnection {
    private var collapsed by mutableFloatStateOf(initial)
    private var titleHeight = 0

    // The rail layout's header is a single row with nothing to collapse, so it neither collapses nor scrolls along.
    var rail by mutableStateOf(rail)
        private set

    companion object {
        // As a fraction, because the density can change before it is read back and the distance with it. With the layout
        // it was in, so a rotation out of the rail layout still counts as leaving it.
        fun saver(distance: Float) =
            listSaver<HeaderCollapse, Any>(
                { listOf(it.collapsed / it.distance, it.rail) },
                { HeaderCollapse(distance, (it[0] as Float).coerceIn(0f, 1f) * distance, it[1] as Boolean) },
            )
    }

    // Given before each frame's layout. The list scrolls without the header in the rail layout, so on leaving it the
    // header takes at once the state the stacked layout keeps: expanded only with the list at the top.
    fun layout(
        rail: Boolean,
        listAtTop: Boolean,
    ) {
        if (this.rail && !rail) collapsed = if (listAtTop) 0f else distance
        this.rail = rail
    }

    fun fraction() = if (rail) 0f else collapsed / distance

    // Whether the content can still scroll on: the header collapses only as far as it does. The compendium's grid
    // always can once it holds cards, so it keeps the default.
    var canScrollForward: () -> Boolean = { true }

    // Scrolling the list from code bypasses nested scrolling, so the header is expanded explicitly.
    suspend fun expand() = animate(collapsed, 0f, animationSpec = Motion.spec()) { value, _ -> collapsed = value }

    // The stacked header's title row, the part that collapses. Set by the header's layout, read in the same pass.
    internal fun measuredTitle(height: Int) {
        titleHeight = height
    }

    internal fun Modifier.collapsingTitle() = collapsing(::fraction) { titleHeight }

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (rail || available.y >= 0 || !canScrollForward()) return Offset.Zero
        val used = minOf(-available.y, distance - collapsed)
        collapsed += used
        return Offset(0f, -used)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (rail || available.y <= 0) return Offset.Zero
        val used = minOf(available.y, collapsed)
        collapsed -= used
        return Offset(0f, used)
    }

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity {
        // Content that took all the room the header gave keeps it as it is: springing open would hide its end again.
        if (!rail && collapsed > 0f && collapsed < distance && canScrollForward()) {
            val end = if (collapsed < distance / 2) 0f else distance
            animate(collapsed, end, animationSpec = Motion.spec()) { value, _ -> collapsed = value }
        }
        return Velocity.Zero
    }
}
