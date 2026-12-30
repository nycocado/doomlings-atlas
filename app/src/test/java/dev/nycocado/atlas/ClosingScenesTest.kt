package dev.nycocado.atlas

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.SceneStrategyScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ClosingScenesTest {
    private fun scene(vararg screens: NavKey) =
        with(ClosingScreens(BackStack(NavBackStack(*screens)))) {
            SceneStrategyScope<NavKey>().calculateScene(screens.map { NavEntry(it) {} })
        }

    // The entries are new each time.
    @Test
    fun aSceneIsTheSameOneOnlyOverTheSameScreens() {
        assertEquals(scene(CompendiumKey, AboutKey), scene(CompendiumKey, AboutKey))
        assertNotEquals(scene(CompendiumKey, AboutKey), scene(CompendiumKey, ScoreKey, AboutKey))
    }
}
