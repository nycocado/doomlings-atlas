package dev.nycocado.atlas

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.cardpane.ListChange
import dev.nycocado.atlas.cardpane.ListPicturePrototype
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

// PROTOTYPE for #443: writes each frame of a card opening and closing beside the list.
@HiltAndroidTest
class PrototypeFramesTest : AtlasBehaviorTest() {
    @Test
    @Config(qualifiers = "w852dp-h883dp-mdpi")
    fun foldable() = record("foldable")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun tablet() = record("tablet")

    private fun record(window: String) {
        val scenario = launchPastNotice()
        ListChange.entries.filter { it.name in System.getenv("PROTOTYPE_MODES").orEmpty() }.forEach { mode ->
            ListPicturePrototype.mode = mode
            compose.waitForIdle()
            Thread.sleep(1500)
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            frame(window, mode, "open", 0)
            card("Adorable").performClick()
            frames(window, mode, "open")
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            Thread.sleep(1500)
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            frame(window, mode, "close", 0)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            frames(window, mode, "close")
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
        }
    }

    private fun frames(
        window: String,
        mode: ListChange,
        what: String,
    ) = (1..28).forEach {
        compose.mainClock.advanceTimeByFrame()
        frame(window, mode, what, it)
    }

    private fun frame(
        window: String,
        mode: ListChange,
        what: String,
        number: Int,
    ) {
        val image = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        val folder = File(System.getenv("PROTOTYPE_FRAMES")!!, "$window-$mode-$what").apply { mkdirs() }
        File(folder, "%02d.png".format(number)).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
