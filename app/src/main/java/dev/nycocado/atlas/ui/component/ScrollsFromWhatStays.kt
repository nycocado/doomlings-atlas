package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

// On buttons that stay where they are while the page scrolls: a finger that starts on them scrolls it too.
@Composable
internal fun Modifier.scrollsFromWhatStays(
    page: ScrollableState,
    overscroll: OverscrollEffect?,
): Modifier =
    scrollable(
        remember(page) { NeverUnderWay(page) },
        Orientation.Vertical,
        remember(overscroll) { overscroll?.let { NeverInProgress(it) } },
        reverseDirection = true,
        bringIntoViewSpec = StaysPut,
    )

// A touch while a page moves only stops it. The buttons don't move with it, so a tap on them counts all the same.
private class NeverUnderWay(
    page: ScrollableState,
) : ScrollableState by page {
    override val isScrollInProgress get() = false
}

private class NeverInProgress(
    effect: OverscrollEffect,
) : OverscrollEffect by effect {
    override val isInProgress get() = false
}

// They are always in sight, so the page doesn't move as one takes the focus.
private object StaysPut : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ) = 0f
}
