package dev.nycocado.atlas

import dev.nycocado.atlas.ui.component.DockTab
import dev.nycocado.atlas.ui.component.TabsWithScreen

// The features main holds unfinished, set by each build type (docs/development.md#unfinished-features).
data class FeatureFlags(
    // The dock's Score tab, until #274 finishes it.
    val score: Boolean,
) {
    // The dock's tabs this build opens.
    val tabs = TabsWithScreen.filter { it != DockTab.Score || score }
}
