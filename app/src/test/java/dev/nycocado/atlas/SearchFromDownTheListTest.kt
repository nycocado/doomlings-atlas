package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.carddetail.FishCollector
import dev.nycocado.atlas.compendium.CompendiumContent
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Test

// Card names come from assets/doomlings/classic/cards.json.
@HiltAndroidTest
class SearchFromDownTheListTest : AtlasBehaviorTest() {
    @Test
    fun typingShowsTheFirstResultUnderAnOpenHeader() {
        launchPastNotice()
        compose.onNode(scrollingList).performTouchInput { repeat(5) { swipeUp() } }
        title.assertIsNotDisplayed()

        search.performClick()
        search.performTextInput("a")

        card("Adorable").assertIsDisplayed()
        title.assertIsDisplayed()
        search.assertIsFocused()
    }

    // Filtering can take longer than the next letter: until the results arrive the list stays where it is.
    @Test
    fun theListGoesToItsStartWithTheResultsAndNotBefore() {
        var filter by mutableStateOf(CompendiumFilter())
        var results by mutableStateOf(SearchResults(CompendiumFilter(), traits(1..60)))
        launchPastNotice().onActivity { activity ->
            activity.setContent {
                AtlasTheme { CompendiumContent(filter, results, { change -> filter = change(filter) }, {}, {}, {}) }
            }
        }
        scrollListTo(cardNamed("Trait 50"))

        search.performClick()
        search.performTextInput("trait")

        compose.waitForIdle()
        assertEquals("trait", filter.query)
        card("Trait 50").assertIsDisplayed()

        results = SearchResults(CompendiumFilter(query = "trait"), traits(1..40) + traits(50..60))

        card("Trait 1").assertIsDisplayed()
        search.assertIsFocused()
    }

    // The same search with other cells, as when a card group opens.
    @Test
    fun theSameSearchKeepsThePlace() {
        var results by mutableStateOf(SearchResults(CompendiumFilter(), traits(1..60)))
        launchPastNotice().onActivity { activity ->
            activity.setContent { AtlasTheme { CompendiumContent(CompendiumFilter(), results, {}, {}, {}, {}) } }
        }
        scrollListTo(cardNamed("Trait 50"))

        results = SearchResults(CompendiumFilter(), traits(1..70))

        card("Trait 50").assertIsDisplayed()
    }

    private fun traits(numbers: IntRange) =
        numbers
            .map { CompendiumEntry.Single(FishCollector.copy(id = "trait-$it", name = "Trait $it")) }
            .toGridCells(emptySet())

    private val search get() = compose.onNode(hasSetTextAction())
    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.app_name)))
}
