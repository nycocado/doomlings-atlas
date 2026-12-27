package dev.nycocado.atlas.compendium

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardSet
import dev.nycocado.atlas.ui.component.FadeDepth
import dev.nycocado.atlas.ui.component.TraitColorOptions
import dev.nycocado.atlas.ui.component.TraitGlyph
import dev.nycocado.atlas.ui.component.WholeWordsText
import dev.nycocado.atlas.ui.component.colorName
import dev.nycocado.atlas.ui.component.largestFitting
import dev.nycocado.atlas.ui.component.minLabelSize
import dev.nycocado.atlas.ui.component.scrollFade
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.FocusRingReach
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.endsTogetherInLargeText
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.focusInView
import dev.nycocado.atlas.ui.theme.sticker
import dev.nycocado.atlas.ui.theme.trait

@Composable
internal fun Filters(
    filter: CompendiumFilter,
    kinds: List<CardKind>,
    sets: List<CardSet>,
    onFilterChange: ((CompendiumFilter) -> CompendiumFilter) -> Unit,
    onSetsClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    Column(Modifier.fillMaxWidth()) {
        // The controls center on wide screens; the title below stays in line with the first column of cards.
        Column(Modifier.widthIn(max = MaxWidth.content).align(Alignment.CenterHorizontally)) {
            AnimatedVisibility(
                visible = filter.kind == CardKind.Trait,
                enter = fadeIn(Motion.spec()) + expandVertically(Motion.spec()),
                exit = fadeOut(Motion.spec()) + shrinkVertically(Motion.spec()),
            ) {
                ColorRow(filter.colors) { color -> onFilterChange { it.toggleColor(color) } }
            }
            KindSegments(kinds, filter.kind) { kind -> onFilterChange { it.copy(kind = kind) } }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = Space.s4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s2),
        ) {
            // The chip is measured first, so the title keeps what is left and the hint drops below it when that runs out.
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Space.s2),
                itemVerticalAlignment = Alignment.Bottom,
            ) {
                WholeWordsText(
                    stringResource(filter.kind.title),
                    AtlasTypography.titleLg.copy(color = theme.onSurface),
                    Modifier.semantics(mergeDescendants = true) { heading() },
                )
                AnimatedVisibility(
                    visible = filter.kind == CardKind.Trait && filter.colors.isEmpty(),
                    enter = fadeIn(Motion.spec()),
                    exit = fadeOut(Motion.spec()),
                ) {
                    BasicText(
                        stringResource(R.string.color_hint).endsTogetherInLargeText(),
                        Modifier.padding(bottom = 3.dp),
                        style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant).evenInLargeText(),
                    )
                }
            }
            // No set to offer while the cards load.
            if (sets.isNotEmpty()) {
                SetsChip(filter.sets.size, onClick = onSetsClick)
            }
        }
    }
}

@Composable
private fun ColorRow(
    chosen: Set<CardColor?>,
    onToggle: (CardColor?) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = Space.s4)) {
    // Narrower than their 64dp only when the row can't fit them, as beside a card on a foldable.
    val width = minOf(DiscWidth, maxWidth / TraitColorOptions.size)
    val labels = labelsThatFit(width - Space.s1)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        TraitColorOptions.forEach { color ->
            ColorDisc(color, color in chosen, labels, Modifier.width(width)) { onToggle(color) }
        }
    }
}

private val DiscWidth = 64.dp

// The one size of all the colors' names: the largest at which the longest fits in width.
@Composable
private fun labelsThatFit(width: Dp): TextStyle {
    val names = TraitColorOptions.map { stringResource(colorName(it)) }
    val measurer = rememberTextMeasurer(names.size)
    val room = with(LocalDensity.current) { width.toPx() }
    val least = minLabelSize
    val style = AtlasTypography.labelSm
    return remember(names, measurer, room, least) {
        val size =
            largestFitting(style.fontSize, least) { size ->
                names.all { measurer.measure(it, style.copy(fontSize = size)).size.width <= room }
            }
        style.copy(fontSize = size)
    }
}

@Composable
private fun ColorDisc(
    color: CardColor?,
    selected: Boolean,
    label: TextStyle,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val name = stringResource(colorName(color))
    // With no gap, as the next color starts right beside. Around a chosen one it clears the outline that has, even where it then
    // touches a chosen neighbor's: its own would be cut in three places. MdRadius would cut the ends of the longest name,
    // "Vermelho" on a narrow phone.
    val pastTheOutline = rememberUpdatedState(if (selected) 2.dp else 0.dp)
    val focusRing = FocusRing(16.dp, sides = 3.dp, top = 5.dp, bottom = 8.dp, more = pastTheOutline)
    Column(
        modifier
            .selectable(selected, null, focusRing, role = Role.Checkbox, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val ring by animateFloatAsState(
            if (selected) 1f else 0f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "ring",
        )
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 0.8f + 0.2f * ring
                        scaleY = 0.8f + 0.2f * ring
                        alpha = ring.coerceIn(0f, 1f)
                    }.border(Stroke.strong, theme.outline, CircleShape),
            )
            Box(
                Modifier.size(48.dp).sticker(CircleShape, theme.trait(color).fill, theme.outline),
                contentAlignment = Alignment.Center,
            ) { TraitGlyph(color, theme.trait(color).onFill) }
        }
        BasicText(name, style = label.copy(color = theme.onSurface), maxLines = 1, softWrap = false)
    }
}

private val CardKind.label: Int
    @StringRes get() =
        when (this) {
            CardKind.Trait -> R.string.kind_traits
            CardKind.Age -> R.string.kind_ages
            CardKind.Catastrophe -> R.string.kind_catastrophes
            CardKind.GenePool -> R.string.kind_gene_pools
            CardKind.MeaningOfLife -> R.string.kind_meanings_of_life
            CardKind.Treasure -> R.string.kind_treasures
            CardKind.Trinket -> R.string.kind_trinkets
            CardKind.Merchant -> R.string.kind_merchants
        }

private val CardKind.title: Int
    @StringRes get() =
        when (this) {
            CardKind.Trait -> R.string.all_traits
            CardKind.Age -> R.string.all_ages
            CardKind.Catastrophe -> R.string.all_catastrophes
            CardKind.GenePool -> R.string.all_gene_pools
            CardKind.MeaningOfLife -> R.string.all_meanings_of_life
            CardKind.Treasure -> R.string.all_treasures
            CardKind.Trinket -> R.string.all_trinkets
            CardKind.Merchant -> R.string.all_merchants
        }

// A row that scrolls, with eight kinds that never fit a phone; with room to spare they center.
@Composable
private fun KindSegments(
    kinds: List<CardKind>,
    selected: CardKind,
    onSelect: (CardKind) -> Unit,
) {
    val theme = AtlasTheme.colors
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .sticker(CircleShape, theme.surfaceSticker, theme.outline, stroke = Stroke.sticker)
            .padding(horizontal = Space.s1),
    ) {
        // The row's own state, not a BringIntoViewRequester: that request goes on to the compendium's grid, which would
        // jump each time the filters come back into it. Only the player's pick animates (docs/design.md, Motion).
        var shownKind by remember { mutableStateOf(selected) }
        val start = segmentStart(selected)
        val row = rememberLazyListState(kinds.indexOf(selected).coerceAtLeast(0), -start)
        LaunchedEffect(selected, kinds, maxWidth, start) {
            val picked = selected != shownKind
            shownKind = selected
            kinds.indexOf(selected).takeIf { it >= 0 }?.let {
                if (picked) row.animateScrollToItem(it, -start) else row.scrollToItem(it, -start)
            }
        }
        // The one that takes the focus stops clear of the fade.
        val clear = FadeDepth - FocusRingReach
        CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(clear, clear)) {
            LazyRow(
                Modifier
                    .fillMaxWidth()
                    // A segment scrolled halfway out is cut along the track's rounded end.
                    .clip(CircleShape)
                    .scrollFade(row, Orientation.Horizontal)
                    .selectableGroup(),
                state = row,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                items(kinds, key = { it }) { kind ->
                    val active = kind == selected
                    val textColor by animateColorAsState(
                        if (active) theme.onPrimary else theme.onSurface,
                        Motion.spec(),
                        label = "segment text",
                    )
                    val fill by animateColorAsState(
                        if (active) theme.primary else Color.Transparent,
                        Motion.spec(),
                        label = "segment fill",
                    )
                    Box(
                        Modifier
                            // Taller than the selected segment's 40dp, up to the minimum touch target.
                            .heightIn(min = Sizes.touchTarget)
                            // Drawn, so it follows the segment's height with large text.
                            .drawBehind {
                                val inset = Space.s1.toPx()
                                val height = size.height - inset * 2
                                drawRoundRect(
                                    fill,
                                    Offset(0f, inset),
                                    Size(size.width, height),
                                    CornerRadius(height / 2),
                                )
                            }.selectable(
                                active,
                                null,
                                // On the edge of what is drawn.
                                FocusRing(Dp.Infinity, sides = 0.dp, top = -Space.s1),
                                role = Role.RadioButton,
                            ) { onSelect(kind) }
                            .padding(horizontal = Space.s4),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            stringResource(kind.label),
                            style = AtlasTypography.labelLg.copy(color = textColor),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// How far into the row the chosen segment stops, in pixels: past the fade, with the end of the one before it in view. One
// too long for that stops nearer the start, so that its own end is out of the fade too, or in the middle.
@Composable
private fun BoxWithConstraintsScope.segmentStart(kind: CardKind): Int {
    val label = rememberTextMeasurer().measure(stringResource(kind.label), AtlasTypography.labelLg, maxLines = 1)
    return with(LocalDensity.current) {
        val room = constraints.maxWidth - label.size.width - (Space.s4 * 2).roundToPx()
        minOf((FadeDepth + Space.s6).roundToPx(), maxOf(room - FadeDepth.roundToPx(), room / 2)).coerceAtLeast(0)
    }
}

@PreviewLightDark
@Composable
internal fun FiltersPreview() = FiltersSample(CompendiumFilter())

@PreviewLightDark
@Composable
internal fun FiltersGreenPreview() = FiltersSample(CompendiumFilter(colors = setOf(CardColor.Green)))

@PreviewLightDark
@Composable
internal fun FiltersTwoColorsPreview() =
    FiltersSample(CompendiumFilter(colors = setOf(CardColor.Blue, CardColor.Green)))

@PreviewLightDark
@Composable
internal fun FiltersAgesPreview() = FiltersSample(CompendiumFilter(kind = CardKind.Age))

@PreviewLightDark
@Composable
internal fun FiltersLongTitlePreview() = FiltersSample(CompendiumFilter(kind = CardKind.Catastrophe), SampleSets)

// Only some kinds offered, as with Classic alone.
@PreviewLightDark
@Composable
internal fun KindSegmentsClassicPreview() =
    AtlasTheme {
        Box(Modifier.background(AtlasTheme.colors.surface).padding(Space.s4)) {
            KindSegments(
                listOf(CardKind.Trait, CardKind.Age, CardKind.Catastrophe, CardKind.GenePool),
                CardKind.GenePool,
            ) {}
        }
    }

@PreviewLightDark
@Composable
internal fun ColorDiscPreview() =
    AtlasTheme {
        Row(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            horizontalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            ColorDisc(CardColor.Blue, selected = false, AtlasTypography.labelSm, Modifier.width(DiscWidth)) {}
            ColorDisc(CardColor.Green, selected = true, AtlasTypography.labelSm, Modifier.width(DiscWidth)) {}
        }
    }

@PreviewLightDark
@Composable
internal fun KindSegmentsPreview() =
    AtlasTheme {
        Column(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            CardKind.entries.forEach { KindSegments(CardKind.entries, it) {} }
        }
    }

@PreviewLightDark
@Composable
internal fun FiltersSetsChosenPreview() =
    FiltersSample(CompendiumFilter(sets = setOf("castle-glass", "mokoko-village")), SampleSets)

@Composable
private fun FiltersSample(
    filter: CompendiumFilter,
    sets: List<CardSet> = emptyList(),
) = AtlasTheme {
    Box(Modifier.background(AtlasTheme.colors.surface).padding(Space.s4)) {
        Filters(filter, CardKind.entries, sets, {}, {})
    }
}
