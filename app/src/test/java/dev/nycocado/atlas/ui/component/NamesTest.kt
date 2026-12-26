package dev.nycocado.atlas.ui.component

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

class NamesTest {
    // Glyphs as wide as whole pixels, as Android draws them and Robolectric doesn't.
    private fun Density.width(
        glyphs: List<Float>,
        style: TextStyle,
    ) = glyphs.sumOf { (it * style.fontSize.toPx()).roundToInt() }

    @Test
    fun aShrunkTextFitsItsLineAtEveryWidth() {
        val words = (4..16).map { length -> List(length) { 0.25f + (it * 7 + length) % 13 * 0.05f } }
        val tooWide = mutableListOf<String>()
        listOf(1f, 1.3f, 2f).map { Density(2f, it) }.forEach { density ->
            listOf(11.sp, 16.sp, 28.sp, 34.sp).map { TextStyle(fontSize = it, lineHeight = it) }.forEach { style ->
                words.forEach { word ->
                    // From where the word fits at the smallest size, 10dp.
                    val least = density.width(word, TextStyle(fontSize = with(density) { 10.dp.toSp() })) + word.size
                    (least..500).forEach { room ->
                        val fits = style.fitting(room, density) { density.width(word, it) + 1f }
                        val width = density.width(word, fits)
                        if (width > room) tooWide += "$width in $room, from ${style.fontSize} at ${density.fontScale}"
                    }
                }
            }
        }
        assertEquals(emptyList<String>(), tooWide)
    }
}
