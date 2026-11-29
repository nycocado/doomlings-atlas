package dev.nycocado.atlas.scoring

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.ui.component.describedButton
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.pressSink
import dev.nycocado.atlas.ui.theme.sinkingSticker

// A catastrophe as the game shows it: its name and first effect in the card language.
data class NamedCatastrophe(
    val id: String,
    val name: String,
    val image: String,
    val effect: String? = null,
)

data class PlayerEntry(
    val player: SavedPlayer,
    // null when the card isn't in the data: the player keeps a plain token, to be edited or removed.
    val genePool: GenePool?,
)

// The big forward button of the scoring screens: a sunset-sea pill with the label in display type and a chevron (or
// another icon) after it.
@Composable
internal fun ForwardButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_back,
    enabled: Boolean = true,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.stickerLg)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .describedButton(label, interactions, shape = CircleShape, enabled = enabled, onClick = onClick),
    ) {
        Row(
            Modifier
                .matchParentSize()
                .sinkingSticker(
                    sink,
                    CircleShape,
                    if (enabled) theme.sunsetSea else theme.surfaceSunk,
                    theme.outline,
                    if (enabled) Shadow.stickerLg else 0.dp,
                ).padding(horizontal = Space.s5),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = if (enabled) theme.onSunset else theme.onSurfaceVariant
            BasicText(
                label,
                style = AtlasTypography.titleLg.copy(color = ink, fontSize = 21.sp, textAlign = TextAlign.Center),
            )
            Image(
                painterResource(icon),
                null,
                Modifier.size(18.dp).rotate(if (icon == R.drawable.ic_back) 180f else 0f),
                colorFilter = ColorFilter.tint(ink),
            )
        }
    }
}

// The outlined pill under a forward button, for the other way out.
@Composable
internal fun QuietButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val sink = pressSink(interactions, Shadow.sticker)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .describedButton(label, interactions, shape = CircleShape, onClick = onClick),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .sinkingSticker(sink, CircleShape, theme.surfaceSticker, theme.outline, Shadow.sticker),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                label,
                Modifier.padding(horizontal = Space.s4),
                style = AtlasTypography.labelLg.copy(color = theme.onSurface, textAlign = TextAlign.Center),
            )
        }
    }
}

// A section's title, with a hint on the right on its baseline.
@Composable
internal fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    small: Boolean = false,
) {
    val theme = AtlasTheme.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
        BasicText(
            title,
            Modifier
                .weight(1f)
                .alignByBaseline()
                .semantics { heading() },
            style =
                if (small) {
                    AtlasTypography.titleMd.copy(color = theme.onSurface, fontSize = 17.sp)
                } else {
                    AtlasTypography.titleLg.copy(color = theme.onSurface)
                },
        )
        if (hint != null) {
            BasicText(
                hint,
                Modifier.alignByBaseline(),
                style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant, fontSize = 14.sp),
            )
        }
    }
}

// A line of fine print with an info glyph: what the count covers.
@Composable
internal fun InfoLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(
            painterResource(R.drawable.ic_info_circle),
            null,
            Modifier.padding(top = 1.dp).size(16.dp),
            colorFilter = ColorFilter.tint(theme.onSurfaceVariant),
        )
        BasicText(text, style = AtlasTypography.bodySm.copy(color = theme.onSurfaceVariant, fontSize = 14.sp))
    }
}

// A dashed rule between the parts of a sticker.
@Composable
internal fun DashedRule(modifier: Modifier = Modifier) {
    val color = AtlasTheme.colors.outlineSoft
    Box(
        modifier.fillMaxWidth().height(Stroke.thin).drawBehind {
            drawLine(
                color,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                size.height,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
        },
    )
}

// The sticker label of the catastrophe that ends the game, tilted.
@Composable
internal fun WorldsEndBadge(
    text: String,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    tilt: Float = 3f,
) {
    val theme = AtlasTheme.colors
    BasicText(
        text.uppercase(),
        modifier
            .rotate(tilt)
            .sinkingSticker(0.dp, CircleShape, theme.highlight, theme.outline, if (small) 0.dp else 2.dp)
            .padding(horizontal = if (small) 6.dp else Space.s3, vertical = if (small) 1.dp else 3.dp),
        style =
            AtlasTypography.labelSm.copy(
                color = theme.onHighlight,
                fontSize = if (small) 9.sp else 12.sp,
                lineHeight = if (small) 12.sp else 16.sp,
                letterSpacing = 0.06.em,
            ),
        maxLines = 1,
        softWrap = false,
    )
}

// An empty place for a card: a dashed outline with a plus.
@Composable
internal fun EmptyCardPlace(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    Box(
        modifier
            .size(width, height)
            .background(theme.surfaceSunk, ThumbShape)
            .drawBehind {
                val stroke = Stroke.sticker.toPx()
                drawRoundRect(
                    theme.onSurfaceVariant,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size =
                        androidx.compose.ui.geometry
                            .Size(size.width - stroke, size.height - stroke),
                    cornerRadius =
                        androidx.compose.ui.geometry
                            .CornerRadius(8.dp.toPx()),
                    style =
                        androidx.compose.ui.graphics.drawscope.Stroke(
                            stroke,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
                        ),
                )
                val arm = 7.dp.toPx()
                listOf(Offset(arm, 0f), Offset(0f, arm)).forEach {
                    drawLine(theme.onSurfaceVariant, center - it, center + it, 2.dp.toPx())
                }
            },
    )
}

@PreviewLightDark
@Composable
internal fun ScorePartsPreview() =
    AtlasTheme {
        androidx.compose.foundation.layout.Column(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s5),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            SectionTitle("Catastrophes, in order", hint = "the 3rd ends it")
            ForwardButton("Build the piles", {})
            ForwardButton("Add", {}, icon = R.drawable.ic_check, enabled = false)
            QuietButton("End it and start another", {})
            DashedRule()
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EmptyCardPlace(52.dp, 72.dp)
                WorldsEndBadge("World's End")
                WorldsEndBadge("World's End", small = true, tilt = -4f)
            }
            InfoLine("The count covers the Classic set.")
        }
    }
