package dev.nycocado.atlas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import org.junit.Test

// The dock with the Score flag off, as release builds ship it.
@HiltAndroidTest
@UninstallModules(FeatureFlagsModule::class)
class UnfinishedScoreTest : AtlasBehaviorTest() {
    @BindValue
    @JvmField
    val flags = FeatureFlags(score = false)

    @Test
    fun scoreIsComingSoonAndDoesNotOpen() {
        launchPastNotice()
        val score =
            compose.onNodeWithContentDescription(context.getString(R.string.coming_soon, string(R.string.dock_score)))

        score.assertIsDisplayed()
        score.assertIsNotEnabled()
        assertAccessible()

        score.performClick()
        button(R.string.dock_cards).assertIsSelected()
        card("Altruistic").assertIsDisplayed()
        button(R.string.new_game).assertDoesNotExist()
    }
}
