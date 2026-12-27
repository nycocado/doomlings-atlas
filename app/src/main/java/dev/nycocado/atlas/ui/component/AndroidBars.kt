package dev.nycocado.atlas.ui.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable

// What Android keeps for itself at the window's edges: its bars and the camera cutout. What a player reads or taps stays
// clear of it on every side; backgrounds run under it.
internal val WindowInsets.Companion.androidBars: WindowInsets
    @Composable get() = systemBars.union(displayCutout)
