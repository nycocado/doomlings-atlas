package dev.nycocado.atlas.ui.theme

import android.content.Context
import android.content.res.Configuration.UI_MODE_NIGHT_YES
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.viewinterop.AndroidView
import com.android.tools.screenshot.PreviewTest
import dev.nycocado.atlas.about.AboutOpenLicensePreview
import dev.nycocado.atlas.about.NoticePreview
import dev.nycocado.atlas.carddetail.CitedCardDetailPreview
import dev.nycocado.atlas.carddetail.DualColorDetailPreview
import dev.nycocado.atlas.carddetail.LanguageSelectorPreview
import dev.nycocado.atlas.carddetail.LongNameWithPointsPreview
import dev.nycocado.atlas.carddetail.TreasureStoryExpandedDetailPreview
import dev.nycocado.atlas.compendium.CardBrowserPreview
import dev.nycocado.atlas.compendium.FiltersPreview
import dev.nycocado.atlas.compendium.FiltersTwoColorsPreview
import dev.nycocado.atlas.compendium.HeaderPreview
import dev.nycocado.atlas.compendium.KindSegmentsPreview
import dev.nycocado.atlas.compendium.SetsChipPreview
import dev.nycocado.atlas.compendium.SetsListPreview
import dev.nycocado.atlas.scoring.ConfirmQuestionPreview
import dev.nycocado.atlas.scoring.GameMatchPreview
import dev.nycocado.atlas.scoring.MessageStickerPreview
import dev.nycocado.atlas.scoring.PlayerFormEditPreview
import dev.nycocado.atlas.scoring.PlayerFormLongNamePreview
import dev.nycocado.atlas.scoring.StepsHeaderPreview
import dev.nycocado.atlas.ui.component.CardThumbPreview
import dev.nycocado.atlas.ui.component.ColorDiscPreview
import dev.nycocado.atlas.ui.component.DockPreview
import dev.nycocado.atlas.ui.component.PlayerTokenPreview
import dev.nycocado.atlas.ui.component.SheetHandlePreview
import dev.nycocado.atlas.ui.component.TitleHeaderPreview
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// The controls with a keyboard's focus, one image for each kind of place a ring goes in.

// The preview after pressing Tab this many times. A preview is drawn as it first composes, before anything can take the focus,
// so its content gets a composition of its own whose frames are played here. With none, only the frames.
@Composable
internal fun Tabbed(
    times: Int,
    content: @Composable () -> Unit,
) = AndroidView({ TabbedView(it, times, content) })

private class TabbedView(
    context: Context,
    private var times: Int?,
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
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalWindowInfo provides Focused(LocalWindowInfo.current),
                    ) {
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
        val presses = times ?: return
        times = null
        if (presses == 0) play(left, top, right, bottom)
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

// No preview's window has the focus, and only a control of the one that does shows its ring.
private class Focused(
    window: WindowInfo,
) : WindowInfo by window {
    override val isWindowFocused = true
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
fun NoticeFocusedScreenshot() = Tabbed(2) { NoticePreview() }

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
fun UpdateInstallFocusedScreenshot() = Tabbed(2) { OneUpdate() }

@PreviewTest
@PreviewLightDark
@Composable
fun UpdateDismissFocusedScreenshot() = Tabbed(3) { OneUpdate() }

@PreviewTest
@Preview(name = "Light", fontScale = 2f)
@Preview(name = "Dark", fontScale = 2f, uiMode = UI_MODE_NIGHT_YES)
@Composable
fun UpdateDismissFontScale200FocusedScreenshot() = Tabbed(3) { OneUpdate() }

@PreviewTest
@PreviewLightDark
@Composable
fun MessageFocusedScreenshot() = Tabbed(1) { MessageStickerPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun StoryFocusedScreenshot() = Tabbed(4) { TreasureStoryExpandedDetailPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun SetsChipFocusedScreenshot() = Tabbed(1) { SetsChipPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun SlotFocusedScreenshot() = Tabbed(10) { GameMatchPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun ChosenKindFocusedScreenshot() = Tabbed(1) { KindSegmentsPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun RailFocusedScreenshot() = Tabbed(7) { DockPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun HeaderBackFocusedScreenshot() = Tabbed(1) { TitleHeaderPreview() }

// Its ring reaches past the title's line, where the page's scroll would cut it.
@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", device = "spec:width=360dp,height=900dp,dpi=240", fontScale = 2f, locale = "pt")
@Composable
fun ChangeSeatFocusedScreenshot() = Tabbed(1) { PlayerFormEditPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun RemovePlayerFocusedScreenshot() = Tabbed(8) { PlayerFormEditPreview() }

@PreviewTest
@Preview(name = "Light", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f)
@Preview(name = "Dark", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "FontScale130", device = "spec:width=360dp,height=900dp,dpi=240", fontScale = 1.3f)
@Composable
fun RemovePlayerLongNameFocusedScreenshot() = Tabbed(8) { PlayerFormLongNamePreview() }

// Their texts take the focus only where they don't fit.
@PreviewTest
@Preview(name = "Light", device = "spec:width=640dp,height=360dp,dpi=240", fontScale = 2f)
@Preview(name = "Dark", device = "spec:width=640dp,height=360dp,dpi=240", fontScale = 2f, uiMode = UI_MODE_NIGHT_YES)
@Composable
fun NoticeTextFocusedScreenshot() = Tabbed(2) { NoticePreview() }

@PreviewTest
@Preview(name = "Light", device = "spec:width=360dp,height=320dp,dpi=240", fontScale = 2f)
@Preview(name = "Dark", device = "spec:width=360dp,height=320dp,dpi=240", fontScale = 2f, uiMode = UI_MODE_NIGHT_YES)
@Composable
fun QuestionTextFocusedScreenshot() = Tabbed(3) { ConfirmQuestionPreview() }

// At 360dp, where the colors touch.
@PreviewTest
@Preview(name = "Light", widthDp = 360)
@Preview(name = "Dark", widthDp = 360, uiMode = UI_MODE_NIGHT_YES)
@Composable
fun NeighborColorsFocusedScreenshot() = Tabbed(2) { FiltersTwoColorsPreview() }

// The longest name at the width a 360dp phone leaves for the colors.
@PreviewTest
@Preview(name = "Light", device = "spec:width=360dp,height=200dp,dpi=480", locale = "pt")
@Preview(name = "Dark", device = "spec:width=360dp,height=200dp,dpi=480", locale = "pt", uiMode = UI_MODE_NIGHT_YES)
@Composable
fun LongestColorNameFocusedScreenshot() = Tabbed(4) { FiltersPreview() }

// Two to a row, on a phone and as wide as they get. The two lean toward each other, more the taller they are, and the name of
// one is right beside the ring of the other.
@PreviewTest
@Preview(name = "Light", device = "spec:width=411dp,height=640dp,dpi=320")
@Preview(name = "Dark", device = "spec:width=411dp,height=640dp,dpi=320", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "FontScale200", device = "spec:width=411dp,height=640dp,dpi=320", fontScale = 2f)
@Preview(name = "Widest", device = "spec:width=475dp,height=640dp,dpi=320")
@Composable
fun CatastropheFocusedScreenshot() = Tabbed(1) { CardBrowserPreview() }

// A card's texts take the focus only where the page doesn't fit its window.
@Preview(name = "Light", device = "spec:width=360dp,height=640dp,dpi=320")
@Preview(name = "Dark", device = "spec:width=360dp,height=640dp,dpi=320", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "FontScale200", device = "spec:width=360dp,height=640dp,dpi=320", fontScale = 2f)
@Preview(
    name = "DarkFontScale200",
    device = "spec:width=360dp,height=640dp,dpi=320",
    fontScale = 2f,
    uiMode = UI_MODE_NIGHT_YES,
)
private annotation class ShortWindow

// Behind the points badge.
@PreviewTest
@ShortWindow
@Composable
fun CardNameFocusedScreenshot() = Tabbed(2) { DualColorDetailPreview() }

@PreviewTest
@ShortWindow
@Composable
fun CardTextFocusedScreenshot() = Tabbed(3) { DualColorDetailPreview() }

// Beside the card, where the back button stays as the texts scroll.
@Preview(name = "Light", device = "spec:width=891dp,height=411dp,dpi=240", fontScale = 2f)
@Preview(
    name = "Dark",
    device = "spec:width=891dp,height=411dp,dpi=240",
    fontScale = 2f,
    uiMode = UI_MODE_NIGHT_YES,
)
private annotation class SidewaysWindow

@PreviewTest
@SidewaysWindow
@Composable
fun BackBesideTextFocusedScreenshot() = Tabbed(1) { LongNameWithPointsPreview() }

@PreviewTest
@SidewaysWindow
@Composable
fun NameBesideCardFocusedScreenshot() = Tabbed(2) { LongNameWithPointsPreview() }

@PreviewTest
@SidewaysWindow
@Composable
fun TextBesideCardFocusedScreenshot() = Tabbed(3) { LongNameWithPointsPreview() }
