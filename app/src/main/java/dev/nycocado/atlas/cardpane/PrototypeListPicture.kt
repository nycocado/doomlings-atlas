package dev.nycocado.atlas.cardpane

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import dev.nycocado.atlas.ui.component.OneRowHeader
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.AtlasTypography
import dev.nycocado.atlas.ui.theme.Motion
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

// PROTOTYPE for #443: throwaway, never merged. The question: is a transition that only animates the drawing better than
// the change at once, as a card opens or closes beside the list?
enum class ListChange(
    val label: String,
) {
    Today("Hoje"),
    Dissolve("Dissolver"),
    OldFirst("Antiga sai primeiro"),
}

object ListPicturePrototype {
    var mode by mutableStateOf(ListChange.Dissolve)
}

// Part of the time in which OldFirst hides the old list, before the new one comes.
private const val OLD_SHARE = 0.35f

private class ListPicture(
    val layer: GraphicsLayer,
    var besideCard: Boolean,
) {
    var picture by mutableStateOf<ImageBitmap?>(null)
    var progress by mutableFloatStateOf(1f)
    var taken by mutableIntStateOf(0)

    // While composing, when the layer still holds the list as last drawn. From Android 9 on toImageBitmap never suspends;
    // before it, there is no picture and the change is at once.
    fun take() {
        picture = null
        if (ListPicturePrototype.mode == ListChange.Today || layer.size.width == 0) return
        suspend { layer.toImageBitmap() }.startCoroutine(
            Continuation(EmptyCoroutineContext) { picture = it.getOrNull() },
        )
        progress = 0f
        taken++
    }
}

@Composable
fun Modifier.prototypeListPicture(besideCard: Boolean): Modifier {
    val layer = rememberGraphicsLayer()
    val list = remember { ListPicture(layer, besideCard) }
    if (list.besideCard != besideCard) {
        list.besideCard = besideCard
        list.take()
    }
    LaunchedEffect(list.taken) {
        if (list.picture == null) return@LaunchedEffect
        animate(0f, 1f, animationSpec = Motion.spec()) { value, _ -> list.progress = value }
        list.picture = null
    }
    val surface = AtlasTheme.colors.surface
    val bars = WindowInsets.androidBars
    return drawWithContent {
        val header = bars.getTop(this) + OneRowHeader.height.toPx()
        layer.record {
            this@drawWithContent.drawContent()
            list.picture?.let { picture ->
                val progress = list.progress
                // Beside the old list, what shows around the card: without it the new list would be there at once.
                val beside = Offset(picture.width.toFloat(), 0f)
                if (size.width > beside.x) drawRect(surface, beside, alpha = 1f - progress)
                if (ListPicturePrototype.mode == ListChange.OldFirst) {
                    // The header dissolves, as it is dark in both: fading out first, it would flash.
                    clipRect(right = maxOf(size.width, picture.width.toFloat()), bottom = header) { drawImage(picture, alpha = 1f - progress) }
                    clipRect(top = header, right = maxOf(size.width, picture.width.toFloat())) {
                        drawRect(surface, alpha = 1f - ((progress - OLD_SHARE) / (1f - OLD_SHARE)).coerceIn(0f, 1f))
                        drawImage(picture, alpha = 1f - (progress / OLD_SHARE).coerceIn(0f, 1f))
                    }
                } else {
                    drawImage(picture, alpha = 1f - progress)
                }
            }
        }
        drawLayer(layer)
    }
}

// Switches between the versions on the device.
@Composable
fun ListPictureSwitch() =
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(4.dp), Alignment.BottomEnd) {
        val mode = ListPicturePrototype.mode
        BasicText(
            "#443: ${mode.label}",
            Modifier
                .clip(CircleShape)
                .background(AtlasTheme.colors.inverseSurface)
                .clickable {
                    ListPicturePrototype.mode = ListChange.entries[(mode.ordinal + 1) % ListChange.entries.size]
                }.padding(horizontal = 12.dp, vertical = 8.dp),
            style = AtlasTypography.bodySm.copy(color = AtlasTheme.colors.surface),
        )
    }
