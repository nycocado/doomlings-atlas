package dev.nycocado.atlas.ui.theme

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import dev.nycocado.atlas.scoring.CardSheetCatastrophesPreview
import dev.nycocado.atlas.scoring.CardSheetLongTextPreview
import dev.nycocado.atlas.scoring.CardSheetScrollsPreview
import dev.nycocado.atlas.scoring.CardSheetTraitsPreview
import dev.nycocado.atlas.scoring.CatastropheSheetsPreview
import dev.nycocado.atlas.scoring.GamePilesEmptyPreview
import dev.nycocado.atlas.scoring.GamePilesFullPreview
import dev.nycocado.atlas.scoring.GamePilesFullScrolledPreview
import dev.nycocado.atlas.scoring.GamePilesMissingPreview
import dev.nycocado.atlas.scoring.GamePilesNoPlayersPreview
import dev.nycocado.atlas.scoring.GamePilesNoScorePreview
import dev.nycocado.atlas.scoring.GamePilesNotSavedPreview
import dev.nycocado.atlas.scoring.GamePilesPreview
import dev.nycocado.atlas.scoring.GamePilesScrolledPreview
import dev.nycocado.atlas.scoring.GamePilesSixPlayersPreview
import dev.nycocado.atlas.scoring.PileAnswersPreview
import dev.nycocado.atlas.scoring.PileQuestionsPreview
import dev.nycocado.atlas.scoring.PlayerTabsPreview
import dev.nycocado.atlas.scoring.TraitPickerGroupOpenPreview
import dev.nycocado.atlas.scoring.TraitPickerNothingFoundPreview
import dev.nycocado.atlas.scoring.TraitPickerPreview
import dev.nycocado.atlas.scoring.TraitPickerScrolledPreview

// The Piles step of the score, with the pickers and the sheets it opens.

// All of a page that scrolls.
private const val WHOLE = "spec:width=390dp,height=2400dp,dpi=240"

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun GamePilesScreenshot() = GamePilesPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@NarrowestWindowPreviews
@Composable
fun GamePilesMissingScreenshot() = GamePilesMissingPreview()

@PreviewTest
@Preview(name = "Light", device = WHOLE, locale = "pt")
@Preview(name = "Dark", device = WHOLE, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", device = "spec:width=360dp,height=5000dp,dpi=160", fontScale = 2f, locale = "pt")
@Composable
fun GamePilesFullScreenshot() = GamePilesFullPreview()

// The button that leads to the missing answers waits for the first layout, so the frames after it are played.

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun GamePilesScrolledScreenshot() = Tabbed(0) { GamePilesScrolledPreview() }

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", device = "spec:width=360dp,height=800dp,dpi=240", fontScale = 2f, locale = "pt")
@Preview(name = "Tablet", device = "spec:width=1280dp,height=800dp,dpi=160")
@Composable
fun GamePilesMissingAtTheEndScreenshot() = Tabbed(0) { GamePilesFullScrolledPreview() }

@PreviewTest
@PreviewLightDark
@NarrowestWindowPreviews
@Composable
fun GamePilesSixPlayersScreenshot() = GamePilesSixPlayersPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun GamePilesEmptyScreenshot() = GamePilesEmptyPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun GamePilesNoScoreScreenshot() = GamePilesNoScorePreview()

@PreviewTest
@PreviewLightDark
@Composable
fun GamePilesNoPlayersScreenshot() = GamePilesNoPlayersPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun GamePilesNotSavedScreenshot() = GamePilesNotSavedPreview()

@PreviewTest
@TabletPreviews
@WideWindowPreviews
@Composable
fun GamePilesWideScreenshot() = GamePilesFullPreview()

@PreviewTest
@WideSidewaysPreviews
@Composable
fun GamePilesWideSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { GamePilesFullPreview() }

@PreviewTest
@WideSidewaysPreviews
@Composable
fun GamePilesSixPlayersWideSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { GamePilesSixPlayersPreview() }

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", widthDp = 360, fontScale = 2f, locale = "pt")
@Composable
fun PlayerTabsScreenshot() = PlayerTabsPreview()

@PreviewTest
@Preview(name = "Light", heightDp = 1800)
@Preview(name = "Dark", heightDp = 1800, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", device = "spec:width=360dp,height=3300dp,dpi=160", fontScale = 2f, locale = "pt")
@Preview(
    name = "FontScale200Narrowest",
    device = "spec:width=320dp,height=3600dp,dpi=160",
    fontScale = 2f,
    locale = "es",
)
@Composable
fun PileQuestionsScreenshot() = PileQuestionsPreview()

@PreviewTest
@Preview(name = "Light", heightDp = 2240)
@Preview(name = "Dark", heightDp = 2240, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", device = "spec:width=360dp,height=4000dp,dpi=160", fontScale = 2f, locale = "pt")
@Composable
fun PileAnswersScreenshot() = PileAnswersPreview()

@PreviewTest
@Preview(name = "Light", heightDp = 1500, locale = "pt")
@Preview(name = "Dark", heightDp = 1500, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun CardSheetTraitsScreenshot() = CardSheetTraitsPreview()

@PreviewTest
@Preview(name = "Light", heightDp = 2000, locale = "pt")
@Preview(name = "Dark", heightDp = 2000, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Composable
fun CardSheetCatastrophesScreenshot() = CardSheetCatastrophesPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun CardSheetLongTextScreenshot() = CardSheetLongTextPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun CardSheetScrollsScreenshot() = CardSheetScrollsPreview()

@PreviewTest
@Preview(name = "Light", heightDp = 1800, locale = "pt")
@Preview(name = "Dark", heightDp = 1800, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", widthDp = 360, heightDp = 3900, fontScale = 2f, locale = "pt")
@Preview(
    name = "DarkFontScale200",
    widthDp = 360,
    heightDp = 3400,
    fontScale = 2f,
    locale = "es",
    uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL,
)
@Composable
fun CatastropheSheetsScreenshot() = CatastropheSheetsPreview()

// The controls of the step with a keyboard's focus. The frames that Tab plays also bring the button that leads to the missing
// answer, which waits for the first layout.

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", device = "spec:width=360dp,height=640dp,dpi=240", fontScale = 2f, locale = "pt")
@Composable
fun PlayerFocusedScreenshot() = Tabbed(6) { GamePilesMissingPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun PileCardFocusedScreenshot() = Tabbed(10) { GamePilesMissingPreview() }

@PreviewTest
@PreviewLightDark
@Preview(name = "FontScale200", device = "spec:width=360dp,height=1200dp,dpi=240", fontScale = 2f, locale = "pt")
@Composable
fun MissingAnswerFocusedScreenshot() = Tabbed(8) { GamePilesMissingPreview() }

@Preview(name = "Light", heightDp = 1800)
@Preview(name = "Dark", heightDp = 1800, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
private annotation class QuestionsPreviews

@PreviewTest
@QuestionsPreviews
@Composable
fun AskingCardFocusedScreenshot() = Tabbed(1) { PileQuestionsPreview() }

@PreviewTest
@QuestionsPreviews
@Composable
fun SegmentFocusedScreenshot() = Tabbed(13) { PileQuestionsPreview() }

@PreviewTest
@QuestionsPreviews
@Composable
fun CatastropheOptionFocusedScreenshot() = Tabbed(16) { PileQuestionsPreview() }

@PreviewTest
@QuestionsPreviews
@Composable
fun SizeFocusedScreenshot() = Tabbed(19) { PileQuestionsPreview() }

@PreviewTest
@QuestionsPreviews
@Composable
fun StepperFocusedScreenshot() = Tabbed(33) { PileQuestionsPreview() }

@PreviewTest
@PreviewLightDark
@Composable
fun DimmedCardFocusedScreenshot() = Tabbed(5) { TraitPickerPreview() }

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Preview(name = "Spanish", locale = "es")
@Composable
fun TraitPickerScreenshot() = TraitPickerPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TraitPickerScrolledScreenshot() = TraitPickerScrolledPreview()

@PreviewTest
@PreviewLightDark
@Composable
fun TraitPickerGroupOpenScreenshot() = TraitPickerGroupOpenPreview()

@PreviewTest
@PreviewLightDark
@SmallWindowPreviews
@Composable
fun TraitPickerNothingFoundScreenshot() = TraitPickerNothingFoundPreview()

@PreviewTest
@TabletPreviews
@Composable
fun TraitPickerTabletScreenshot() = TraitPickerPreview()
