package dev.nycocado.atlas.cardpane

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.offset
import dev.nycocado.atlas.carddetail.CardDetailSample
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.Radius
import dev.nycocado.atlas.ui.theme.Shadow
import dev.nycocado.atlas.ui.theme.Space
import dev.nycocado.atlas.ui.theme.Stroke
import dev.nycocado.atlas.ui.theme.sticker

private val SheetShape = Radius.lg.copy(topStart = ZeroCornerSize, topEnd = ZeroCornerSize)

// Beside the list, the card detail is a sticker hanging from the top of the screen; its top edge sits just above
// the screen. The status bar icons stay light there, as the list's header is, so its color goes on behind them over the
// whole pane, and the sheet comes out from under it.
@Composable
internal fun Modifier.sheet(): Modifier {
    val theme = AtlasTheme.colors
    val bars = WindowInsets.androidBars
    return drawWithContent {
        drawContent()
        drawRect(theme.inverseSurface, size = Size(size.width, bars.getTop(this).toFloat()))
    }.windowInsetsPadding(bars.only(WindowInsetsSides.End + WindowInsetsSides.Bottom))
        // At the other side of the window is the list.
        .consumeWindowInsets(bars.only(WindowInsetsSides.Start))
        .padding(start = Space.s3, end = Space.s4, bottom = Space.s4)
        .layout { measurable, constraints ->
            val bleed = Stroke.sticker.roundToPx()
            val placeable = measurable.measure(constraints.offset(vertical = bleed))
            layout(placeable.width, placeable.height - bleed) { placeable.place(0, -bleed) }
        }.sticker(SheetShape, theme.surface, theme.outline, shadow = Shadow.stickerLg)
        .clip(SheetShape)
}

// On the scene's background, which shows around the sheet.
@PreviewLightDark
@Composable
internal fun CardBesideListPreview() =
    AtlasTheme {
        Box(Modifier.background(AtlasTheme.colors.surface).sheet()) { CardDetailSample(ListDetailLayout.BesideCard) }
    }
