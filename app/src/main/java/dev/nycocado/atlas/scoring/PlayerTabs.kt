package dev.nycocado.atlas.scoring

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.component.BlankCardImages
import dev.nycocado.atlas.ui.component.PlayerDisc
import dev.nycocado.atlas.ui.component.pointsText
import dev.nycocado.atlas.ui.component.signed
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke

// The most a player takes of the row.
private val TabWidth = 72.dp

// With the name and the score beside the disc.
private val FlatTabWidth = 124.dp

// The players on the Piles step, in the order they sit and in the header: each with the score so far, whose pile shows and
// the way to another's. A question mark is an answer missing there.
@Composable
internal fun PlayerTabs(
    piles: List<PlayerPile>,
    // The id of the player whose pile shows.
    shown: Int?,
    onPlayer: (id: Int) -> Unit,
    modifier: Modifier = Modifier,
    // For a window with little height: half as tall.
    flat: Boolean = false,
) = BoxWithConstraints(modifier.fillMaxWidth(), Alignment.Center) {
    val many = piles.size > 4
    val gap =
        when {
            maxWidth >= 600.dp -> 14.dp
            many -> 2.dp
            else -> Space.s1
        }
    val sides = if (many) 6.dp else Space.s3
    val share = (maxWidth - sides * 2 - gap * (piles.size - 1)) / piles.size.coerceAtLeast(1)
    val width = minOf(share, if (flat) FlatTabWidth else TabWidth)
    Row(
        Modifier.padding(start = sides, end = sides, top = 6.dp, bottom = if (flat) 10.dp else 14.dp),
        Arrangement.spacedBy(gap),
    ) {
        piles.forEach { PlayerTab(it, it.player.id == shown, many, flat, width) { onPlayer(it.player.id) } }
    }
}

@Composable
private fun PlayerTab(
    pile: PlayerPile,
    selected: Boolean,
    many: Boolean,
    flat: Boolean,
    width: Dp,
    onClick: () -> Unit,
) {
    val large = LocalDensity.current.fontScale >= LARGE_TEXT
    val disc = minOf(if (large && !flat) 52.dp else 44.dp, width)
    val score = pile.score?.let { LocalResources.current.pointsText(it) } ?: stringResource(R.string.no_score_yet)
    val missing = if (pile.missing.isEmpty()) null else stringResource(R.string.something_missing)
    val description = pile.entry.spoken(listOfNotNull(score, missing).joinToString())
    val modifier =
        Modifier
            .width(width)
            // Inside the header, which cuts what goes past it.
            .clickable(null, FocusRing(16.dp, sides = 1.dp, top = 5.dp, bottom = 7.dp), onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                this.selected = selected
                role = Role.Tab
                onClick { onClick().let { true } }
            }
    val token = @Composable {
        Box {
            PlayerDisc(pile.player.genePool, pile.entry.genePool?.image, disc, ringed = selected, onHeader = true)
            if (missing != null) {
                MissingMark(Modifier.align(Alignment.TopCenter).offset(x = MarkFromMiddle, y = (-5).dp))
            }
        }
    }
    if (flat) {
        Row(modifier.heightIn(min = 48.dp), Arrangement.spacedBy(Space.s3), Alignment.CenterVertically) {
            token()
            Column(Modifier.weight(1f)) { NameAndScore(pile, selected, many, TextAlign.Start) }
        }
    } else {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            token()
            Column(Modifier.padding(top = Space.s2)) { NameAndScore(pile, selected, many, TextAlign.Center) }
        }
    }
}

// The mark's middle is at the disc's edge.
private val MarkFromMiddle = 18.dp

@Composable
private fun NameAndScore(
    pile: PlayerPile,
    selected: Boolean,
    many: Boolean,
    align: TextAlign,
) {
    val theme = AtlasTheme.colors
    val ink by animateColorAsState(
        if (selected) theme.onInverseSurface else theme.onInverseSurfaceVariant,
        Motion.spec(),
        label = "name",
    )
    val style = AtlasTypography.labelSm
    // Large text grows it by a third at most: the row is shared by as many as 6, and the sheet has the whole name.
    val size = with(LocalDensity.current) { minOf(style.fontSize.toDp(), 16.dp) * (if (many) 11 / 12f else 1f) }
    with(LocalDensity.current) {
        BasicText(
            pile.player.name,
            Modifier.fillMaxWidth(),
            style =
                style.copy(
                    color = ink,
                    textAlign = align,
                    fontSize = size.toSp(),
                    lineHeight = (size * 4 / 3).toSp(),
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    BasicText(
        pile.score?.let { signed(it) } ?: NO_SCORE,
        Modifier.fillMaxWidth(),
        style = AtlasTypography.numeralSm.copy(color = theme.onInverseSurface, textAlign = align),
        maxLines = 1,
        softWrap = false,
    )
}

private const val NO_SCORE = "–"

@Composable
private fun MissingMark(modifier: Modifier) {
    val theme = AtlasTheme.colors
    val density = LocalDensity.current
    val large = density.fontScale >= LARGE_TEXT
    Box(
        modifier
            .size(if (large) 24.dp else 20.dp)
            .background(theme.highlight, CircleShape)
            .border(Stroke.thin, theme.onHighlight, CircleShape),
        Alignment.Center,
    ) {
        BasicText(
            "?",
            style =
                AtlasTypography.titleMd.copy(
                    color = theme.onHighlight,
                    fontSize = with(density) { (if (large) 16.dp else 13.dp).toSp() },
                    lineHeight = with(density) { (if (large) 20.dp else 16.dp).toSp() },
                ),
        )
    }
}

@PreviewLightDark
@Composable
internal fun PlayerTabsPreview() =
    AtlasTheme {
        BlankCardImages {
            Column(
                Modifier.background(AtlasTheme.colors.inverseSurface),
                Arrangement.spacedBy(Space.s3),
            ) {
                PlayerTabs(MissingSample, 0, {})
                PlayerTabs(SixPilesSample, 2, {})
                PlayerTabs(samplePiles(SamplePlayers.take(2), listOf("ice-age", null, null)), 1, {})
                PlayerTabs(SixPilesSample, 2, {}, flat = true)
            }
        }
    }
