package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config

// Before Android 9 a window gives the focus to its first field by itself, which opens the keyboard over the screen.
@HiltAndroidTest
@Config(sdk = [26])
class FirstFocusTest : AtlasBehaviorTest() {
    private val field get() = compose.onNode(hasSetTextAction())

    @Before
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun theAppOpensAndComesBackWithNoFieldInUse() {
        val scenario = launchPastNotice()
        compose.waitForIdle()
        field.assertIsNotFocused()

        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        field.assertIsNotFocused()
    }

    @Test
    fun theFieldTakesTheFocusOnlyWhenTapped() {
        launchPastNotice()

        field.performClick()
        field.assertIsFocused()
    }

    @Test
    fun acceptingTheNoticeLeavesNoFieldInUse() {
        launch()

        text(R.string.got_it).performClick()

        field.assertIsNotFocused()
    }

    @Test
    fun onlyTheSheetOfANewPlayerStartsOnTheName() {
        launchPastNotice()
        button(R.string.dock_score).performClick()
        button(R.string.new_game).performClick()

        button(R.string.add_player).performScrollTo().performClick()
        field.assertIsFocused()
        field.performTextInput("Ana")
        button(R.string.gene_pool_blue).performClick()
        button(R.string.add).performClick()

        compose.onNode(hasContentDescription("Ana, ", substring = true)).performClick()
        field.assertIsNotFocused()
    }
}
