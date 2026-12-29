package dev.nycocado.atlas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.cardImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config

private const val FIRST_FRAMES = 8

// The picture of a card that opens, before Coil has read it. Age of Dracula cites Vampirism
// (assets/doomlings/classic/cards.json).
@OptIn(DelicateCoilApi::class)
@HiltAndroidTest
@Config(qualifiers = "w1280dp-h800dp-xhdpi")
class CardPictureTest : AtlasBehaviorTest() {
    // No request gets past it while it is held, as if reading the picture took that long.
    private val held = MutableStateFlow(false)
    private val pictures =
        ImageLoader
            .Builder(context)
            .components {
                add(
                    Interceptor { chain ->
                        held.first { !it }
                        chain.proceed()
                    },
                )
            }.build()

    @Before
    fun holdPictures() = SingletonImageLoader.setUnsafe(pictures)

    @After
    fun giveCoilBack() = SingletonImageLoader.reset()

    private fun awaitRead(image: String) =
        compose.waitUntil("$image is read", 10_000) {
            pictures.memoryCache?.get(MemoryCache.Key(cardImage(image))) != null
        }

    // Whether the middle of the open card has one color, as its sticker does without a picture.
    private fun isBlank(): Boolean {
        val page = compose.onNode(cardPage).fetchSemanticsNode().boundsInRoot
        val screen =
            compose
                .onAllNodes(isRoot())
                .onFirst()
                .captureToImage()
                .toPixelMap()
        val step = with(compose.density) { 8.dp.toPx() }
        // The panel is 420dp tall and the card is in its middle.
        val middle = Offset(page.center.x, page.top + with(compose.density) { 210.dp.toPx() })
        val colors =
            (-6..6).flatMap { x ->
                (-9..9).map { y -> screen[(middle.x + x * step).toInt(), (middle.y + y * step).toInt()] }
            }
        return colors.toSet().size == 1
    }

    @Test
    fun aCardSwappedInBesideTheListHasThePictureOfItsThumbnailAtOnce() {
        launchPastNotice()
        card("Adorable").performClick()
        awaitRead("classic/traits/appealing.webp")
        awaitRead("classic/traits/adorable.webp")
        compose.waitForIdle()
        assertFalse(isBlank())

        held.value = true
        compose.mainClock.autoAdvance = false
        card("Appealing").performClick()
        compose.mainClock.advanceTimeUntil {
            detailOf("Appealing").isDisplayed()
        }

        repeat(FIRST_FRAMES) {
            assertFalse("blank in frame $it", isBlank())
            compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test
    fun aCitedCardOpensWithItsPicture() {
        held.value = true
        launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).performClick()
        compose.waitForIdle()
        // Without a picture anywhere, the card opens all the same.
        assertTrue(isBlank())
        held.value = false
        awaitRead("classic/traits/vampirism.webp")

        held.value = true
        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()

        detailOf("Vampirism").assertIsDisplayed()
        compose.waitForIdle()
        assertFalse(isBlank())
    }
}
