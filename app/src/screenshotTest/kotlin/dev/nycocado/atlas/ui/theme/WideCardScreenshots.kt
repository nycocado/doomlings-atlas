package dev.nycocado.atlas.ui.theme

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import android.content.res.Configuration.UI_MODE_TYPE_NORMAL
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import dev.nycocado.atlas.carddetail.CardDetailPastPanelPreview
import dev.nycocado.atlas.carddetail.DualColorDetailPreview
import dev.nycocado.atlas.carddetail.LongNameWithPointsPreview
import dev.nycocado.atlas.carddetail.TranslatedTraitDetailPreview

// The card where its text goes beside it, and where the text is a column under it.

private const val UPRIGHT = "spec:width=800dp,height=1280dp,dpi=240"
private const val LOW = "spec:width=840dp,height=360dp,dpi=240"

@Preview(name = "Light", device = UPRIGHT)
@Preview(name = "Dark", device = UPRIGHT, uiMode = UI_MODE_NIGHT_YES or UI_MODE_TYPE_NORMAL)
@Preview(name = "FontScale200", device = UPRIGHT, fontScale = 2f)
annotation class UprightTabletPreviews

@PreviewTest
@TabletPreviews
@Preview(name = "FontScale200", device = "spec:width=1280dp,height=800dp,dpi=240", fontScale = 2f)
@Composable
fun CardTabletScreenshot() = UnderBars(24.dp, 24.dp) { DualColorDetailPreview() }

@PreviewTest
@WideSidewaysPreviews
@Composable
fun CardSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { DualColorDetailPreview() }

@PreviewTest
@WideSidewaysPreviews
@Composable
fun CardLanguagesSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { TranslatedTraitDetailPreview() }

// The badge stays at the name's first line, where the name takes more than one.
@PreviewTest
@Preview(name = "FontScale200", device = "spec:width=891dp,height=411dp,dpi=240", fontScale = 2f)
@Composable
fun CardLongNameSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { LongNameWithPointsPreview() }

@PreviewTest
@WideSidewaysPreviews
@Composable
fun CardScrolledSidewaysScreenshot() = UnderBars(24.dp, 24.dp) { CardDetailPastPanelPreview() }

// The narrowest window with the text beside the card, and a low one, with Android's buttons at its side.
@PreviewTest
@Preview(name = "Default", device = LOW)
@Preview(name = "FontScale200", device = LOW, fontScale = 2f)
@Composable
fun CardLowWindowScreenshot() = UnderBars(24.dp, 0.dp, left = 48.dp) { DualColorDetailPreview() }

@PreviewTest
@UprightTabletPreviews
@Composable
fun CardUprightTabletScreenshot() = UnderBars(24.dp, 24.dp) { DualColorDetailPreview() }
