package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.compendium.CardBrowser
import dev.nycocado.atlas.compendium.CardBrowserViewModel
import dev.nycocado.atlas.compendium.GridCell
import dev.nycocado.atlas.compendium.GroupCollapse
import dev.nycocado.atlas.compendium.SearchField
import dev.nycocado.atlas.compendium.browsing
import dev.nycocado.atlas.ui.component.ScreenFrame
import dev.nycocado.atlas.ui.theme.AtlasTheme
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

// The card browser alone, in a screen that only gives it a frame, over a few traits of
// assets/doomlings/classic/cards.json: single cards, and Kidney, which has 6 variants.
@HiltAndroidTest
class CardBrowserTest : AtlasBehaviorTest() {
    private val names =
        setOf("Adorable", "Altruistic", "Antlers", "Automimicry", "Bad", "Bark", "Blubber", "Brave", "Kidney", "Viral")

    private val loaded = CompletableDeferred(Unit)

    private inner class FewCards(
        private val wait: CompletableDeferred<Unit>,
    ) : CardRepository(context) {
        override suspend fun library(): CardLibrary {
            wait.await()
            val all = JSONArray(packaged("cards.json"))
            val few = (0 until all.length()).map(all::getJSONObject).filter { it.optString("name") in names }
            return CardLibrary.decode(JSONArray(few.filter { it.getString("set") == "classic" }).toString())
        }

        override suspend fun translations() = CardTranslations()
    }

    private class Browsed(
        source: CardSource,
    ) : CardBrowserViewModel(source, CountingFilterDispatcher, SavedStateHandle())

    private var shown by mutableStateOf(true)
    private val tapped = mutableListOf<Card>()

    private fun browse(wait: CompletableDeferred<Unit> = loaded) =
        launchPastNotice().onActivity {
            val viewModel = Browsed(CardSource(FewCards(wait), context))
            it.setContent {
                val holder = rememberSaveableStateHolder()
                AtlasTheme {
                    if (shown) {
                        holder.SaveableStateProvider("browser") {
                            CardBrowser(
                                viewModel.browsing(),
                                onCardClick = tapped::add,
                                frame = { list ->
                                    ScreenFrame(
                                        "Cards",
                                        collapse,
                                        stays = { SearchField(search, onSearchFocusChange) },
                                        content = list,
                                    )
                                },
                            )
                        }
                    } else {
                        BasicText("Another screen")
                    }
                }
            }
        }

    private val search get() = compose.onNode(hasSetTextAction())
    private val title get() = compose.onNode(isHeading() and hasText("Cards"))
    private val list get() = compose.onNode(scrollingList)
    private val kidneys = described("Kidney, 6 variants, collapsed")

    @Test
    fun aSearchLeavesTheCardsItFindsAndClearingItBringsAllBack() {
        browse()
        card("Adorable").assertIsDisplayed()

        search.performTextInput("bark")
        card("Bark").assertIsDisplayed()
        card("Adorable").assertDoesNotExist()

        button(R.string.clear_search).performClick()
        card("Adorable").assertIsDisplayed()
    }

    @Test
    fun aNewSearchStartsAtTheTopUnderTheOpenHeader() {
        browse()
        scrollToTheEnd()

        search.performClick()
        search.performTextInput("a")

        card("Adorable").assertIsDisplayed()
        title.assertIsDisplayed()
        search.assertIsFocused()
    }

    @Test
    fun aTapGivesTheCard() {
        browse()

        card("Altruistic").performClick()

        assertEquals(listOf("classic/traits/altruistic"), tapped.map { it.id })
    }

    @Test
    fun thePlaceTheSearchAndTheOpenGroupsAreThereOnTheWayBack() {
        browse()
        search.performTextInput("i")
        scrollListTo(kidneys)
        compose.onNode(kidneys).performClick()
        scrollListTo(described("Kidney, Red, variant 6 of 6"))
        val last = compose.onNode(described("Kidney, Red, variant 6 of 6"))
        val place = last.getBoundsInRoot()

        shown = false
        compose.onNodeWithText("Another screen").assertIsDisplayed()
        shown = true

        last.assertIsDisplayed()
        assertEquals(place, last.getBoundsInRoot())
        compose.onNode(hasSetTextAction() and hasText("i")).assertIsDisplayed()
    }

    @Test
    fun aGroupOpensInPlaceAndCloses() {
        browse()
        scrollListTo(kidneys)

        compose.onNode(kidneys).performClick()
        scrollListTo(described("Kidney, Red, variant 1 of 6"))
        assertEquals(emptyList<Card>(), tapped)

        scrollListTo(described("Kidney, 6 variants, open"))
        compose.onNode(described("Kidney, 6 variants, open")).performClick()
        compose.onNode(kidneys).assertIsDisplayed()
    }

    // A made-up name in the card language: what TalkBack reads is what the title says.
    @Test
    fun aGroupGoesByTheNameItShows() {
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    GroupCollapse(
                        GridCell.Collapse("Kidney", 6, CardName("Rim", CardLanguage.Portuguese)),
                        {},
                    )
                }
            }
        }

        compose.onNode(described("Rim, 6 variants, open")).assertIsDisplayed()
    }

    @Test
    fun aSearchThatFindsNothingSaysSoOnceTheCardsAreThere() {
        val cards = CompletableDeferred<Unit>()
        browse(cards)
        search.performTextInput("zzz")
        val nothing = compose.onNodeWithText("No trait matches your search.")
        nothing.assertDoesNotExist()

        cards.complete(Unit)

        nothing.assertIsDisplayed()
        search.performTextReplacement("bark")
        nothing.assertDoesNotExist()
    }

    @Test
    fun theSearchLetsGoOfTheKeyboardWhenTheListMovesOrATapFallsOutside() {
        browse()

        search.performClick()
        list.performTouchInput { swipeUp() }
        search.assertIsNotFocused()

        search.performClick()
        search.performTextInput("bark")
        search.assertIsFocused()
        // Between the card and the end of the list, where there is nothing.
        list.performTouchInput { click(bottomCenter.copy(y = bottom - 10f)) }
        search.assertIsNotFocused()
    }

    // Too few to scroll: the drag still closes the keyboard, which can be over them.
    @Test
    fun aDragOverAShortListClosesTheKeyboardToo() {
        browse()
        search.performClick()
        search.performTextInput("bark")
        search.assertIsFocused()

        list.performTouchInput { swipeDown() }

        search.assertIsNotFocused()
        title.assertIsDisplayed()
    }

    private fun scrollToTheEnd() {
        list.performTouchInput { repeat(3) { swipeUp() } }
        title.assertIsNotDisplayed()
        card("Adorable").assertIsNotDisplayed()
    }
}
