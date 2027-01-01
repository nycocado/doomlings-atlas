package dev.nycocado.atlas.ui.theme

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.android.tools.screenshot.PreviewTest
import dev.nycocado.atlas.about.AboutOpenLicensePreview
import dev.nycocado.atlas.about.AboutPreview
import dev.nycocado.atlas.about.AboutScrolledPreview
import dev.nycocado.atlas.about.AboutUpdatePreview
import dev.nycocado.atlas.about.NoticePreview
import dev.nycocado.atlas.carddetail.ActionSmallTokenDetailPreview
import dev.nycocado.atlas.carddetail.BirthOfLifeDetailPreview
import dev.nycocado.atlas.carddetail.CardDetailEndPreview
import dev.nycocado.atlas.carddetail.CardDetailLongNamePreview
import dev.nycocado.atlas.carddetail.CardDetailPastPanelPreview
import dev.nycocado.atlas.carddetail.CardDetailPreview
import dev.nycocado.atlas.carddetail.CardDetailScrolledPreview
import dev.nycocado.atlas.carddetail.CatastropheDetailPreview
import dev.nycocado.atlas.carddetail.CitedCardDetailPreview
import dev.nycocado.atlas.carddetail.DecorInkBlocksPreview
import dev.nycocado.atlas.carddetail.DualColorDetailPreview
import dev.nycocado.atlas.carddetail.FourColorDetailPreview
import dev.nycocado.atlas.carddetail.FourColorScrolledPreview
import dev.nycocado.atlas.carddetail.GenePoolDetailPreview
import dev.nycocado.atlas.carddetail.InkBlocksPreview
import dev.nycocado.atlas.carddetail.InkBlocksSample
import dev.nycocado.atlas.carddetail.InlineTokensPreview
import dev.nycocado.atlas.carddetail.LanguageSelectorPreview
import dev.nycocado.atlas.carddetail.MeaningOfLifeDetailPreview
import dev.nycocado.atlas.carddetail.MerchantDetailPreview
import dev.nycocado.atlas.carddetail.PillsPreview
import dev.nycocado.atlas.carddetail.SetPillPreview
import dev.nycocado.atlas.carddetail.SubspeciesTokenDetailPreview
import dev.nycocado.atlas.carddetail.TraitIconPillsPreview
import dev.nycocado.atlas.carddetail.TraitWorldsEndDetailPreview
import dev.nycocado.atlas.carddetail.TranslatedCatastropheDetailPreview
import dev.nycocado.atlas.carddetail.TranslatedTraitDetailPreview
import dev.nycocado.atlas.carddetail.TranslatedTraitSample
import dev.nycocado.atlas.carddetail.TreasureDetailPreview
import dev.nycocado.atlas.carddetail.TreasureStoryExpandedDetailPreview
import dev.nycocado.atlas.carddetail.TrinketBlocksPreview
import dev.nycocado.atlas.carddetail.TrinketDetailPreview
import dev.nycocado.atlas.cardpane.CardBesideListPreview
import dev.nycocado.atlas.compendium.CardBrowserPreview
import dev.nycocado.atlas.compendium.CardGroupCollapsedPreview
import dev.nycocado.atlas.compendium.CardGroupLongNamePreview
import dev.nycocado.atlas.compendium.CardGroupOpenPreview
import dev.nycocado.atlas.compendium.CardGroupOpenWidePreview
import dev.nycocado.atlas.compendium.CompendiumBesideCardPreview
import dev.nycocado.atlas.compendium.CompendiumHalfCollapsedPreview
import dev.nycocado.atlas.compendium.CompendiumLongNamePreview
import dev.nycocado.atlas.compendium.CompendiumManyNamesPreview
import dev.nycocado.atlas.compendium.CompendiumPreview
import dev.nycocado.atlas.compendium.CompendiumUpdatePreview
import dev.nycocado.atlas.compendium.FiltersAgesPreview
import dev.nycocado.atlas.compendium.FiltersGreenPreview
import dev.nycocado.atlas.compendium.FiltersLongTitlePreview
import dev.nycocado.atlas.compendium.FiltersPreview
import dev.nycocado.atlas.compendium.FiltersSetsChosenPreview
import dev.nycocado.atlas.compendium.HeaderHalfCollapsedPreview
import dev.nycocado.atlas.compendium.HeaderPreview
import dev.nycocado.atlas.compendium.HeaderRailNothingTypedPreview
import dev.nycocado.atlas.compendium.HeaderRailPreview
import dev.nycocado.atlas.compendium.KindSegmentsClassicPreview
import dev.nycocado.atlas.compendium.KindSegmentsPreview
import dev.nycocado.atlas.compendium.SearchFieldPreview
import dev.nycocado.atlas.compendium.SearchFieldTypedPreview
import dev.nycocado.atlas.compendium.SetsChipPreview
import dev.nycocado.atlas.compendium.SetsListPreview
import dev.nycocado.atlas.scoring.CatastrophePickerFullPreview
import dev.nycocado.atlas.scoring.CatastrophePickerNothingFoundPreview
import dev.nycocado.atlas.scoring.CatastrophePickerPreview
import dev.nycocado.atlas.scoring.CatastrophePickerScrolledPreview
import dev.nycocado.atlas.scoring.ConfirmQuestionPreview
import dev.nycocado.atlas.scoring.DiscNumberPreview
import dev.nycocado.atlas.scoring.GameMatchChoosingSeatPreview
import dev.nycocado.atlas.scoring.GameMatchPreview
import dev.nycocado.atlas.scoring.GameMatchScrolledPreview
import dev.nycocado.atlas.scoring.GameNotSavedClosedHeaderPreview
import dev.nycocado.atlas.scoring.GameNotSavedPreview
import dev.nycocado.atlas.scoring.PlayerFormEditPreview
import dev.nycocado.atlas.scoring.PlayerFormNewPreview
import dev.nycocado.atlas.scoring.PlayerTableChangingSeatPreview
import dev.nycocado.atlas.scoring.PlayerTableLongNamesPreview
import dev.nycocado.atlas.scoring.PlayerTablePreview
import dev.nycocado.atlas.scoring.PlayerTableThreePlayersPreview
import dev.nycocado.atlas.scoring.ScoreHomeEmptyPreview
import dev.nycocado.atlas.scoring.ScoreHomeLastStepPreview
import dev.nycocado.atlas.scoring.ScoreHomeLongNamesPreview
import dev.nycocado.atlas.scoring.ScoreHomeNotSavedPreview
import dev.nycocado.atlas.scoring.ScoreHomeSummaryPreview
import dev.nycocado.atlas.scoring.ScoreHomeWordyNamesPreview
import dev.nycocado.atlas.scoring.ScorePartsPreview
import dev.nycocado.atlas.scoring.StepsHeaderPreview
import dev.nycocado.atlas.ui.component.CardStackPreview
import dev.nycocado.atlas.ui.component.CardThumbLongNamesPreview
import dev.nycocado.atlas.ui.component.CardThumbPreview
import dev.nycocado.atlas.ui.component.ColorDiscPreview
import dev.nycocado.atlas.ui.component.DockPreview
import dev.nycocado.atlas.ui.component.DockScoreDisabledPreview
import dev.nycocado.atlas.ui.component.GenePoolChoicesPreview
import dev.nycocado.atlas.ui.component.HeaderSurfacePreview
import dev.nycocado.atlas.ui.component.NameTextPreview
import dev.nycocado.atlas.ui.component.PlayerDiscsPreview
import dev.nycocado.atlas.ui.component.PlayerTokenPreview
import dev.nycocado.atlas.ui.component.RailPreviewLightDark
import dev.nycocado.atlas.ui.component.RoundButtonPreview
import dev.nycocado.atlas.ui.component.ScreenFramePreview
import dev.nycocado.atlas.ui.component.SunsetBandPreview
import dev.nycocado.atlas.ui.component.TitleHeaderPreview
import dev.nycocado.atlas.ui.component.TraitGlyphPreview
import dev.nycocado.atlas.ui.component.UnofficialNoticePreview
import dev.nycocado.atlas.ui.component.WholeWordsTextPreview
import dev.nycocado.atlas.update.UpdateStickerPreview

// Where a screen breaks first: a small phone with the largest text and longer words, and a phone on its side. Every screen
// has it, beside its light and dark images.
@Preview(name = "Small", device = "spec:width=360dp,height=640dp,dpi=240", fontScale = 2f, locale = "pt")
@Preview(name = "Sideways", device = "spec:width=800dp,height=360dp,dpi=240")
annotation class SmallWindowPreviews

// Short enough for a card to scroll.
private const val SHORT = "spec:width=411dp,height=640dp,dpi=420"

@Preview(name = "Light", device = SHORT)
@Preview(name = "Dark", device = SHORT, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
annotation class ShortWindowPreviews

// Android's bars without what they show, which a preview has no place for: its parent view answers for the window.
@Composable
internal fun UnderBars(
    status: Dp,
    navigation: Dp,
    // Android's three buttons, on a phone turned to that side.
    left: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val (above, below, aside) = with(LocalDensity.current) { listOf(status, navigation, left).map { it.roundToPx() } }
    SideEffect {
        val bars =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, above, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(aside, 0, 0, below))
                .build()
        val parent = view.parent as View
        ViewCompat.setOnApplyWindowInsetsListener(parent) { _, _ -> bars }
        ViewCompat.dispatchApplyWindowInsets(parent, bars)
    }
    content()
}

@Composable
private fun UnderStatusBar(content: @Composable () -> Unit) = UnderBars(28.dp, 0.dp, content = content)

@PreviewTest
@PreviewLightDark
@Composable
fun StickerScreenshot() = StickerPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TraitGlyphScreenshot() = TraitGlyphPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun CardThumbScreenshot() = CardThumbPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun CardStackScreenshot() = CardStackPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun DockScreenshot() = DockPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun DockScoreDisabledScreenshot() = DockScoreDisabledPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun PlayerTokenScreenshot() = PlayerTokenPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun PlayerDiscsScreenshot() = PlayerDiscsPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun GenePoolChoicesScreenshot() = GenePoolChoicesPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun StepsHeaderScreenshot() = StepsHeaderPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TitleHeaderScreenshot() = TitleHeaderPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun ScorePartsScreenshot() = ScorePartsPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun ScoreHomeEmptyScreenshot() = ScoreHomeEmptyPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun ScoreHomeSummaryScreenshot() = ScoreHomeSummaryPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun GameMatchScreenshot() = GameMatchPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun GameMatchFontScale200Screenshot() = GameMatchPreview()

@PreviewTest
@PreviewLightDark
@Preview(name = "Sideways", device = "spec:width=800dp,height=360dp,dpi=240")
@Composable
fun GameNotSavedScreenshot() = GameNotSavedPreview()

@PreviewTest
@Preview(name = "Portuguese", device = "spec:width=360dp,height=640dp,dpi=240", fontScale = 2f, locale = "pt")
@Preview(name = "320dp", device = "spec:width=320dp,height=640dp,dpi=240", fontScale = 2f, locale = "es")
@Composable
fun GameNotSavedClosedHeaderScreenshot() = GameNotSavedClosedHeaderPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun ScoreHomeNotSavedScreenshot() = ScoreHomeNotSavedPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Preview(name = "Whole200", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f, locale = "pt")
@Composable
fun GameMatchChoosingSeatScreenshot() = GameMatchChoosingSeatPreview()

@PreviewTest
@Preview(name = "Light", widthDp = 360, heightDp = 860, locale = "pt")
@Preview(name = "Dark", widthDp = 360, heightDp = 860, locale = "pt", uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Spanish", widthDp = 360, heightDp = 860, locale = "es")
@Preview(name = "FontScale200", widthDp = 360, heightDp = 1200, fontScale = 2f, locale = "pt")
@Composable
fun PlayerTableChangingSeatScreenshot() = PlayerTableChangingSeatPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun PlayerTableScreenshot() = PlayerTablePreview()

@PreviewTest
@Preview(fontScale = 2f, locale = "pt", widthDp = 360, heightDp = 1000)
@Composable
fun PlayerTableFontScale200Screenshot() = PlayerTablePreview()

@PreviewTest
@Preview(name = "360dp", widthDp = 360, heightDp = 1200)
@Preview(name = "FontScale200", widthDp = 360, heightDp = 1600, fontScale = 2f)
@Preview(name = "RightToLeft", widthDp = 360, heightDp = 1200, locale = "ar")
@Composable
fun PlayerTableLongNamesScreenshot() = PlayerTableLongNamesPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun PlayerFormEditScreenshot() = PlayerFormEditPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun PlayerFormNewScreenshot() = PlayerFormNewPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun CardBrowserScreenshot() = CardBrowserPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Preview(
    name = "DarkSmall",
    device = "spec:width=360dp,height=640dp,dpi=240",
    fontScale = 2f,
    locale = "pt",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CatastrophePickerScreenshot() = CatastrophePickerPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Preview(name = "Portuguese", locale = "pt")
@Preview(name = "Spanish", locale = "es")
@Composable
fun CatastrophePickerNothingFoundScreenshot() = CatastrophePickerNothingFoundPreview()

@PreviewTest
@Preview(name = "Light", device = "spec:width=1280dp,height=800dp,dpi=240")
@Preview(
    name = "Dark",
    device = "spec:width=1280dp,height=800dp,dpi=240",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CatastrophePickerTabletScreenshot() = CatastrophePickerFullPreview()

@PreviewTest
@Preview(name = "Light", device = "spec:width=800dp,height=360dp,dpi=240")
@Preview(
    name = "Dark",
    device = "spec:width=800dp,height=360dp,dpi=240",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CatastrophePickerSidewaysScreenshot() = CatastrophePickerFullPreview()

@PreviewTest
@Preview(name = "Light", device = "spec:width=800dp,height=360dp,dpi=240")
@Preview(
    name = "Dark",
    device = "spec:width=800dp,height=360dp,dpi=240",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CatastrophePickerSidewaysScrolledScreenshot() = CatastrophePickerScrolledPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun ConfirmQuestionScreenshot() = ConfirmQuestionPreview()

// In the whole window, which it asks how tall it is: the renderer lays out alone what is shorter in a window as short.
@PreviewTest
@SmallWindowPreviews
@SmallSidewaysPreviews
@Composable
fun ConfirmQuestionWindowScreenshot() = Box(Modifier.fillMaxSize(), Alignment.Center) { ConfirmQuestionPreview() }

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun PlayerTokenFontScale200Screenshot() = PlayerTokenPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun ScoreHomeEmptyFontScale200Screenshot() = ScoreHomeEmptyPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun ScoreHomeSummaryFontScale200Screenshot() = ScoreHomeSummaryPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun PlayerFormEditFontScale200Screenshot() = PlayerFormEditPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun CatastrophePickerFontScale200Screenshot() = CatastrophePickerPreview()

// Phones on their side with Android's gesture bar, which leave the rail just the room it needs at the least.
@Preview(name = "Light", device = "spec:width=800dp,height=360dp,dpi=320", locale = "pt")
@Preview(
    name = "Dark",
    device = "spec:width=800dp,height=360dp,dpi=320",
    locale = "pt",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
annotation class ShortRailPreviews

// And too little for what is coming soon.
@Preview(name = "Light", device = "spec:width=711dp,height=320dp,dpi=320", locale = "pt")
@Preview(
    name = "Dark",
    device = "spec:width=711dp,height=320dp,dpi=320",
    locale = "pt",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
annotation class ShortestRailPreviews

@PreviewTest
@ShortRailPreviews
@Composable
fun CompendiumShortRailScreenshot() = UnderBars(28.dp, 24.dp) { CompendiumPreview() }

@PreviewTest
@ShortRailPreviews
@Composable
fun CompendiumBarAsideScreenshot() = UnderBars(28.dp, 0.dp, left = 48.dp) { CompendiumPreview() }

@PreviewTest
@ShortestRailPreviews
@Composable
fun CompendiumShortestRailScreenshot() = UnderBars(28.dp, 24.dp) { CompendiumPreview() }

@PreviewTest
@ShortRailPreviews
@Composable
fun ScoreHomeShortRailScreenshot() = UnderBars(28.dp, 24.dp) { ScoreHomeSummaryPreview() }

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun ScreenFrameScreenshot() = ScreenFramePreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun CompendiumScreenshot() = CompendiumPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun CompendiumHalfCollapsedScreenshot() = CompendiumHalfCollapsedPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun CardGroupCollapsedScreenshot() = CardGroupCollapsedPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun CardGroupOpenScreenshot() = CardGroupOpenPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun CardGroupCollapsedFontScale200Screenshot() = CardGroupCollapsedPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun CardGroupOpenFontScale200Screenshot() = CardGroupOpenPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun CardDetailScreenshot() = CardDetailPreview()

@PreviewTest
@ShortWindowPreviews
@Composable
fun CardDetailScrolledScreenshot() = UnderStatusBar { CardDetailScrolledPreview() }

@PreviewTest
@ShortWindowPreviews
@Composable
fun FourColorScrolledScreenshot() = UnderStatusBar { FourColorScrolledPreview() }

// With the bar of Android's three buttons below.
@PreviewTest
@ShortWindowPreviews
@SmallWindowPreviews
@Composable
fun CardDetailEndScreenshot() = UnderBars(28.dp, 48.dp) { CardDetailEndPreview() }

@PreviewTest
@ShortWindowPreviews
@Composable
fun CardDetailPastPanelScreenshot() = UnderStatusBar { CardDetailPastPanelPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun CatastropheDetailScreenshot() = CatastropheDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun ActionSmallTokenDetailScreenshot() = ActionSmallTokenDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TrinketBlocksScreenshot() = TrinketBlocksPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun InkBlocksScreenshot() = InkBlocksPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun InkBlocksFontScale200Screenshot() = AtlasTheme { InkBlocksSample() }

@PreviewTest
@PreviewLightDark
@Composable
fun DecorInkBlocksScreenshot() = DecorInkBlocksPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TraitWorldsEndDetailScreenshot() = TraitWorldsEndDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun SubspeciesTokenDetailScreenshot() = SubspeciesTokenDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TraitIconPillsScreenshot() = TraitIconPillsPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun TraitIconPillsFontScale200Screenshot() = TraitIconPillsPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun DualColorDetailScreenshot() = DualColorDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun DualColorDetailFontScale200Screenshot() = DualColorDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun FourColorDetailScreenshot() = FourColorDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun InlineTokensScreenshot() = InlineTokensPreview()

@PreviewTest
@Preview(name = "Light", locale = "pt")
@Preview(name = "Dark", locale = "pt", uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun TranslatedTraitDetailScreenshot() = TranslatedTraitDetailPreview()

@PreviewTest
@Preview(name = "Light", locale = "pt")
@Preview(name = "Dark", locale = "pt", uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun TranslatedCatastropheDetailScreenshot() = TranslatedCatastropheDetailPreview()

@PreviewTest
@Preview(fontScale = 2f, locale = "pt")
@Composable
fun TranslatedTraitDetailFontScale200Screenshot() = AtlasTheme { TranslatedTraitSample() }

@PreviewTest
@PreviewLightDark
@Composable
fun UnofficialNoticeScreenshot() = UnofficialNoticePreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun NoticeScreenshot() = NoticePreview()

// A phone on its side, where the text doesn't fit.
@PreviewTest
@Preview(fontScale = 2f, widthDp = 640, heightDp = 360)
@Composable
fun NoticeShortWindowFontScale200Screenshot() = NoticePreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun AboutScreenshot() = AboutPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun AboutOpenLicenseScreenshot() = AboutOpenLicensePreview()

@PreviewTest
@PreviewLightDark
@Composable
fun AboutScrolledScreenshot() = UnderStatusBar { AboutScrolledPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun AboutUpdateScreenshot() = AboutUpdatePreview()

// Tall enough for every state of the update, at 100% and at 200%.
private const val STATES_HEIGHT = 1480
private const val STATES_HEIGHT_FONT_SCALE_200 = 3000

@PreviewTest
@Preview(name = "Light", widthDp = 360, heightDp = STATES_HEIGHT)
@Preview(
    name = "Dark",
    widthDp = 360,
    heightDp = STATES_HEIGHT,
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun UpdateStickerScreenshot() = UpdateStickerPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun CompendiumUpdateScreenshot() = CompendiumUpdatePreview()

@PreviewTest
@PreviewLightDark
@Composable
fun RoundButtonScreenshot() = RoundButtonPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun SunsetBandScreenshot() = SunsetBandPreview()

@PreviewTest
@Preview(locale = "pt")
@Composable
fun CompendiumPortugueseScreenshot() = CompendiumPreview()

@PreviewTest
@Preview(locale = "pt")
@Composable
fun CardDetailPortugueseScreenshot() = CardDetailPreview()

@PreviewTest
@Preview(locale = "pt")
@Composable
fun CatastropheDetailPortugueseScreenshot() = CatastropheDetailPreview()

@PreviewTest
@Preview(locale = "pt")
@Composable
fun AboutPortugueseScreenshot() = AboutPreview()

@PreviewTest
@Preview(locale = "pt")
@Composable
fun NoticePortugueseScreenshot() = NoticePreview()

@PreviewTest
@Preview(locale = "pt")
@Composable
fun UnofficialNoticePortugueseScreenshot() = UnofficialNoticePreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun CompendiumFontScale200Screenshot() = CompendiumLongNamePreview()

@PreviewTest
@Preview(fontScale = 2f, locale = "pt")
@Composable
fun CompendiumFontScale200PortugueseScreenshot() = CompendiumLongNamePreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun CardDetailFontScale200Screenshot() = CardDetailLongNamePreview()

@PreviewTest
@Preview(name = "Light", device = "spec:width=1280dp,height=800dp,dpi=240")
@Preview(
    name = "Dark",
    device = "spec:width=1280dp,height=800dp,dpi=240",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CardGroupOpenTabletScreenshot() = CardGroupOpenWidePreview()

@PreviewTest
@Preview(device = "spec:width=1280dp,height=800dp,dpi=240")
@Composable
fun CompendiumTabletScreenshot() = CompendiumPreview()

@PreviewTest
@Preview(name = "Light", device = "spec:width=1280dp,height=800dp,dpi=240")
@Preview(
    name = "Dark",
    device = "spec:width=1280dp,height=800dp,dpi=240",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CompendiumUpdateTabletScreenshot() = CompendiumUpdatePreview()

@PreviewTest
@Preview(name = "Light", widthDp = 360, heightDp = STATES_HEIGHT_FONT_SCALE_200, fontScale = 2f, locale = "pt")
@Preview(
    name = "Dark",
    widthDp = 360,
    heightDp = STATES_HEIGHT_FONT_SCALE_200,
    fontScale = 2f,
    locale = "pt",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun UpdateStickerFontScale200PortugueseScreenshot() = UpdateStickerPreview()

// The language with the longest title, which takes two lines at 200%.
@PreviewTest
@Preview(name = "Default", widthDp = 360, heightDp = STATES_HEIGHT, locale = "es")
@Preview(name = "FontScale200", widthDp = 360, heightDp = STATES_HEIGHT_FONT_SCALE_200, fontScale = 2f, locale = "es")
@Composable
fun UpdateStickerSpanishScreenshot() = UpdateStickerPreview()

// One pane of the tablet above: beside a card, the list-detail scene gives the list and the card half the screen each.
private const val PANE = "spec:width=640dp,height=800dp,dpi=240"

@Preview(name = "Light", device = PANE)
@Preview(name = "Dark", device = PANE, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
annotation class PanePreviews

@PreviewTest
@PanePreviews
@Composable
fun CompendiumBesideCardScreenshot() = CompendiumBesideCardPreview()

@PreviewTest
@Preview(device = PANE, locale = "pt", fontScale = 2f)
@Composable
fun CompendiumBesideCardFontScale200Screenshot() = CompendiumBesideCardPreview()

// The narrowest window with room for a card beside the list, 840dp, leaves the list half of it.
private const val NARROWEST_PANE = "spec:width=420dp,height=700dp,dpi=240"

@PreviewTest
@Preview(name = "Light", device = NARROWEST_PANE)
@Preview(name = "Dark", device = NARROWEST_PANE, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", device = NARROWEST_PANE, locale = "es", fontScale = 2f)
@Composable
fun CompendiumBesideCardNarrowestScreenshot() = CompendiumBesideCardPreview()

@PreviewTest
@PanePreviews
@Composable
fun CardBesideListScreenshot() = UnderStatusBar { CardBesideListPreview() }

@PreviewTest
@Preview(device = PANE, locale = "pt")
@Composable
fun CompendiumBesideCardPortugueseScreenshot() = CompendiumBesideCardPreview()

@PreviewTest
@Preview(device = PANE, locale = "pt")
@Composable
fun CardBesideListPortugueseScreenshot() = CardBesideListPreview()

@PreviewTest
@Preview(locale = "es")
@Composable
fun CompendiumSpanishScreenshot() = CompendiumPreview()

@PreviewTest
@Preview(locale = "es")
@Composable
fun CardDetailSpanishScreenshot() = CardDetailPreview()

@PreviewTest
@Preview(locale = "es")
@Composable
fun CatastropheDetailSpanishScreenshot() = CatastropheDetailPreview()

@PreviewTest
@Preview(locale = "es")
@Composable
fun AboutSpanishScreenshot() = AboutPreview()

@PreviewTest
@Preview(locale = "es")
@Composable
fun NoticeSpanishScreenshot() = NoticePreview()

@PreviewTest
@Preview(locale = "es")
@Composable
fun UnofficialNoticeSpanishScreenshot() = UnofficialNoticePreview()

@PreviewTest
@Preview(fontScale = 2f, locale = "es")
@Composable
fun CompendiumFontScale200SpanishScreenshot() = CompendiumLongNamePreview()

@PreviewTest
@Preview(device = PANE, locale = "es")
@Composable
fun CompendiumBesideCardSpanishScreenshot() = CompendiumBesideCardPreview()

@PreviewTest
@Preview(device = PANE, locale = "es")
@Composable
fun CardBesideListSpanishScreenshot() = CardBesideListPreview()

@PreviewTest
@Preview(name = "Light", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun TranslatedTraitDetailSpanishScreenshot() = TranslatedTraitDetailPreview()

@PreviewTest
@Preview(name = "Light", locale = "es")
@Preview(name = "Dark", locale = "es", uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun TranslatedCatastropheDetailSpanishScreenshot() = TranslatedCatastropheDetailPreview()

@PreviewTest
@Preview(fontScale = 2f, locale = "es")
@Composable
fun TranslatedTraitDetailFontScale200SpanishScreenshot() = AtlasTheme { TranslatedTraitSample() }

@PreviewTest
@PreviewLightDark
@Composable
fun CitedCardDetailScreenshot() = CitedCardDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun CitedCardDetailFontScale200Screenshot() = CitedCardDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun PillsScreenshot() = PillsPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun LanguageSelectorScreenshot() = LanguageSelectorPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun HeaderScreenshot() = HeaderPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun HeaderHalfCollapsedScreenshot() = HeaderHalfCollapsedPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun HeaderSurfaceScreenshot() = HeaderSurfacePreview()

@PreviewTest
@RailPreviewLightDark
@Composable
fun HeaderRailScreenshot() = HeaderRailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun SearchFieldScreenshot() = SearchFieldPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun SearchFieldTypedScreenshot() = SearchFieldTypedPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun SetPillScreenshot() = SetPillPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun SetPillFontScale200Screenshot() = SetPillPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun SetsListScreenshot() = SetsListPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun SetsListFontScale200Screenshot() = SetsListPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun SetsChipScreenshot() = SetsChipPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun SetsChipFontScale200Screenshot() = SetsChipPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun FiltersSetsChosenScreenshot() = FiltersSetsChosenPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun FiltersSetsChosenFontScale200Screenshot() = FiltersSetsChosenPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun FiltersScreenshot() = FiltersPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun FiltersGreenScreenshot() = FiltersGreenPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun FiltersAgesScreenshot() = FiltersAgesPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun ColorDiscScreenshot() = ColorDiscPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun KindSegmentsScreenshot() = KindSegmentsPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun KindSegmentsFontScale200Screenshot() = KindSegmentsPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun KindSegmentsClassicScreenshot() = KindSegmentsClassicPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun BirthOfLifeDetailScreenshot() = BirthOfLifeDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun BirthOfLifeDetailFontScale200Screenshot() = BirthOfLifeDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun GenePoolDetailScreenshot() = GenePoolDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun GenePoolDetailFontScale200Screenshot() = GenePoolDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun MeaningOfLifeDetailScreenshot() = MeaningOfLifeDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun MeaningOfLifeDetailFontScale200Screenshot() = MeaningOfLifeDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TreasureDetailScreenshot() = TreasureDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun TreasureDetailFontScale200Screenshot() = TreasureDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TreasureStoryExpandedDetailScreenshot() = TreasureStoryExpandedDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun TreasureStoryExpandedDetailFontScale200Screenshot() = TreasureStoryExpandedDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TrinketDetailScreenshot() = TrinketDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun TrinketDetailFontScale200Screenshot() = TrinketDetailPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun MerchantDetailScreenshot() = MerchantDetailPreview()

@PreviewTest
@Preview(fontScale = 2f)
@Composable
fun MerchantDetailFontScale200Screenshot() = MerchantDetailPreview()

// Large text and narrow windows. 320dp is a common phone with Android's largest display size.

@PreviewTest
@Preview(name = "320dp", widthDp = 320, fontScale = 2f, locale = "pt")
@Preview(name = "360dp", widthDp = 360, fontScale = 2f, locale = "pt")
@Preview(name = "Spanish", widthDp = 320, fontScale = 2f, locale = "es")
@Preview(name = "English", widthDp = 320, fontScale = 2f)
@Composable
fun DockFontScale200Screenshot() = DockPreview()

// The narrowest window with a rail; 592dp is a window of 640dp with Android's buttons at a side.
@PreviewTest
@Preview(name = "Default", widthDp = 600)
@Preview(name = "English", widthDp = 600, fontScale = 2f)
@Preview(name = "Portuguese", widthDp = 600, fontScale = 2f, locale = "pt")
@Preview(name = "Spanish", widthDp = 600, fontScale = 2f, locale = "es")
@Preview(name = "FontScale150", widthDp = 592, fontScale = 1.5f, locale = "pt")
@Composable
fun HeaderRailNarrowScreenshot() = HeaderRailNothingTypedPreview()

@PreviewTest
@Preview(name = "Default", widthDp = 320)
@Preview(name = "FontScale200", widthDp = 320, fontScale = 2f, locale = "pt")
@Composable
fun HeaderNarrowScreenshot() = HeaderPreview()

@Preview(name = "Default", device = "spec:width=320dp,height=640dp,dpi=240")
@Preview(name = "FontScale200", device = "spec:width=320dp,height=640dp,dpi=240", fontScale = 2f, locale = "pt")
annotation class NarrowestWindowPreviews

@PreviewTest
@NarrowestWindowPreviews
@Composable
fun CompendiumNarrowScreenshot() = CompendiumPreview()

private const val SMALL_PHONE = "spec:width=360dp,height=1660dp,dpi=320"

@PreviewTest
@Preview(name = "Light", device = SMALL_PHONE, fontScale = 2f)
@Preview(name = "Dark", device = SMALL_PHONE, fontScale = 2f, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun CompendiumManyNamesScreenshot() = CompendiumManyNamesPreview()

@PreviewTest
@NarrowestWindowPreviews
@Composable
fun CatastrophePickerNarrowScreenshot() = CatastrophePickerPreview()

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", fontScale = 2f)
@Composable
fun CardGroupLongNameScreenshot() = CardGroupLongNamePreview()

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", fontScale = 2f)
@Composable
fun CardThumbLongNamesScreenshot() = CardThumbLongNamesPreview()

@PreviewTest
@Preview(name = "FontScale200", widthDp = 320, fontScale = 2f)
@Composable
fun CardDetailNarrowScreenshot() = CardDetailLongNamePreview()

@PreviewTest
@Preview(name = "Default", widthDp = 360, locale = "pt")
@Preview(name = "Portuguese", widthDp = 360, fontScale = 2f, locale = "pt")
@Preview(name = "Spanish", widthDp = 360, fontScale = 2f, locale = "es")
@Preview(name = "English", widthDp = 360, fontScale = 2f)
@Preview(name = "320dp", widthDp = 320, fontScale = 2f, locale = "pt")
@Composable
fun FiltersNarrowScreenshot() = FiltersPreview()

@PreviewTest
@Preview(name = "FontScale200", widthDp = 320, fontScale = 2f)
@Composable
fun KindSegmentsNarrowScreenshot() = KindSegmentsPreview()

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", fontScale = 2f)
@Composable
fun NameTextScreenshot() = NameTextPreview()

@PreviewTest
@Preview(name = "320dp", device = "spec:width=320dp,height=640dp,dpi=240")
@Preview(name = "360dp", device = "spec:width=360dp,height=640dp,dpi=240")
@Composable
fun ScoreHomeEmptyNarrowScreenshot() = ScoreHomeEmptyPreview()

// Whole, however long the page, in the widths and languages where it breaks first.
@Preview(name = "Portuguese", device = "spec:width=360dp,height=900dp,dpi=240", locale = "pt")
@Preview(name = "Spanish", device = "spec:width=360dp,height=900dp,dpi=240", locale = "es")
@Preview(name = "FontScale130", device = "spec:width=360dp,height=1000dp,dpi=240", fontScale = 1.3f, locale = "pt")
@Preview(name = "FontScale200", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f, locale = "pt")
@Preview(name = "Spanish200", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f, locale = "es")
@Preview(name = "320dp", device = "spec:width=320dp,height=900dp,dpi=240", locale = "pt")
@Preview(name = "320dp200", device = "spec:width=320dp,height=1500dp,dpi=240", fontScale = 2f, locale = "pt")
annotation class LongPagePreviews

@PreviewTest
@LongPagePreviews
@Composable
fun ScoreHomeSummaryWholeScreenshot() = ScoreHomeSummaryPreview()

@PreviewTest
@LongPagePreviews
@Composable
fun ScoreHomeLastStepScreenshot() = ScoreHomeLastStepPreview()

@PreviewTest
@LongPagePreviews
@Composable
fun GameMatchWholeScreenshot() = GameMatchPreview()

@PreviewTest
@LongPagePreviews
@Composable
fun PlayerFormEditWholeScreenshot() = PlayerFormEditPreview()

@Preview(name = "Light", device = "spec:width=1280dp,height=800dp,dpi=240")
@Preview(
    name = "Dark",
    device = "spec:width=1280dp,height=800dp,dpi=240",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
annotation class TabletPreviews

@PreviewTest
@TabletPreviews
@Composable
fun ScoreHomeEmptyTabletScreenshot() = ScoreHomeEmptyPreview()

@PreviewTest
@TabletPreviews
@Composable
fun ScoreHomeSummaryTabletScreenshot() = ScoreHomeSummaryPreview()

@PreviewTest
@TabletPreviews
@Composable
fun GameMatchTabletScreenshot() = GameMatchPreview()

// The smallest phone on its side.
@Preview(name = "Default", device = "spec:width=640dp,height=360dp,dpi=240", locale = "pt")
@Preview(name = "FontScale200", device = "spec:width=640dp,height=360dp,dpi=240", fontScale = 2f, locale = "pt")
@Preview(name = "Spanish200", device = "spec:width=640dp,height=360dp,dpi=240", fontScale = 2f, locale = "es")
annotation class SmallSidewaysPreviews

@PreviewTest
@SmallSidewaysPreviews
@Composable
fun NoticeSidewaysScreenshot() = NoticePreview()

@PreviewTest
@SmallSidewaysPreviews
@Composable
fun GameMatchSidewaysScreenshot() = GameMatchPreview()

@PreviewTest
@SmallSidewaysPreviews
@Preview(name = "Wider", device = "spec:width=914dp,height=411dp,dpi=240", locale = "pt")
@Composable
fun GameMatchSidewaysScrolledScreenshot() = GameMatchScrolledPreview()

@PreviewTest
@SmallSidewaysPreviews
@Composable
fun GameNotSavedSidewaysScreenshot() = GameNotSavedPreview()

@PreviewTest
@Preview(name = "FontScale200", widthDp = 320, heightDp = 1800, fontScale = 2f)
@Composable
fun PlayerTableLongNamesNarrowScreenshot() = PlayerTableLongNamesPreview()

@PreviewTest
@Preview(name = "Portuguese", widthDp = 360, locale = "pt")
@Preview(name = "Spanish", widthDp = 360, locale = "es")
@Preview(name = "320dp", widthDp = 320, locale = "pt")
@Composable
fun StepsHeaderNarrowScreenshot() = StepsHeaderPreview()

// A seat right beside the table, which large text doesn't lift.
@PreviewTest
@Preview(name = "FontScale200", widthDp = 320, fontScale = 2f)
@Composable
fun PlayerTableThreePlayersScreenshot() = PlayerTableThreePlayersPreview()

@PreviewTest
@Preview(name = "Default", device = "spec:width=360dp,height=900dp,dpi=240")
@Preview(name = "FontScale200", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f)
@Composable
fun ScoreHomeLongNamesScreenshot() = ScoreHomeLongNamesPreview()

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", fontScale = 2f)
@Composable
fun WholeWordsTextScreenshot() = WholeWordsTextPreview()

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", fontScale = 2f)
@Composable
fun DiscNumberScreenshot() = DiscNumberPreview()

// As wide as a whole phone, with the list's margins.
@PreviewTest
@Preview(name = "Portuguese", widthDp = 360, fontScale = 2f, locale = "pt")
@Preview(name = "Spanish", widthDp = 411, fontScale = 2f, locale = "es")
@Composable
fun FiltersLongTitleScreenshot() = FiltersLongTitlePreview()

@PreviewTest
@Preview(name = "Portuguese", device = "spec:width=360dp,height=640dp,dpi=240", locale = "pt")
@Preview(name = "Spanish", device = "spec:width=360dp,height=640dp,dpi=240", locale = "es")
@Preview(name = "Spanish320dp", device = "spec:width=320dp,height=640dp,dpi=240", locale = "es")
@Composable
fun NoticeNarrowScreenshot() = NoticePreview()

// Where the line over its title wraps.
@PreviewTest
@Preview(name = "Portuguese", device = "spec:width=360dp,height=640dp,dpi=240", locale = "pt")
@Preview(name = "Spanish320dp", device = "spec:width=320dp,height=640dp,dpi=240", locale = "es")
@Composable
fun CatastrophePickerNarrowTranslatedScreenshot() = CatastrophePickerPreview()

@PreviewTest
@Preview(name = "FontScale200", device = "spec:width=360dp,height=1400dp,dpi=240", fontScale = 2f)
@Composable
fun ScoreHomeWordyNamesScreenshot() = ScoreHomeWordyNamesPreview()
