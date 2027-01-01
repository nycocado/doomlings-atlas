package dev.nycocado.atlas.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object Space {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
}

// radius-card-sm, radius-card-lg, radius-md and radius-lg, for what draws its own rounded corners.
val CardSmRadius = 10.dp
val CardLgRadius = 16.dp
val MdRadius = 22.dp
val LgRadius = 32.dp

// radius-full is CircleShape.
object Radius {
    val cardSm = RoundedCornerShape(CardSmRadius)
    val cardLg = RoundedCornerShape(CardLgRadius)
    val md = RoundedCornerShape(MdRadius)
    val lg = RoundedCornerShape(LgRadius)
}

object Stroke {
    val thin = 2.dp
    val sticker = 2.5.dp
    val strong = 3.dp
}

object Shadow {
    val sticker = 3.dp
    val stickerLg = 5.dp
}

object MaxWidth {
    // The grid and header on wide windows; their controls stay within content, but for a row of kinds that needs more.
    val wide = 1040.dp
    val content = 640.dp
    val compact = 480.dp
}

// Sizes the design repeats: the touch target is Compose's own 48dp minimum, written out.
object Sizes {
    val touchTarget = 48.dp
    val icon = 22.dp
    val pointsBadge = 68.dp
    val dock = 64.dp
    val searchField = 52.dp
}
