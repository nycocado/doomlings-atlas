package dev.nycocado.atlas.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.nycocado.atlas.R

private fun variable(
    res: Int,
    vararg weights: FontWeight,
) = FontFamily(
    weights.map {
        Font(res, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private val Display = variable(R.font.fredoka, FontWeight.SemiBold, FontWeight.Bold)
private val Sans = variable(R.font.atkinson_hyperlegible_next, FontWeight.Normal, FontWeight.SemiBold, FontWeight.Bold)

private const val TABULAR = "tnum"

object AtlasTypography {
    val display =
        TextStyle(
            fontFamily = Display,
            fontSize = 36.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.01).em,
        )
    val headline = TextStyle(fontFamily = Display, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
    val titleLg =
        TextStyle(fontFamily = Display, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val titleMd =
        TextStyle(fontFamily = Display, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val numeralXl =
        TextStyle(
            fontFamily = Display,
            fontSize = 64.sp,
            lineHeight = 56.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
            fontFeatureSettings = TABULAR,
        )
    val numeralLg =
        TextStyle(
            fontFamily = Display,
            fontSize = 32.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = TABULAR,
        )
    val numeral =
        TextStyle(
            fontFamily = Display,
            fontSize = 28.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = TABULAR,
        )
    val numeralSm =
        TextStyle(
            fontFamily = Display,
            fontSize = 20.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = TABULAR,
        )
    val bodyLg = TextStyle(fontFamily = Sans, fontSize = 18.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
    val bodyMd = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    val bodySm = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
    val labelLg = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    val labelSm = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
}

// For a sentence, a button's label or a hint of the interface. Large text leaves few words to a line, and the last line would
// often be one word alone: its lines are about as long as each other instead. At 100% they stay as designed.
@Composable
internal fun TextStyle.evenInLargeText() =
    if (LocalDensity.current.fontScale > 1f) copy(lineBreak = LineBreak.Heading) else this

// For one whose last word is alone all the same: its last two stay on one line. Of two words, each can have its own.
@Composable
internal fun String.endsTogetherInLargeText() =
    if (LocalDensity.current.fontScale > 1f && count { it == ' ' } > 1) {
        "${substringBeforeLast(' ')}\u00A0${substringAfterLast(' ')}"
    } else {
        this
    }
