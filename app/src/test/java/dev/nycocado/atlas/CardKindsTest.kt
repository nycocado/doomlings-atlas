package dev.nycocado.atlas

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.serialization.encodeToSavedState
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.CompendiumViewModel
import dev.nycocado.atlas.compendium.Filters
import dev.nycocado.atlas.ui.theme.AtlasTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import javax.inject.Inject

// TestCardRepositoryModule keeps only Classic: it has Gene Pools and The Birth of Life, and none of the expansions' kinds.
@HiltAndroidTest
class CardKindsTest : AtlasBehaviorTest() {
    @Inject
    lateinit var repository: CardRepository

    private fun viewModel(
        saved: SavedStateHandle,
        cards: CardRepository = repository,
    ) = CompendiumViewModel(CardSource(cards, context), CountingFilterDispatcher, saved)

    // Classic has no Merchants, as after an update that took a kind away. The key comes from a ViewModel, not from here.
    @Test
    fun aRestoredKindWithNoCardsOpensTraitsOnceTheCardsLoad() {
        val probe = SavedStateHandle().also { viewModel(it) }
        val key = probe.keys().single { "savedFilter" in it }
        val saved = SavedStateHandle(mapOf(key to encodeToSavedState(CompendiumFilter(kind = CardKind.Merchant))))

        val cardsArrive = CompletableDeferred<Unit>()
        val restored =
            viewModel(
                saved,
                object : CardRepository(context) {
                    override suspend fun library(): CardLibrary {
                        cardsArrive.await()
                        return repository.library()
                    }
                },
            )
        assertEquals(CardKind.Merchant, restored.filter.value.kind)

        cardsArrive.complete(Unit)
        // No Compose root here to keep the main looper running for the ViewModel's coroutine.
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            restored.filter.value.kind == CardKind.Trait
        }
    }

    @Test
    fun aRestoredKindIsBroughtIntoViewOnceTheRowFillsIn() {
        var kinds by mutableStateOf(listOf(CardKind.Trait))
        showFilters(CompendiumFilter(kind = CardKind.Merchant), 240) { kinds }

        kinds = CardKind.entries

        text(R.string.kind_merchants).assertIsDisplayed()
    }

    @Test
    fun theSelectedKindStaysInViewWhenTheRowNarrows() {
        var width by mutableIntStateOf(1200)
        showFilters({ CompendiumFilter(kind = CardKind.Merchant) }, { width }) { CardKind.entries }
        text(R.string.kind_merchants).assertIsDisplayed()

        width = 240

        text(R.string.kind_merchants).assertIsDisplayed()
    }

    // On a list 390dp wide, whose margins are 20.
    @Test
    fun theChosenKindStopsWithTheEndOfTheOneBeforeItInView() {
        var kind by mutableStateOf(CardKind.Trait)
        showFilters({ CompendiumFilter(kind = kind) }, { 350 }) { CardKind.entries }
        assertEquals(24.dp, left(R.string.kind_traits))

        kind = CardKind.Catastrophe
        assertEquals(72.dp, left(R.string.kind_catastrophes))

        // The last one stops where the row does.
        kind = CardKind.Merchant
        assertEquals((390 - 24).dp.value, bounds(R.string.kind_merchants).right.value, 0.5f)
    }

    // On a list 320dp wide, where 72dp from its edge would put the end of the kind in the fade.
    @Test
    fun aKindTooLongForThatStopsWithItsOwnEndClearOfTheMargin() {
        RuntimeEnvironment.setFontScale(2f)
        showFilters(CompendiumFilter(kind = CardKind.MeaningOfLife), 280) { CardKind.entries }

        val kind = bounds(R.string.kind_meanings_of_life)
        assertTrue("$kind", kind.left > 20.dp && kind.left < 72.dp && kind.right <= 300.dp)
    }

    // 411dp wide, where Classic's four kinds move the row less than Catastrophes asks for.
    @Test
    fun theSlideToAPickEasesIntoTheEndOfTheRow() {
        var kind by mutableStateOf(CardKind.Trait)
        showFilters({ CompendiumFilter(kind = kind) }, { 371 }) {
            listOf(CardKind.Trait, CardKind.Age, CardKind.Catastrophe, CardKind.GenePool)
        }
        val row = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        val range = { row.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange] }

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { kind = CardKind.Catastrophe }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        val late = range().value()
        compose.mainClock.advanceTimeBy(200)

        assertTrue("$late of ${range().maxValue()}", late > 0f && late < range().maxValue())
        assertEquals(range().maxValue(), range().value())
    }

    // As when an update takes away every set the player had chosen.
    @Test
    fun withNoKindToOfferTheRestOfTheFiltersShows() {
        showFilters(CompendiumFilter(), 350) { emptyList() }

        text(R.string.all_traits).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theKindsHaveOneTrackAsWideAsTheyNeed() {
        var kinds by mutableStateOf(listOf(CardKind.Trait))
        showFilters({ CompendiumFilter() }, { 1000 }) { kinds }
        // As while the cards load.
        assertEquals(640.dp, track.width)
        assertEquals("not centered", 520.dp, (track.left + track.right) / 2)

        kinds = CardKind.entries
        assertTrue("$track", track.width > 800.dp)
        assertEquals("not centered", 520f, ((track.left + track.right) / 2).value, 0.5f)
        // 4dp of the track at each end.
        assertEquals(track.left + 4.dp, left(R.string.kind_traits))
        assertEquals((track.right - 4.dp).value, bounds(R.string.kind_merchants).right.value, 0.5f)
    }

    @Test
    fun fewKindsKeepTheTrackBetweenTheMargins() {
        showFilters({ CompendiumFilter() }, { 350 }) { listOf(CardKind.Trait, CardKind.Age) }

        assertEquals(20.dp, track.left)
        assertEquals(370.dp, track.right)
    }

    // As TalkBack reads them.
    @Test
    fun theKindsAreAGroupWithOneSelected() {
        showFilters({ CompendiumFilter(kind = CardKind.Age) }, { 350 }) { CardKind.entries }

        val kinds = compose.onNode(group).fetchSemanticsNode().children
        assertEquals(8, kinds.size)
        assertEquals(List(8) { it == 1 }, kinds.map { it.config[SemanticsProperties.Selected] })
    }

    private fun bounds(
        @StringRes id: Int,
    ) = compose.onNode(hasText(string(id)) and isSelectable()).getUnclippedBoundsInRoot()

    private fun left(
        @StringRes id: Int,
    ) = bounds(id).left

    private val group = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)

    private val track get() =
        compose.onNode(group).getUnclippedBoundsInRoot()

    private fun showFilters(
        filter: CompendiumFilter,
        width: Int,
        kinds: () -> List<CardKind>,
    ) = showFilters({ filter }, { width }, kinds)

    private fun showFilters(
        filter: () -> CompendiumFilter,
        width: () -> Int,
        kinds: () -> List<CardKind>,
    ) {
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    Box(
                        Modifier.padding(horizontal = 20.dp).width(width().dp),
                    ) { Filters(filter(), kinds(), emptyList(), {}) {} }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun aGenePoolShowsItsTypeWhereACardShowsItsName() {
        launchPastNotice()

        text(R.string.kind_gene_pools).performClick()
        compose.onNode(described("Blue Gene Pool")).performClick()

        compose.onAllNodesWithText(string(R.string.type_gene_pool)).onFirst().assertIsDisplayed()
        assertAccessible()
    }

    @Test
    fun theBirthOfLifeIsAmongTheAges() {
        launchPastNotice()

        text(R.string.kind_ages).performClick()

        scrollListTo(described("The Birth of Life"))
        compose.onNode(described("The Birth of Life")).assertIsDisplayed()
    }

    @Test
    fun theKindsAreAccessibleOnAPhone() {
        launchPastNotice()
        card("Adorable").assertIsDisplayed()

        assertAccessible()
    }
}

@HiltAndroidTest
@Config(qualifiers = "w1280dp-h800dp-xhdpi")
class CardKindsWideWindowTest : AtlasBehaviorTest() {
    @Test
    fun theKindsAreAccessibleOnAWideWindow() {
        launchPastNotice()
        card("Adorable").assertIsDisplayed()

        assertAccessible()
    }
}
