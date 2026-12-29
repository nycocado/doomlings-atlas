package dev.nycocado.atlas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.unit.IntRect
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// ListTransitionTest as Android draws: once for each of its frames, whatever is laid out by then. Compose's test rule lays out
// again after each frame until nothing changes, and hides a list that only gets to its place some frames later.
@HiltAndroidTest
class ListOnDeviceTest : ListFramesTest() {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var root: ViewRootForTest
    private lateinit var window: View
    private lateinit var drawn: Bitmap
    private val rule = ViewRootForTest.onViewCreatedCallback

    @After
    fun giveTheRuleItsRoots() {
        ViewRootForTest.onViewCreatedCallback = rule
    }

    private fun View.all(): List<View> =
        listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun start(scrolled: Float) {
        // So that the rule doesn't know of it, nor lay it out.
        ViewRootForTest.onViewCreatedCallback = null
        scenario = launchPastNotice()
        scenario.onActivity {
            window = it.window.decorView
            root = window.all().filterIsInstance<ViewRootForTest>().first()
            drawn = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        }
        var left = 500
        while (find("Adorable") == null && left-- > 0) {
            // The cards load in another thread.
            Thread.sleep(10)
            frame()
        }
        settle()
        if (scrolled > 0f) {
            nodes()
                .filter { SemanticsProperties.VerticalScrollAxisRange in it.config }
                .maxBy { it.size.height }
                .config[SemanticsActions.ScrollBy]
                .action!!(0f, scrolled)
            settle()
        }
    }

    private fun nodes() = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)

    private fun find(name: String) = nodes().find { it.description.startsWith("$name,") }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun frame(): PixelMap {
        var drew = false
        val draw = {
            if (!drew) window.draw(Canvas(drawn))
            drew = true
        }
        val listener =
            ViewTreeObserver.OnPreDrawListener {
                draw()
                true
            }
        window.viewTreeObserver.addOnPreDrawListener(listener)
        compose.mainClock.scheduler.advanceTimeBy(16)
        compose.mainClock.scheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        window.viewTreeObserver.removeOnPreDrawListener(listener)
        draw()
        return drawn.copy(Bitmap.Config.ARGB_8888, false).asImageBitmap().toPixelMap()
    }

    private fun settle() = repeat(80) { frame() }

    private fun change(act: () -> Unit): Change {
        val before = frame()
        act()
        val frames = List(28) { frame() }
        settle()
        return Change(before, frames, frame())
    }

    private fun changesAtOnce(
        name: String = "Adorable",
        scrolled: Float = 0f,
        part: PixelMap.() -> IntRect = { whole() },
    ) {
        start(scrolled)
        listOf<() -> Unit>({ open(name) }, { scenario.back() }).forEach { act ->
            val change = change(act)
            change.frames.forEachIndexed { i, frame ->
                val from = listOf(change.before, change.after).map { difference(it, frame, frame.part()) }
                assertEquals("Frame $i: $from", 0.0, from.min(), 0.001)
            }
        }
    }

    private fun fades(
        name: String = "Adorable",
        scrolled: Float = 0f,
        headerCloses: Boolean = false,
    ) {
        start(scrolled)
        listOf<() -> Unit>({ open(name) }, { scenario.back() }).forEach { act ->
            assertOldLeavesFirst(change(act), headerCloses)
        }
    }

    private fun open(name: String) {
        find(name)!!.config[SemanticsActions.OnClick].action!!()
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun aCardChangesTheListAtOnceWithoutAnimations() {
        animations.scaleFactor = 0f
        changesAtOnce()
    }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun soItDoesFromDownTheList() {
        animations.scaleFactor = 0f
        changesAtOnce("Clever", scrolled = 950f)
    }

    @Test
    @Config(qualifiers = PHONE_ON_ITS_SIDE)
    fun soItDoesOnAPhoneOnItsSide() {
        animations.scaleFactor = 0f
        changesAtOnce()
    }

    @Test
    @Config(sdk = [26], qualifiers = FOLDABLE)
    fun soItDoesOnAndroid8() = changesAtOnce("Clever", scrolled = 950f) { list() }

    @Test
    @Config(sdk = [26], qualifiers = PHONE_ON_ITS_SIDE)
    fun soItDoesOnAndroid8OnAPhoneOnItsSide() = changesAtOnce { list() }

    @Test
    @Config(qualifiers = FOLDABLE)
    fun theOldListLeavesFirst() = fades()

    @Test
    @Config(qualifiers = FOLDABLE)
    fun andFromDownTheList() = fades("Clever", scrolled = 950f, headerCloses = true)

    @Test
    @Config(qualifiers = FOLDABLE_AT_NIGHT)
    fun andInTheDarkTheme() = fades()

    @Test
    @Config(qualifiers = FOLDABLE_AT_NIGHT)
    fun andInTheDarkThemeFromDownTheList() = fades("Clever", scrolled = 950f, headerCloses = true)

    @Test
    @Config(qualifiers = TABLET)
    fun andOnATablet() = fades("Clever", scrolled = 500f)

    @Test
    @Config(qualifiers = PHONE_ON_ITS_SIDE)
    fun andOnAPhoneOnItsSide() = fades(headerCloses = true)
}
