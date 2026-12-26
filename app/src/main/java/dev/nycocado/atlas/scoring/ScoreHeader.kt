package dev.nycocado.atlas.scoring

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
// current one is shown done. When the row can't fit them (large text), a step wraps with its line.
@Composable
internal fun StepsRow(
    current: GameStep,
    onStep: (GameStep) -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = Space.s5, end = Space.s5, bottom = Space.s2),
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        GameStep.entries.forEach { step ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step.ordinal > 0) {
                    Box(
                        Modifier
                            .padding(horizontal = Space.s2)
                            .size(width = Space.s5, height = Stroke.sticker)
                            .background(AtlasTheme.colors.onInverseSurfaceVariant.copy(alpha = 0.7f), CircleShape),
                    )
                }
                StepItem(step, current) { onStep(step) }
            }
        }
    }
}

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
                .size(30.dp)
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
                BasicText("${step.ordinal + 1}", style = AtlasTypography.titleMd.copy(color = ink))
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
