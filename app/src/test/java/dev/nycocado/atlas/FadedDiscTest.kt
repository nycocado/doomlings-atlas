package dev.nycocado.atlas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.component.PlayerDisc
import dev.nycocado.atlas.ui.component.TokenSize
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.math.sqrt

// Android 8 cuts whatever a faded layer draws outside its size, where the disc has its shadow.
@HiltAndroidTest
class FadedDiscTest : AtlasBehaviorTest() {
    @Test
    @Config(sdk = [26])
    fun onAndroid8TheShadowOfATakenGenePoolIsWhole() = assertTheShadowIsWhole()

    @Test
    fun theShadowOfATakenGenePoolIsWhole() = assertTheShadowIsWhole()

    private fun assertTheShadowIsWhole() {
        launch().onActivity { activity ->
            val view = ComposeView(activity)
            activity.setContentView(view)
            view.setContent {
                AtlasTheme(dark = false) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(20.dp)) {
                        PlayerDisc(
                            "classic/gene-pools/blue",
                            "classic/gene-pools/blue.webp",
                            TokenSize.match,
                            dimmed = true,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val screen = compose.onRoot().captureToImage().toPixelMap()

        // From the disc's middle: past its edge and short of the shadow's, to the right, down, and between the two.
        val middle = 20.dp + TokenSize.match / 2
        val out = TokenSize.match / 2 + 1.5.dp
        val slant = out * (1 / sqrt(2f))
        listOf(out to 4.dp, 4.dp to out, slant to slant).forEach { (x, y) ->
            val color =
                with(compose.density) { screen[(middle + x).roundToPx(), (middle + y).roundToPx()] }
            assertTrue("$x, $y: $color", color.luminance() in 0.3f..0.7f)
        }
    }
}
