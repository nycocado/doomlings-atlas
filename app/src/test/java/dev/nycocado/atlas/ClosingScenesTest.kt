package dev.nycocado.atlas

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.scene.SinglePaneSceneStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ClosingScenesTest {
    private fun scene(settings: Any) =
        with(ClosingScreens(SinglePaneSceneStrategy(), settings, BackStack(NavBackStack(CompendiumKey)) { false })) {
            SceneStrategyScope<NavKey>().calculateScene(listOf(NavEntry(CompendiumKey) {}))
        }

    // Or NavDisplay would keep the panes of a window that has since been folded.
    @Test
    fun aSceneIsTheSameOneOnlyWithTheSamePanes() {
        assertEquals(scene("half and half"), scene("half and half"))
        assertNotEquals(scene("half and half"), scene("around the fold"))
    }
}
