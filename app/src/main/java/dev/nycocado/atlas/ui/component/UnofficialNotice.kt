package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInputModeManager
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
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Sizes
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.sticker
import kotlinx.coroutines.launch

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
            style = AtlasTypography.bodyLg.copy(color = theme.onSurface),
        )
        BasicText(
            stringResource(R.string.unofficial_explanation),
            style = AtlasTypography.bodyMd.copy(color = theme.onSurfaceVariant),
        )
    }
}

// Compose scrolls with the keys only to reach a control, and this text has none: it takes the focus itself while there is
// more of it to see. At either end the arrow moves the focus on.
@Composable
private fun Modifier.scrollsWithTheKeyboard(
    scroll: ScrollState,
    ring: FocusRing,
): Modifier {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    // Until the first layout, maxValue is the largest there is.
    val overflows = scroll.maxValue in 1 until Int.MAX_VALUE
    val interactions = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    if (!keyboard || !overflows) return this
    return onKeyEvent { event ->
        val down = event.key == Key.DirectionDown && scroll.canScrollForward
        val up = event.key == Key.DirectionUp && scroll.canScrollBackward
        if (event.type == KeyEventType.KeyDown && (down || up)) {
            val step = scroll.viewportSize / 2f
            scope.launch { scroll.animateScrollBy(if (down) step else -step, Motion.spec()) }
        }
        down || up
    }.focusable(interactionSource = interactions)
        .indication(interactions, ring)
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
