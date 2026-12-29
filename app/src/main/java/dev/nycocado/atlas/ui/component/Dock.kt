package dev.nycocado.atlas.ui.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import dev.nycocado.atlas.CompendiumKey
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ScoreKey
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// The dock's places in their order, the only list of them. A place becomes a tab once it has a screen.
enum class DockTab(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    // null while it is coming soon.
    val screen: NavKey?,
) {
    Cards(R.string.dock_cards, R.drawable.ic_dock_cards, CompendiumKey),
    Score(R.string.dock_score, R.drawable.ic_dock_score, ScoreKey),
    Scanner(R.string.dock_scanner, R.drawable.ic_dock_scanner, screen = null),
    Tutorial(R.string.dock_tutorial, R.drawable.ic_dock_tutorial, screen = null),
}

internal val TabsWithScreen = DockTab.entries.filter { it.screen != null }

// Set by the app around its screens: the dock of the screen leaving and the dock of the screen arriving are one shared
// element, so it stays put while the screens crossfade under it.
val LocalDockTransition = compositionLocalOf<SharedTransitionScope?> { null }

@Composable
private fun Modifier.sharedDock(): Modifier {
    val scope = LocalDockTransition.current ?: return this
    return with(scope) {
        sharedElement(rememberSharedContentState("dock"), LocalNavAnimatedContentScope.current)
    }
}

// How a rail spends the room it has, from the header to what is below the rail. What is missing comes from the margin
// outside it first, which is what the rail leaves of the room, then from the gaps and then from its own padding. The items
// never give anything.
private class RailFit(
    room: Dp,
    items: Int,
) {
    private val spare = room - RailLeast * 2 - Sizes.touchTarget * items

    val gap = ((spare - Space.s2 * 2) / (items - 1).coerceAtLeast(1)).coerceIn(0.dp, Space.s3)
    val padding = ((spare - gap * (items - 1)) / 2).coerceIn(RailLeast, Space.s2)

    val fits get() = spare >= RailLeast * 2
}

// Around the items inside the rail, and around the rail.
private val RailLeast = Space.s1

// highlight is where the highlight sits, as the position of a tab (0 on Cards, 1 on Score), between them while it slides.
// The places that aren't in tabs are disabled.
@Composable
fun Dock(
    highlight: Float,
    tabs: List<DockTab>,
    onTabClick: (DockTab) -> Unit,
    modifier: Modifier = Modifier,
    // The height there is for the dock as a rail, its margins included; null for a bar. The rail shows icons only: labels
    // go to semantics. Where not all of them fit, what is coming soon leaves it.
    railRoom: Dp? = null,
) {
    val theme = AtlasTheme.colors
    val vertical = railRoom != null
    val shown = if (railRoom == null || RailFit(railRoom, DockTab.entries.size).fits) DockTab.entries else tabs
    val fit = railRoom?.let { RailFit(it, shown.size) }
    val place = shown.placeOf(highlight)
    Box(
        modifier
            .sharedDock()
            .then(
                if (vertical) {
                    Modifier.width(Sizes.dock)
                } else {
                    Modifier.widthIn(max = MaxWidth.compact).fillMaxWidth().height(Sizes.dock)
                },
            ).background(theme.inverseSurface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        DockItems(
            place,
            fit?.gap,
            if (fit != null) {
                Modifier.padding(vertical = fit.padding)
            } else {
                // Past the last item the arrow would go up to whatever is at the right of the header.
                Modifier
                    .focusProperties {
                        onExit =
                            { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() }
                    }.focusGroup()
                    .fillMaxWidth()
                    .padding(horizontal = Space.s2)
            },
        ) {
            shown.forEachIndexed { i, tab ->
                val selected = (1 - abs(place - i)).coerceIn(0f, 1f)
                DockItem(tab, selected, vertical, if (tab in tabs) ({ onTabClick(tab) }) else null)
            }
        }
    }
}

// Where the highlight sits among the items shown, which leave gaps where a rail has no room for what is coming soon.
private fun List<DockTab>.placeOf(highlight: Float): Float {
    val from = indexOfLast { it.ordinal <= highlight }.coerceAtLeast(0)
    val to = indexOfFirst { it.ordinal >= highlight }.takeIf { it >= 0 } ?: lastIndex
    if (to <= from) return from.toFloat()
    val start = this[from].ordinal
    return from + (highlight - start) / (this[to].ordinal - start)
}

// Lays the items out, spread across the bar or stacked on the rail, and slides the highlight between the two items
// around its position, taking their bounds as they are now: an item's label grows as the highlight arrives.
@Composable
private fun DockItems(
    highlight: Float,
    // Between the items of a rail; null for a bar.
    railGap: Dp?,
    modifier: Modifier,
    items: @Composable () -> Unit,
) {
    val vertical = railGap != null
    val color = AtlasTheme.colors.highlight
    Layout(
        content = {
            Box(Modifier.background(color, CircleShape))
            items()
        },
        modifier = modifier,
    ) { measurables, constraints ->
        // The open item has what the others leave: its label shrinks to fit there. That is nothing when the bar takes the place of
        // the rail, or the other way round, as the screens change: for some frames it is as narrow as the rail.
        val room = (constraints.maxWidth - Sizes.touchTarget.roundToPx() * (measurables.size - 2)).coerceAtLeast(0)
        val loose =
            constraints.copy(
                minWidth = 0,
                maxWidth = if (vertical) constraints.maxWidth else room,
                minHeight = 0,
            )
        val placeables = measurables.drop(1).map { it.measure(loose) }
        val gap = railGap?.roundToPx() ?: 0
        val width =
            if (vertical) {
                placeables.maxOf { it.width }
            } else {
                constraints.maxWidth.takeIf { it != Constraints.Infinity }
                    ?: placeables.sumOf { it.width }
            }
        val height =
            if (vertical) {
                placeables.sumOf {
                    it.height
                } + gap * (placeables.size - 1)
            } else {
                placeables.maxOf { it.height }
            }
        // SpaceAround across the bar.
        val positions =
            if (vertical) {
                placeables.runningFold(0) { y, it -> y + it.height + gap }.dropLast(1).map {
                    (
                        width -
                            placeables[0].width
                    ) /
                        2 to
                        it
                }
            } else {
                val space = (width - placeables.sumOf { it.width }).toFloat() / placeables.size
                var x = space / 2
                placeables.map { p -> (x.roundToInt() to (height - p.height) / 2).also { x += p.width + space } }
            }
        val from = floor(highlight).toInt().coerceIn(placeables.indices)
        val to = ceil(highlight).toInt().coerceIn(placeables.indices)
        val fraction = highlight - floor(highlight)

        fun bound(
            i: Int,
            start: Boolean,
            vertical: Boolean,
        ) = if (vertical) {
            positions[i].second + if (start) 0 else placeables[i].height
        } else {
            positions[i].first + if (start) 0 else placeables[i].width
        }
        val start =
            lerp(
                bound(from, true, vertical).toFloat(),
                bound(to, true, vertical).toFloat(),
                fraction,
            ).roundToInt()
        val end =
            lerp(
                bound(from, false, vertical).toFloat(),
                bound(to, false, vertical).toFloat(),
                fraction,
            ).roundToInt()
        val pill =
            measurables[0].measure(
                if (vertical) {
                    Constraints.fixed(placeables[from].width, end - start)
                } else {
                    Constraints.fixed(end - start, placeables[from].height)
                },
            )
        layout(width, height) {
            if (vertical) pill.place(positions[from].first, start) else pill.place(start, positions[from].second)
            placeables.forEachIndexed { i, it -> it.place(positions[i].first, positions[i].second) }
        }
    }
}

// selected runs from 0 to 1 as the highlight arrives: the icon takes the highlight's ink and, on the bar, the label
// opens beside it. A place without a screen yet, or with its feature flag off, has no onClick.
@Composable
private fun DockItem(
    tab: DockTab,
    selected: Float,
    vertical: Boolean,
    onClick: (() -> Unit)?,
) {
    val theme = AtlasTheme.colors
    val label = stringResource(tab.label)
    val comingSoon = stringResource(R.string.coming_soon, label)
    val content = lerp(theme.onInverseSurface, theme.onHighlight, selected)
    val closedSide = (Sizes.touchTarget - Sizes.icon) / 2
    val side = if (vertical) closedSide else lerp(closedSide, Space.s4, selected)
    Row(
        Modifier
            .height(Sizes.touchTarget)
            .then(if (onClick != null) Modifier.clickable(null, FocusRing.inside(), onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                if (onClick != null) {
                    contentDescription = label
                    this.selected = selected > 0.5f
                    role = Role.Tab
                    onClick { onClick().let { true } }
                } else {
                    contentDescription = comingSoon
                    disabled()
                }
            }.padding(horizontal = side),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(tab.icon),
            null,
            Modifier.size(Sizes.icon),
            colorFilter =
                ColorFilter.tint(
                    if (onClick ==
                        null
                    ) {
                        theme.onInverseSurface.copy(alpha = 0.38f)
                    } else {
                        content
                    },
                ),
        )
        if (!vertical && selected > 0f) {
            BasicText(
                label,
                Modifier
                    .padding(start = Space.s2 * selected)
                    .alpha(selected)
                    .layout { measurable, constraints ->
                        // The room of the open label from the start, so that it keeps one size as it opens.
                        val stillToOpen = (Space.s4 - side) * 2 + Space.s2 * (1 - selected)
                        val room = (constraints.maxWidth - stillToOpen.roundToPx()).coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = room))
                        layout((placeable.width * selected).roundToInt(), placeable.height) { placeable.place(0, 0) }
                    },
                style = AtlasTypography.labelLg.copy(color = content),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize =
                    TextAutoSize.StepBased(
                        minFontSize = minLabelSize,
                        maxFontSize = AtlasTypography.labelLg.fontSize,
                    ),
            )
        }
    }
}

// The bar as wide as the frame leaves it: each tab open, and halfway from one to the other.
@PreviewLightDark
@Composable
internal fun DockPreview() =
    AtlasTheme {
        androidx.compose.foundation.layout.Column(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            Dock(0f, TabsWithScreen, {})
            Dock(0.5f, TabsWithScreen, {})
            Dock(1f, TabsWithScreen, {})
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s4)) {
                Dock(0f, TabsWithScreen, {}, railRoom = Dp.Infinity)
                Dock(1f, TabsWithScreen, {}, railRoom = Dp.Infinity)
            }
        }
    }

// The Score tab with its feature flag off, as release builds show it.
@PreviewLightDark
@Composable
internal fun DockScoreDisabledPreview() =
    AtlasTheme {
        Row(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            Dock(0f, listOf(DockTab.Cards), {}, Modifier.weight(1f))
            Dock(0f, listOf(DockTab.Cards), {}, railRoom = Dp.Infinity)
        }
    }
