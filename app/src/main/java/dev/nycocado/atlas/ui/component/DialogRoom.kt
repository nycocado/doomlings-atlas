package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.nycocado.atlas.ui.theme.MaxWidth
import dev.nycocado.atlas.ui.theme.Space

// The width of a dialog, its room to the window's edge and the gap between its parts. Large text in a short window takes
// nearly all of the window, so that what the dialog says shows along with its buttons.
@Composable
internal fun DialogRoom(content: @Composable (modifier: Modifier, gap: Dp) -> Unit) =
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val tight = maxHeight < ShortWindow && LocalDensity.current.fontScale > 1f
        val room = if (tight) Space.s3 else Space.s6
        content(
            Modifier.widthIn(max = if (tight) MaxWidth.content else MaxWidth.compact).padding(room),
            if (tight) Space.s3 else Space.s5,
        )
    }
