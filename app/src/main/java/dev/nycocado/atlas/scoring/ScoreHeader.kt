package dev.nycocado.atlas.scoring

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.component.HeaderCollapse
import dev.nycocado.atlas.ui.component.TitleHeader
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke

@StringRes
internal fun GameStep.label() =
    when (this) {
        GameStep.Match -> R.string.step_match
        GameStep.Piles -> R.string.step_piles
        GameStep.Result -> R.string.step_result
    }

// The game's three steps, centered and joined by short lines; each one can be opened at any time. They stay when the
// header collapses: they are the way between the steps, and the flow's back stays one gesture away. A step before the
// current one is shown done. Where the row can't fit them, the lines between them give way first, and then (large text)
// a step wraps, and the line to it stays at the end of the row above.
@Composable
internal fun StepsRow(
    current: GameStep,
    onStep: (GameStep) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labels =
        GameStep.entries.map {
            // As the current one's, so that the row keeps its lines from step to step.
            val label = AtlasTypography.bodyMd.copy(fontWeight = FontWeight.Bold)
            measurer.measure(stringResource(it.label()), label, maxLines = 1).size.width
        }
    val links = labels.size - 1

    // For each line between two steps, with this many steps on the first row: all, or all but the last, which wraps.
    fun lineRoom(
        steps: Int,
        side: Dp,
        margin: Dp,
    ): Dp {
        val width = with(density) { labels.take(steps).sum().toDp() } + (StepDisc + Space.s2 + Space.s1 * 2) * steps
        return (maxWidth - side * 2 - width) / links - margin * 2
    }
    val steps = listOf(labels.size, links).firstOrNull { lineRoom(it, Space.s3, Space.s1) >= ShortestLink }
    val whole = steps == null || lineRoom(steps, Space.s5, Space.s2) >= FullLink
    val side = if (whole) Space.s5 else Space.s3
    val margin = if (whole) Space.s2 else Space.s1
    val link = if (whole) FullLink else minOf(lineRoom(steps, side, margin), FullLink)
    FlowRow(
        Modifier.fillMaxWidth().padding(start = side, end = side, bottom = Space.s2),
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        GameStep.entries.forEach { step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepItem(step, current) { onStep(step) }
                if (step != GameStep.entries.last()) {
                    Box(
                        Modifier
                            .padding(horizontal = margin)
                            .size(width = link, height = Stroke.sticker)
                            .background(AtlasTheme.colors.onInverseSurfaceVariant.copy(alpha = 0.7f), CircleShape),
                    )
                }
            }
        }
    }
}

private val StepDisc = 30.dp

// The line between two steps.
private val FullLink = Space.s5
private val ShortestLink = 6.dp

@Composable
private fun StepItem(
    step: GameStep,
    current: GameStep,
    onClick: () -> Unit,
) {
    val theme = AtlasTheme.colors
    val label = stringResource(step.label())
    val isCurrent = step == current
    val done = step.ordinal < current.ordinal
    val doneState = stringResource(R.string.step_done)
    val fill by animateColorAsState(
        when {
            isCurrent -> theme.highlight
            done -> theme.onInverseSurface
            else -> theme.inverseSurface
        },
        Motion.spec(),
        label = "step fill",
    )
    val edge by animateColorAsState(
        if (isCurrent) theme.highlight else theme.onInverseSurface,
        Motion.spec(),
        label = "edge",
    )
    val ink by animateColorAsState(if (isCurrent || done) theme.onHighlight else theme.onInverseSurface, Motion.spec())
    val text by animateColorAsState(
        if (isCurrent) theme.onInverseSurface else theme.onInverseSurfaceVariant,
        Motion.spec(),
        label = "label",
    )
    Row(
        Modifier
            .heightIn(min = Sizes.touchTarget)
            // As tall as the step, and past its sides, clear of its disc.
            .clickable(null, FocusRing(Dp.Infinity, sides = 5.dp, top = 0.dp), onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                selected = isCurrent
                if (done) stateDescription = doneState
                role = Role.Tab
                onClick { onClick().let { true } }
            }.padding(horizontal = Space.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        Box(
            Modifier
                .size(StepDisc)
                .background(fill, CircleShape)
                .border(Stroke.sticker, edge, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Image(
                    painterResource(R.drawable.ic_check),
                    null,
                    Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(ink),
                )
            } else {
                DiscNumber(step.ordinal + 1, ink)
            }
        }
        BasicText(
            label,
            style = AtlasTypography.bodyMd.copy(color = text, fontWeight = if (isCurrent) FontWeight.Bold else null),
        )
    }
}

@PreviewLightDark
@Composable
internal fun StepsHeaderPreview() =
    AtlasTheme {
        Column(
            Modifier.background(AtlasTheme.colors.surface).padding(bottom = Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            TitleHeader("New count", eyebrow = "Today's game · 2:32 PM", onBack = {}) { StepsRow(GameStep.Match) {} }
            TitleHeader("New count", eyebrow = "Today's game · 2:32 PM", onBack = {}) { StepsRow(GameStep.Result) {} }
            TitleHeader("New count", onBack = {
            }, collapse = remember { HeaderCollapse(initial = 1f) }) { StepsRow(GameStep.Piles) {} }
        }
    }
