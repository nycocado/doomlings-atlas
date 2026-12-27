package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.R
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.FocusRing
import dev.nycocado.atlas.ui.theme.MdRadius
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.endsTogetherInLargeText
import dev.nycocado.atlas.ui.theme.evenInLargeText
import dev.nycocado.atlas.ui.theme.sticker

@Composable
fun UnofficialFooter(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = AtlasTheme.colors
    BasicText(
        stringResource(R.string.unofficial_notice),
        modifier
            .clickable(
                null,
                // As wide as the page, where its sentence takes two lines.
                FocusRing.inside(MdRadius),
                onClickLabel = stringResource(R.string.about),
                onClick = onClick,
            ).heightIn(min = Sizes.touchTarget)
            .wrapContentHeight()
            .padding(horizontal = Space.s4, vertical = Space.s2),
        style =
            AtlasTypography.bodySm.copy(
                color = theme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                textDecoration = TextDecoration.Underline,
                // Balanced, or a language's last word is left alone on a second line.
                lineBreak = LineBreak.Heading,
            ),
    )
}

@Composable
fun UnofficialSticker(
    modifier: Modifier = Modifier,
    // Where the sticker may not fit: it stays whole and its text scrolls inside.
    scroll: ScrollState? = null,
) {
    val theme = AtlasTheme.colors
    val scrolling = scroll?.let { Modifier.scrollFade(it, Orientation.Vertical).verticalScroll(it) } ?: Modifier
    Column(
        modifier
            .fillMaxWidth()
            .then(scroll?.let { Modifier.scrollsWithTheKeyboard(it, FocusRing.around(MdRadius)) } ?: Modifier)
            .sticker(Radius.md, theme.surfaceSticker, theme.outline, shadow = Shadow.stickerLg)
            .then(scrolling)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        BasicText(
            stringResource(R.string.unofficial_label).uppercase(),
            Modifier
                .sticker(CircleShape, theme.highlight, theme.outline)
                .padding(horizontal = Space.s3, vertical = Space.s1),
            style = AtlasTypography.labelSm.copy(color = theme.onHighlight),
        )
        BasicText(
            stringResource(R.string.unofficial_notice),
            style = AtlasTypography.bodyLg.copy(color = theme.onSurface, lineBreak = LineBreak.Heading),
        )
        BasicText(
            stringResource(R.string.unofficial_explanation).endsTogetherInLargeText(),
            style = AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant).evenInLargeText(),
        )
    }
}

@PreviewLightDark
@Composable
internal fun UnofficialNoticePreview() =
    AtlasTheme {
        Column(
            Modifier.background(AtlasTheme.colors.surface).padding(Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            UnofficialSticker()
            UnofficialFooter({})
        }
    }
