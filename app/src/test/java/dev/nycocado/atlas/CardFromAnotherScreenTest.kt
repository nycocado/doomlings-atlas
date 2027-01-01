package dev.nycocado.atlas

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.cardpane.CardPane
import dev.nycocado.atlas.ui.component.DockTab
import dev.nycocado.atlas.ui.theme.AtlasTheme
import kotlinx.serialization.Serializable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@Serializable
internal data object OtherScreenKey : NavKey

private const val OTHER_SCREEN = "Another screen"

// In assets/doomlings/classic/cards.json. Age of Dracula cites Vampirism.
private const val ADORABLE = "classic/traits/adorable"
private const val APPEALING = "classic/traits/appealing"
private const val AGE_OF_DRACULA = "classic/ages/age-of-dracula"

// Another screen of the app that opens cards, as the scanner will: one of the test's own, over the real ones.
@HiltAndroidTest
@Config(qualifiers = "w1280dp-h800dp-xhdpi")
class CardFromAnotherScreenTest : AtlasBehaviorTest() {
    private lateinit var backStack: BackStack
    private lateinit var cardPane: CardPane

    // In place of what the activity shows, before its first frame, also when Android brings it back.
    private val withOtherScreen =
        object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPostCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) {
                if (activity !is MainActivity) return
                activity.setContent {
                    AtlasTheme {
                        AtlasApp(activity.flags) { backStack, cardPane ->
                            this@CardFromAnotherScreenTest.backStack = backStack
                            this@CardFromAnotherScreenTest.cardPane = cardPane
                            entry<OtherScreenKey> { BasicText(OTHER_SCREEN) }
                        }
                    }
                }
            }

            override fun onActivityCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) = Unit

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(
                activity: Activity,
                outState: Bundle,
            ) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }

    @Before
    fun addOtherScreen() = (context as Application).registerActivityLifecycleCallbacks(withOtherScreen)

    @After
    fun removeOtherScreen() = (context as Application).unregisterActivityLifecycleCallbacks(withOtherScreen)

    private fun openOtherScreen() = compose.runOnIdle { backStack.open(backStack.keys.last(), OtherScreenKey) }

    private fun openFromOtherScreen(id: String) = compose.runOnIdle { cardPane.open(OtherScreenKey, id) }

    private fun assertWholeWindow() {
        assertEquals(16.dp, button(R.string.back).getBoundsInRoot().left)
        assertEquals(1280.dp, compose.onNode(cardPage).getBoundsInRoot().right)
    }

    @Test
    fun aCardOpenedFromAnotherScreenTakesTheWholeWindowAndBackReturnsToThatScreen() {
        val scenario = launchPastNotice()
        openOtherScreen()

        openFromOtherScreen(ADORABLE)

        detailOf("Adorable").assertIsDisplayed()
        assertAccessible()
        assertWholeWindow()
        pressBack(scenario)
        shown(OTHER_SCREEN).assertIsDisplayed()
        compose.onNode(cardPage).assertDoesNotExist()
        pressBack(scenario)
        card("Appealing").assertIsDisplayed()
    }

    @Test
    fun theCompendiumUnderACardOfAnotherScreenTakesNoTapsAndOpensNothing() {
        val scenario = launchPastNotice()
        val inTheList = card("Appealing").getBoundsInRoot()
        openOtherScreen()
        openFromOtherScreen(ADORABLE)

        compose.onAllNodes(isRoot()).onFirst().performTouchInput {
            click(Offset(inTheList.left.toPx() + 20f, inTheList.top.toPx() + 20f))
        }
        // Nor by what else could ask for one in its name.
        compose.runOnIdle { cardPane.open(CompendiumKey, APPEALING) }

        detailOf("Adorable").assertIsDisplayed()
        detailOf("Appealing").assertDoesNotExist()
        text(R.string.search_placeholder).assertDoesNotExist()
        pressBack(scenario)
        shown(OTHER_SCREEN).assertIsDisplayed()
    }

    // How far down its page the open card is.
    private fun scrolled() =
        compose
            .onNode(cardPage)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    // Short and with large text, for the cards to scroll. The same card in both places, which only their scroll tells apart.
    @Test
    @Config(qualifiers = "w900dp-h360dp-land-xhdpi")
    fun aCardOfTheListAndOneOfAScreenOverItEachKeepTheirScroll() {
        RuntimeEnvironment.setFontScale(2f)
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        scrollCardToItsEnd()
        val fromTheList = scrolled()
        assertTrue("Adorable scrolls", fromTheList > 0f)
        openOtherScreen()

        openFromOtherScreen(ADORABLE)

        assertEquals(0f, scrolled())
        compose.onNode(cardPage).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 30f) }
        compose.waitForIdle()
        assertEquals(30f, scrolled())
        pressBack(scenario)
        shown(OTHER_SCREEN).assertIsDisplayed()
        pressBack(scenario)
        assertEquals(fromTheList, scrolled())
        pressBack(scenario)
        card("Adorable").assertIsDisplayed()
    }

    // As the dock's tab wins over a card that is opening.
    @Test
    fun aCardOfAnotherScreenLeavesAsItselfOverTheList() {
        launchPastNotice()
        card("Adorable").performClick()
        openOtherScreen()
        openFromOtherScreen(APPEALING)
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { backStack.show(DockTab.Cards) }
        compose.mainClock.advanceTimeUntil { runCatching { card("Adorable").assertExists() }.isSuccess }

        detailOf("Appealing").assertExists()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        detailOf("Appealing").assertDoesNotExist()
        card("Adorable").assertIsDisplayed()
    }

    @Test
    fun aCardCitedInACardOfAnotherScreenHasTheWholeWindowToo() {
        val scenario = launchPastNotice()
        openOtherScreen()
        openFromOtherScreen(AGE_OF_DRACULA)

        compose.onNode(hasText("Vampirism", substring = true)).performFirstLinkClick()

        detailOf("Vampirism").assertIsDisplayed()
        assertWholeWindow()
        pressBack(scenario)
        detailOf("Age of Dracula").assertIsDisplayed()
        assertWholeWindow()
        pressBack(scenario)
        shown(OTHER_SCREEN).assertIsDisplayed()
    }

    @Test
    fun aCardOfAnotherScreenIsThereAfterAndroidClosesTheApp() {
        val scenario = launchPastNotice()
        card("Adorable").performClick()
        openOtherScreen()
        openFromOtherScreen(APPEALING)

        val restored = killAndRestore(scenario)

        detailOf("Appealing").assertIsDisplayed()
        assertWholeWindow()
        pressBack { restored.dispatchKeyEvent(it) }
        shown(OTHER_SCREEN).assertIsDisplayed()
        pressBack { restored.dispatchKeyEvent(it) }
        detailOf("Adorable").assertIsDisplayed()
        assertWholeWindow()
        pressBack { restored.dispatchKeyEvent(it) }
        card("Appealing").assertIsDisplayed()
    }

    @Test
    fun talkBackSaysTheListThatComesBackFromACardOfAnotherScreen() {
        launchPastNotice()
        openOtherScreen()
        openFromOtherScreen(ADORABLE)
        compose.waitForIdle()
        assertEquals("Adorable", announcements().first())

        compose.runOnIdle { backStack.show(DockTab.Cards) }

        assertEquals(string(R.string.app_name), announcements().first())
    }
}
