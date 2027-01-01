package dev.nycocado.atlas.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import dev.nycocado.atlas.R

// A screen's own back button. The screen below takes the taps as soon as this one closes, so the second tap of a double tap
// would reach what is there at the same place, like that screen's own back button.
@Composable
fun BackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    style: RoundButtonStyle = RoundButtonStyle.OnSurface,
) {
    val taps = LocalSecondTaps.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    RoundButton(
        R.drawable.ic_back,
        R.string.back,
        { taps.closing(place[0]?.boundsInRoot() ?: Rect.Zero, onBack) },
        modifier.onPlaced { place[0] = it },
        style,
    )
}
