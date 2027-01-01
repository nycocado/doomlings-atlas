package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

// Long enough for TalkBack to take what an Announcement says.
internal const val SAYING_MILLIS = 5_000L

// Between saying a thing and saying it again. Compose looks for what changed every 100 ms.
internal const val SILENCE_MILLIS = 200L

// What TalkBack reads out as it changes, with nothing to see. It has to be on every screen, always: TalkBack only hears a change
// in a node that was there before. What was said is taken away after SAYING_MILLIS, or TalkBack would find it on every screen.
@Composable
internal fun Announcement(saying: AnnotatedString?) =
    // Android leaves a node with no size out of what TalkBack knows.
    Box(
        // As small also where what is around it would stretch it over the page: TalkBack doesn't get to what another node covers.
        Modifier.wrapContentSize(Alignment.TopStart).size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            // After everything else in the window: TalkBack puts its first focus on the first text or control of what opens.
            traversalIndex = Float.MAX_VALUE
            // A text, as a description can't say its language.
            saying?.let { text = it }
        },
    )
