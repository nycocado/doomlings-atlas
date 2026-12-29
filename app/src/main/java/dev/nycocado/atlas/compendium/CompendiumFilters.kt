package dev.nycocado.atlas.compendium

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardSet
import dev.nycocado.atlas.ui.component.ColorDisc
import dev.nycocado.atlas.ui.component.ColorDiscWidth
import dev.nycocado.atlas.ui.component.Segment
import dev.nycocado.atlas.ui.component.TraitColorOptions
import dev.nycocado.atlas.ui.component.WholeWordsText
import dev.nycocado.atlas.ui.component.colorNamesThatFit
import dev.nycocado.atlas.ui.component.marginFade
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRingReach
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.endsTogetherInLargeText
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.focusInView
import dev.nycocado.atlas.ui.theme.sticker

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
        AnimatedVisibility(
            visible = filter.kind == CardKind.Trait,
            Modifier.widthIn(max = MaxWidth.content).align(Alignment.CenterHorizontally),
            enter = fadeIn(Motion.spec()) + expandVertically(Motion.spec()),
            exit = fadeOut(Motion.spec()) + shrinkVertically(Motion.spec()),
        ) {
            ColorRow(filter.colors) { color -> onFilterChange { it.toggleColor(color) } }
        }
        KindSegments(kinds, filter.kind) { kind -> onFilterChange { it.copy(kind = kind) } }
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
    val width = minOf(ColorDiscWidth, maxWidth / TraitColorOptions.size)
    val labels = colorNamesThatFit(width - Space.s1, TraitColorOptions)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        TraitColorOptions.forEach { color ->
            ColorDisc(color, color in chosen, labels, Modifier.width(width)) { onToggle(color) }
        }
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

// The list's own side margins, which the row of kinds scrolls over.
private val ListMargin = GridSidePadding + CardMargin

// Around the segments, inside the track's ends.
private val TrackEnd = Space.s1
private val SegmentGap = 6.dp

// The track is as long as its segments and scrolls whole, from one edge of the list to the other. Few segments center in one as
// wide as the colors above.
@Composable
private fun KindSegments(
    kinds: List<CardKind>,
    selected: CardKind,
    onSelect: (CardKind) -> Unit,
) {
    val theme = AtlasTheme.colors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stop = segmentStop(kinds, selected)
        // The row's own state, not a BringIntoViewRequester: that request goes on to the compendium's grid, which would
        // jump each time the filters come back into it. A new one, already at its place, when the row changes: only the
        // player's pick animates (docs/design.md, Motion).
        val row = remember(kinds, maxWidth, LocalDensity.current) { ScrollState(stop) }
        var shownKind by remember(row) { mutableStateOf(selected) }
        LaunchedEffect(row, selected) {
            if (selected != shownKind) {
                shownKind = selected
                // Past its end it would hit it at speed.
                row.animateScrollTo(stop.coerceAtMost(row.maxValue), Motion.spec())
            }
        }
        val least = minOf(maxWidth, MaxWidth.content)
        // The one that takes the focus stops clear of the fade, with its ring, which is inside it.
        val clear = ListMargin - FocusRingReach
        CompositionLocalProvider(LocalBringIntoViewSpec provides focusInView(clear, clear)) {
            Box(
                Modifier
                    .overTheMargins()
                    .marginFade(row, ListMargin)
                    .horizontalScroll(row)
                    .padding(horizontal = ListMargin, vertical = OutlineRoom),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .selectableGroup()
                        .widthIn(min = least)
                        .sticker(CircleShape, theme.surfaceSticker, theme.outline, stroke = Stroke.sticker)
                        .padding(horizontal = TrackEnd),
                    horizontalArrangement = Arrangement.spacedBy(SegmentGap, Alignment.CenterHorizontally),
                ) {
                    kinds.forEach { kind -> Segment(stringResource(kind.label), kind == selected) { onSelect(kind) } }
                }
            }
        }
    }
}

// For the outer half of the line that covers a sticker's edge, which the fade's layer would cut.
private val OutlineRoom = 1.dp

// Compose has no negative padding: as wide as the list, in a place that keeps clear of its margins. The scroll hands that width on
// as the least of what is inside, where a track that fits centers.
private fun Modifier.overTheMargins() =
    layout { measurable, constraints ->
        val margin = ListMargin.roundToPx()
        val room = OutlineRoom.roundToPx()
        val width = constraints.maxWidth + margin * 2
        val row = measurable.measure(constraints.offset(vertical = room * 2).copy(minWidth = width, maxWidth = width))
        layout(row.width - margin * 2, row.height - room * 2) { row.place(-margin, -room) }
    }

// How far the row is scrolled for the chosen segment, in pixels: clear of the margin, with the end of the one before it in view.
// One too long for that stops nearer the start, so that its own end is clear too, or in the middle. The row itself stops at its
// end.
@Composable
private fun BoxWithConstraintsScope.segmentStop(
    kinds: List<CardKind>,
    selected: CardKind,
): Int {
    val measurer = rememberTextMeasurer(kinds.size)
    val labels =
        kinds.map {
            measurer
                .measure(
                    stringResource(it.label),
                    AtlasTypography.labelLg,
                    maxLines = 1,
                ).size.width
        }
    // None when an update takes away every set the player had chosen.
    if (kinds.isEmpty()) return 0
    val chosen = kinds.indexOf(selected).coerceAtLeast(0)
    return with(LocalDensity.current) {
        val sides = Space.s4.roundToPx() * 2
        val before = labels.take(chosen).sumOf { it + sides + SegmentGap.roundToPx() }
        val room = constraints.maxWidth - TrackEnd.roundToPx() * 2 - labels[chosen] - sides
        val lead = minOf((Space.s6 * 2).roundToPx(), maxOf(room - Space.s6.roundToPx(), room / 2)).coerceAtLeast(0)
        (before - lead).coerceAtLeast(0)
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
        Box(Modifier.background(AtlasTheme.colors.surface).padding(horizontal = ListMargin, vertical = Space.s4)) {
            KindSegments(
                listOf(CardKind.Trait, CardKind.Age, CardKind.Catastrophe, CardKind.GenePool),
                CardKind.GenePool,
            ) {}
        }
    }

@PreviewLightDark
@Composable
internal fun KindSegmentsPreview() =
    AtlasTheme {
        Column(
            Modifier.background(AtlasTheme.colors.surface).padding(horizontal = ListMargin, vertical = Space.s4),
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
    Box(Modifier.background(AtlasTheme.colors.surface).padding(horizontal = ListMargin, vertical = Space.s4)) {
        Filters(filter, CardKind.entries, sets, {}, {})
    }
}
