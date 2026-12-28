package dev.nycocado.atlas.ui.theme

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import dev.nycocado.atlas.scoring.GameHeaderPreview
import dev.nycocado.atlas.scoring.GameMatchChoosingSeatPreview
import dev.nycocado.atlas.scoring.GameMatchFullPreview
import dev.nycocado.atlas.scoring.GameMatchFullScrolledPreview
import dev.nycocado.atlas.scoring.GameNotSavedFullPreview
import dev.nycocado.atlas.scoring.ScoreHomeEmptyPreview
import dev.nycocado.atlas.scoring.ScoreHomeFullPreview
import dev.nycocado.atlas.scoring.ScoreHomeNoPlayersPreview
import dev.nycocado.atlas.scoring.ScoreHomeNotSavedFullPreview
import dev.nycocado.atlas.scoring.TwoColumnsPreview
import dev.nycocado.atlas.ui.component.RailPreviewLightDark

// The scoring screens where they have two columns, which TabletPreviews shows too.

private const val SIDEWAYS = "spec:width=891dp,height=411dp,dpi=240"
private const val NARROWEST = "spec:width=840dp,height=700dp,dpi=240"

// A common phone on its side, with Android's gesture bar.
@Preview(name = "Light", device = SIDEWAYS, locale = "pt")
@Preview(name = "Dark", device = SIDEWAYS, locale = "pt", uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", device = SIDEWAYS, locale = "pt", fontScale = 2f)
annotation class WideSidewaysPreviews

@Preview(name = "Narrowest", device = NARROWEST, locale = "pt")
@Preview(name = "NarrowestFontScale200", device = NARROWEST, locale = "pt", fontScale = 2f)
@Preview(name = "Short", device = "spec:width=960dp,height=600dp,dpi=240", locale = "es")
@Preview(name = "FontScale200", device = "spec:width=1280dp,height=800dp,dpi=240", locale = "es", fontScale = 2f)
annotation class WideWindowPreviews

@PreviewTest
@RailPreviewLightDark
@Preview(name = "Middle", widthDp = 1280, locale = "es")
@Preview(name = "FontScale200", widthDp = 1280, fontScale = 2f, locale = "pt")
@Composable
fun GameHeaderScreenshot() = GameHeaderPreview()

@PreviewTest
@RailPreviewLightDark
@Composable
fun TwoColumnsScreenshot() = TwoColumnsPreview()

@PreviewTest
@WideSidewaysPreviews
@Composable
fun ScoreHomeEmptyWideSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { ScoreHomeEmptyPreview() }

@PreviewTest
@WideSidewaysPreviews
@Composable
fun ScoreHomeWideSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { ScoreHomeFullPreview() }

@PreviewTest
@WideSidewaysPreviews
@Composable
fun GameMatchWideSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { GameMatchFullPreview() }

@PreviewTest
@WideSidewaysPreviews
@Preview(name = "Short", device = "spec:width=960dp,height=600dp,dpi=240", locale = "es")
@Composable
fun GameMatchChoosingSeatWideScreenshot() = UnderBars(24.dp, 24.dp) { GameMatchChoosingSeatPreview() }

@PreviewTest
@WideWindowPreviews
@Composable
fun ScoreHomeEmptyWideScreenshot() = ScoreHomeEmptyPreview()

@PreviewTest
@TabletPreviews
@WideWindowPreviews
@Composable
fun ScoreHomeWideScreenshot() = ScoreHomeFullPreview()

@PreviewTest
@TabletPreviews
@WideWindowPreviews
@Composable
fun GameMatchWideScreenshot() = GameMatchFullPreview()

@PreviewTest
@TabletPreviews
@Composable
fun ScoreHomeNoPlayersWideScreenshot() = ScoreHomeNoPlayersPreview()

// At the end of the scroll, where only the band of the header is gone.
@PreviewTest
@WideSidewaysPreviews
@Preview(name = "Short", device = "spec:width=960dp,height=600dp,dpi=240", locale = "es")
@Composable
fun GameMatchWideScrolledScreenshot() = UnderBars(24.dp, 24.dp) { GameMatchFullScrolledPreview() }

@PreviewTest
@WideSidewaysPreviews
@Preview(name = "Short", device = "spec:width=960dp,height=600dp,dpi=240", locale = "es")
@Composable
fun GameNotSavedWideScreenshot() = UnderBars(24.dp, 24.dp) { GameNotSavedFullPreview() }

@PreviewTest
@WideSidewaysPreviews
@Preview(name = "Short", device = "spec:width=960dp,height=600dp,dpi=240", locale = "es")
@Composable
fun ScoreHomeNotSavedWideScreenshot() = UnderBars(24.dp, 24.dp) { ScoreHomeNotSavedFullPreview() }
