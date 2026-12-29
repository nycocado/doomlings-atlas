package dev.nycocado.atlas.cardpane

import android.os.Build
import androidx.compose.animation.EnterExitState.Visible
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import dev.nycocado.atlas.ui.component.OneRowHeader
import dev.nycocado.atlas.ui.component.androidBars
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.Motion
import dev.nycocado.atlas.ui.theme.animationsAreOff
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

// The part of the way in which the old list goes, before the new one comes.
private const val OLD_SHARE = 0.35f

// As a card opens or closes beside the list, the list is at once as wide as it ends, and a still picture of how it was fades away
// over it. Only the drawing is animated: a list laid out at each width in between was the source of a family of bugs (#87).
@Composable
internal fun Modifier.fadesFromHowItWas(layout: ListDetailLayout): Modifier {
    // Before Android 9 the picture only comes some frames later.
    if (!layout.sideBySide || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return this
    val besideCard = layout.asTheListIsShown().besideCard
    val window = LocalWindowInfo.current.containerSize
    val drawn = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val old = remember { ListPicture(drawn, scope, besideCard, window) }
    // A list that is still fading in from another screen has no dock in its picture: it is drawn over both screens until then.
    val arrives =
        LocalNavAnimatedContentScope.current.transition.run {
            targetState == Visible &&
                currentState != Visible
        }
    val atOnce = animationsAreOff() || arrives
    // Before the list is laid out again, so the layer still has it as it was.
    SideEffect { old.listIs(besideCard, window, atOnce) }
    LifecycleStartEffect(old) { onStopOrDispose { old.letGo() } }
    val background = AtlasTheme.colors.surface
    val bars = WindowInsets.androidBars
    return drawWithContent {
        val list = size
        val header = bars.getTop(this) + OneRowHeader.height.toPx()
        val picture = old.picture
        // As wide as the picture too, for the one of a change that comes in the middle of this one.
        drawn.record(size = IntSize(max(list.width.toInt(), picture?.width ?: 0), list.height.toInt())) {
            this@drawWithContent.drawContent()
            if (picture != null) drawOver(list, picture, old.gone, header, background)
        }
        drawLayer(drawn)
    }
}

private fun DrawScope.drawOver(
    list: Size,
    picture: ImageBitmap,
    // How far the change has got, from 0 to 1.
    gone: Float,
    // Where the header ends.
    header: Float,
    background: Color,
) {
    // What is around the open card, which fades by itself over this.
    if (list.width < picture.width) drawRect(background, Offset(list.width, 0f))
    if (picture.width < list.width) drawRect(background, Offset(picture.width.toFloat(), 0f), alpha = 1 - gone)
    // Dark in both lists, so it would flash if the old one went first.
    clipRect(bottom = header) { drawImage(picture, alpha = 1 - gone) }
    clipRect(top = header) {
        val come = ((gone - OLD_SHARE) / (1 - OLD_SHARE)).coerceAtLeast(0f)
        drawRect(background, size = list, alpha = 1 - come)
        drawImage(picture, alpha = (1 - gone / OLD_SHARE).coerceAtLeast(0f))
    }
}

private class ListPicture(
    // The list as it was last drawn, with the picture over it.
    private val drawn: GraphicsLayer,
    private val scope: CoroutineScope,
    private var besideCard: Boolean,
    private var window: IntSize,
) {
    // null while nothing changes.
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set
    var gone by mutableFloatStateOf(0f)
        private set
    private var fading: Job? = null

    fun listIs(
        besideCard: Boolean,
        window: IntSize,
        atOnce: Boolean,
    ) {
        val sameWindow = this.window == window
        val changes = this.besideCard != besideCard
        this.besideCard = besideCard
        this.window = window
        val wasDrawn = drawn.size != IntSize.Zero
        when {
            sameWindow && !changes -> Unit
            sameWindow && wasDrawn && !atOnce -> take()
            else -> letGo()
        }
    }

    private fun take() {
        fading?.cancel()
        // Undispatched, for the picture to be there before the list is drawn again: from Android 9 on taking it never waits.
        fading =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                // With what is left of the one before. Where Android can't make it, it gives none and Compose wraps that as an
                // image, which only fails once it is read. The list changes at once then.
                picture = runCatching { drawn.toImageBitmap().also { it.width } }.getOrNull() ?: return@launch letGo()
                gone = 0f
                animate(0f, 1f, animationSpec = Motion.spec()) { value, _ -> gone = value }
                picture = null
            }
    }

    fun letGo() {
        fading?.cancel()
        picture = null
    }
}
