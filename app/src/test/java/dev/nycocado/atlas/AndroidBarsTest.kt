package dev.nycocado.atlas

import android.view.Gravity
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withJson
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertThrows
import org.junit.Test
import org.robolectric.annotation.Config

private const val SIDEWAYS = "w891dp-h411dp-land-xxhdpi"

// What a player reads or taps is clear of Android's bars.
@HiltAndroidTest
class AndroidBarsTest : AtlasBehaviorTest() {
    @Test
    fun theCompendiumIsClearOfTheBars() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()

        assertClearOfBars()
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun theCompendiumIsClearOfABarAtTheSide() {
        showBars(NavigationBarSide.Left)
        launchPastNotice()

        assertClearOfBars()
    }

    // On a window where About scrolls before its licenses have loaded.
    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun aboutIsClearOfTheBarsFromStartToEnd() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        button(R.string.about).performClick()

        assertClearOfBars()
        scrollToEnd(hasText(lastLibrary()))
        assertClearOfBars()
    }

    // On a window short enough for the card to scroll.
    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xhdpi")
    fun aCardIsClearOfTheBarsFromStartToEnd() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        card("Adorable").performClick()

        assertClearOfBars()
        scrollToEnd(hasText(string(R.string.unofficial_notice)))
        assertClearOfBars()
    }

    @Test
    fun theScoreTabAndItsGameAreClearOfTheBars() {
        showBars(NavigationBarSide.Below)
        launchPastNotice()
        button(R.string.dock_score).performClick()
        assertClearOfBars()

        button(R.string.new_game).performClick()
        assertClearOfBars()

        button(R.string.add_player).performClick()
        assertClearOfBars()
    }

    // The check is only worth running if it can fail: the rest is its proof, for each bar and each kind of content.
    @Test
    fun aTextUnderTheStatusBarFails() = failsUnder(NavigationBarSide.Below, Gravity.TOP, "24dp at the top")

    @Test
    fun aTextUnderTheBarBelowFails() = failsUnder(NavigationBarSide.Below, Gravity.BOTTOM, "48dp at the bottom")

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun aTextUnderTheBarAtTheLeftFails() =
        failsUnder(NavigationBarSide.Left, Gravity.LEFT or Gravity.CENTER_VERTICAL, "48dp at the left")

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun aTextUnderTheBarAtTheRightFails() =
        failsUnder(NavigationBarSide.Right, Gravity.RIGHT or Gravity.CENTER_VERTICAL, "48dp at the right")

    // As the dock's items that are coming soon: no click and no text, only what TalkBack reads.
    @Test
    fun aDisabledControlWithOnlyADescriptionFails() =
        failsUnder(NavigationBarSide.Below, Gravity.BOTTOM, "48dp at the bottom") {
            Box(
                Modifier.size(48.dp).semantics {
                    contentDescription = "Covered"
                    disabled()
                },
            )
        }

    @Test
    fun aControlWithOnlyAClickFails() =
        failsUnder(NavigationBarSide.Below, Gravity.BOTTOM, "48dp at the bottom", "A control without a label") {
            Box(Modifier.size(48.dp).clickable {})
        }

    @Test
    fun theLastOfAScrollFailsOnceItsEndIsReached() {
        showBars(NavigationBarSide.Below)
        launchPastNotice().onActivity {
            it.setContent {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    repeat(30) { BasicText("Row", Modifier.padding(top = 48.dp)) }
                    BasicText("Covered", Modifier.height(48.dp))
                }
            }
        }
        assertClearOfBars()

        scrollToEnd(hasText("Covered"))

        assertSweepFailsWith("[Covered]: 48dp at the bottom")
    }

    @Test
    fun aDialogFailsAsItCannotBeChecked() {
        showBars(NavigationBarSide.Below)
        launch()

        assertSweepFailsWith("can't be checked for bars")
    }

    // The app lists its libraries by name.
    private fun lastLibrary() =
        Libs
            .Builder()
            .withJson(context, R.raw.aboutlibraries)
            .build()
            .libraries
            .maxBy { it.name.lowercase() }
            .name

    private fun failsUnder(
        navigation: NavigationBarSide,
        gravity: Int,
        covered: String,
        name: String = "[Covered]",
        content: @Composable () -> Unit = { BasicText("Covered", Modifier.size(48.dp)) },
    ) {
        showBars(navigation)
        launchPastNotice().onActivity { activity ->
            val view = ComposeView(activity).apply { setContent(content) }
            activity.addContentView(view, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, gravity))
        }

        assertSweepFailsWith("$name: $covered")
    }

    private fun assertSweepFailsWith(reason: String) {
        val failure = assertThrows(IllegalStateException::class.java) { assertClearOfBars() }
        check(reason in failure.message.orEmpty()) { "Failed for another reason: ${failure.message}" }
    }
}
