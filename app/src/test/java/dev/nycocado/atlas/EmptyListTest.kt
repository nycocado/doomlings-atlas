package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.compendium.CompendiumContent
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.ui.theme.AtlasTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

// What an empty list says: where the search looked, or that the filters leave nothing.
@HiltAndroidTest
class EmptyListTest : AtlasBehaviorTest() {
    // Ice Age is a catastrophe, the only kind it is found in (assets/doomlings/classic/cards.json).
    @Test
    fun aCardOfAnotherKindSaysWhereTheSearchLooked() {
        launchPastNotice()
        compose.onNode(hasSetTextAction()).performTextInput("Ice Age")
        compose.onNodeWithText("No trait matches your search.").assertIsDisplayed()

        text(R.string.kind_gene_pools).performClick()

        compose.onNodeWithText("No Gene Pool matches your search.").assertIsDisplayed()
    }

    // Classic has no trait that is both blue and green.
    @Test
    fun filtersWithNothingTypedSayThatItIsThem() {
        launchPastNotice()
        compose.onNode(isSelectable() and hasText(string(R.string.color_blue))).performClick()
        compose.onNode(green).performClick()
        compose.onNodeWithText("No trait matches these filters.").assertIsDisplayed()

        // Spaces alone search for nothing.
        compose.onNode(hasSetTextAction()).performTextInput(" ")
        compose.onNodeWithText("No trait matches these filters.").assertIsDisplayed()
    }

    // Kidney is a red trait (assets/doomlings/classic/cards.json).
    @Test
    fun aSearchThatOnlyTheFiltersLeaveEmptySaysSo() {
        launchPastNotice()
        compose.onNode(isSelectable() and hasText(string(R.string.color_blue))).performClick()

        compose.onNode(hasSetTextAction()).performTextInput("Kidney")
        compose
            .onNodeWithText("No trait matches your search. There are matches without the filters.")
            .assertIsDisplayed()

        // Found in no trait of any color.
        compose.onNode(hasSetTextAction()).performTextReplacement("Ice Age")
        compose.onNodeWithText("No trait matches your search.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun onATabletTheWholeMessageIsOnOneLine() {
        val filter = CompendiumFilter(CardKind.Catastrophe, "zzz")
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    CompendiumContent(
                        filter,
                        SearchResults(filter, emptyList(), foundWithoutFilters = true),
                        {},
                        {},
                        {},
                        {},
                    )
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()

        compose
            .onNodeWithText("No catastrophe matches your search. There are matches without the filters.")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        assertEquals(1, layouts.single().lineCount)
    }

    // Antlers isn't in the made-up expansion of TestCardRepositoryModule.
    @Test
    fun aSearchThatOnlyTheSetsLeaveEmptySaysSo() {
        launchPastNotice()
        text(R.string.sets_filter).performClick()
        compose.onNode(isToggleable() and hasText(TEST_EXPANSION_SET)).performClick()
        button(R.string.close_sets).performClick()

        compose.onNode(hasSetTextAction()).performTextInput("Antlers")

        compose
            .onNodeWithText("No trait matches your search. There are matches without the filters.")
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp-xxhdpi")
    fun theFiltersAreNamedInPortuguese() =
        assertHiddenByFilters("Nenhum trait corresponde à sua busca. Há resultados sem os filtros.")

    @Test
    @Config(qualifiers = "es-rMX-w411dp-h891dp-xxhdpi")
    fun theFiltersAreNamedInSpanish() =
        assertHiddenByFilters("Ningún trait coincide con tu búsqueda. Hay resultados sin los filtros.")

    private fun assertHiddenByFilters(message: String) {
        launchPastNotice()
        compose.onNode(isSelectable() and hasText(string(R.string.color_blue))).performClick()

        compose.onNode(hasSetTextAction()).performTextInput("Kidney")

        compose.onNodeWithText(message).assertIsDisplayed()
    }

    @Test
    fun everyKindHasItsMessage() =
        assertMessages(
            CardKind.Trait to "No trait matches your search.",
            CardKind.Age to "No age matches your search.",
            CardKind.Catastrophe to "No catastrophe matches your search.",
            CardKind.GenePool to "No Gene Pool matches your search.",
            CardKind.MeaningOfLife to "No Meaning of Life matches your search.",
            CardKind.Treasure to "No treasure matches your search.",
            CardKind.Trinket to "No trinket matches your search.",
            CardKind.Merchant to "No merchant matches your search.",
        )

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp-xxhdpi")
    fun everyKindHasItsMessageInPortuguese() =
        assertMessages(
            CardKind.Trait to "Nenhum trait corresponde à sua busca.",
            CardKind.Age to "Nenhuma age corresponde à sua busca.",
            CardKind.Catastrophe to "Nenhuma catastrophe corresponde à sua busca.",
            CardKind.GenePool to "Nenhum Gene Pool corresponde à sua busca.",
            CardKind.MeaningOfLife to "Nenhum Meaning of Life corresponde à sua busca.",
            CardKind.Treasure to "Nenhum treasure corresponde à sua busca.",
            CardKind.Trinket to "Nenhum trinket corresponde à sua busca.",
            CardKind.Merchant to "Nenhum merchant corresponde à sua busca.",
        )

    @Test
    @Config(qualifiers = "es-rMX-w411dp-h891dp-xxhdpi")
    fun everyKindHasItsMessageInSpanish() =
        assertMessages(
            CardKind.Trait to "Ningún trait coincide con tu búsqueda.",
            CardKind.Age to "Ninguna age coincide con tu búsqueda.",
            CardKind.Catastrophe to "Ninguna catastrophe coincide con tu búsqueda.",
            CardKind.GenePool to "Ningún Gene Pool coincide con tu búsqueda.",
            CardKind.MeaningOfLife to "Ningún Meaning of Life coincide con tu búsqueda.",
            CardKind.Treasure to "Ningún treasure coincide con tu búsqueda.",
            CardKind.Trinket to "Ningún trinket coincide con tu búsqueda.",
            CardKind.Merchant to "Ningún merchant coincide con tu búsqueda.",
        )

    // The compendium alone, as the test data only has Classic's kinds.
    private fun assertMessages(vararg messages: Pair<CardKind, String>) {
        var filter by mutableStateOf(CompendiumFilter(query = "zzz"))
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme { CompendiumContent(filter, SearchResults(filter, emptyList()), {}, {}, {}, {}) }
            }
        }
        check(messages.map { it.first } == CardKind.entries)
        messages.forEach { (kind, message) ->
            filter = filter.copy(kind = kind)
            compose.onNodeWithText(message).assertIsDisplayed()
        }
    }
}
