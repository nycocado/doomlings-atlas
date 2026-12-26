package dev.nycocado.atlas.ui.theme

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.viewinterop.AndroidView
import com.android.tools.screenshot.PreviewTest
import dev.nycocado.atlas.about.AboutOpenLicensePreview
import dev.nycocado.atlas.about.NoticePreview
import dev.nycocado.atlas.carddetail.CitedCardDetailPreview
import dev.nycocado.atlas.carddetail.LanguageSelectorPreview
import dev.nycocado.atlas.carddetail.TreasureStoryExpandedDetailPreview
import dev.nycocado.atlas.compendium.ColorDiscPreview
import dev.nycocado.atlas.compendium.HeaderPreview
import dev.nycocado.atlas.compendium.KindSegmentsPreview
import dev.nycocado.atlas.compendium.SetsChipPreview
import dev.nycocado.atlas.compendium.SetsListPreview
import dev.nycocado.atlas.scoring.GameMatchPreview
import dev.nycocado.atlas.scoring.MessageStickerPreview
import dev.nycocado.atlas.scoring.StepsHeaderPreview
import dev.nycocado.atlas.ui.component.CardThumbPreview
import dev.nycocado.atlas.ui.component.DockPreview
import dev.nycocado.atlas.ui.component.PlayerTokenPreview
import dev.nycocado.atlas.ui.component.SheetHandlePreview
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// The controls with a keyboard's focus, one image for each kind of place a ring goes in.

// The preview after pressing Tab this many times. A preview is drawn as it first composes, before anything can take the focus,
// so its content gets a composition of its own whose frames are played here.
@Composable
private fun Tabbed(
    times: Int,
    content: @Composable () -> Unit,
) = AndroidView({ TabbedView(it, times, content) })

private class TabbedView(
    context: Context,
    private var times: Int,
    content: @Composable () -> Unit,
) : FrameLayout(context) {
    private val clock = BroadcastFrameClock()

    // Unconfined, so what a frame starts is done as it returns.
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock)
    private val recomposer = Recomposer(scope.coroutineContext)
    private lateinit var focus: FocusManager
    private var frame = 0L

    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
        addView(
            ComposeView(context).apply {
                setParentCompositionContext(recomposer)
                setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        val manager = LocalFocusManager.current
                        SideEffect { focus = manager }
                        Box { content() }
                    }
                }
            },
        )
    }

    override fun onLayout(
        changed: Boolean,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) {
        super.onLayout(changed, left, top, right, bottom)
        val presses = times
        times = 0
        repeat(presses) {
            focus.moveFocus(FocusDirection.Next)
            play(left, top, right, bottom)
        }
    }

    // Long enough for the longest animation a focus starts, laid out again at each frame.
    private fun play(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) = repeat(60) {
        Snapshot.sendApplyNotifications()
        frame += 16_000_000
        clock.sendFrame(frame)
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(right - left, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(bottom - top, MeasureSpec.EXACTLY),
        )
        super.onLayout(true, left, top, right, bottom)
    }
}

@PreviewTest
@PreviewLightDark
@Composable
fun LanguageFocusedScreenshot() = Tabbed(2) { LanguageSelectorPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun StepFocusedScreenshot() = Tabbed(3) { StepsHeaderPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun ColorFocusedScreenshot() = Tabbed(1) { ColorDiscPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun KindFocusedScreenshot() = Tabbed(2) { KindSegmentsPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun HeaderButtonFocusedScreenshot() = Tabbed(1) { HeaderPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun SetFocusedScreenshot() = Tabbed(2) { SetsListPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun LicenseFocusedScreenshot() = Tabbed(3) { AboutOpenLicensePreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun DockFocusedScreenshot() = Tabbed(1) { DockPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun CardFocusedScreenshot() = Tabbed(1) { CardThumbPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun TokenFocusedScreenshot() = Tabbed(2) { PlayerTokenPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun BackFocusedScreenshot() = Tabbed(1) { CitedCardDetailPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun CitedNameFocusedScreenshot() = Tabbed(2) { CitedCardDetailPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun ChosenColorFocusedScreenshot() = Tabbed(2) { ColorDiscPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun SheetHandleFocusedScreenshot() = Tabbed(1) { SheetHandlePreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun NoticeFocusedScreenshot() = Tabbed(1) { NoticePreview() }

@Composable
private fun OneUpdate() =
    AtlasTheme {
        Box(Modifier.background(AtlasTheme.colors.surface).padding(Space.s5)) {
            UpdateSticker(SampleUpdate, UpdateState.Idle, {}, onDismiss = {})
        }
    }

@PreviewTest
@PreviewLightDark
@Composable
fun UpdateLinkFocusedScreenshot() = Tabbed(1) { OneUpdate() }

@PreviewTest
@PreviewLightDark
@Composable
fun UpdateDismissFocusedScreenshot() = Tabbed(2) { OneUpdate() }

@PreviewTest
@PreviewLightDark
@Composable
fun UpdateInstallFocusedScreenshot() = Tabbed(3) { OneUpdate() }

@PreviewTest
@PreviewLightDark
@Composable
fun MessageFocusedScreenshot() = Tabbed(1) { MessageStickerPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun StoryFocusedScreenshot() = Tabbed(2) { TreasureStoryExpandedDetailPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun FooterFocusedScreenshot() = Tabbed(3) { CitedCardDetailPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun SetsChipFocusedScreenshot() = Tabbed(1) { SetsChipPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun SlotFocusedScreenshot() = Tabbed(10) { GameMatchPreview() }
