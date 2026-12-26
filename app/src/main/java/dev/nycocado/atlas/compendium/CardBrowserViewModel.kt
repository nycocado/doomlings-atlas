package dev.nycocado.atlas.compendium

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardsInLanguage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.job
import kotlinx.coroutines.yield

// What the list shows, and the filter it answers, which can be behind what is typed or tapped.
data class SearchResults(
    val filter: CompendiumFilter,
    val cells: List<GridCell>,
    // The search found nothing, and would without the colors and sets chosen.
    val foundWithoutFilters: Boolean = false,
)

// The cards a CardBrowser shows and what is chosen in it: its filter and its open card groups, both saved. A screen's own
// says which cards.
abstract class CardBrowserViewModel(
    source: CardSource,
    filterDispatcher: CoroutineDispatcher,
    savedState: SavedStateHandle,
    // The filter it opens with. Its sets and colors are what the list is about, never blamed for an empty one.
    which: CompendiumFilter = CompendiumFilter(),
    // The names, and the order they give the list, in the card language instead of the printed ones.
    namedInCardLanguage: Boolean = false,
    // Whether cards already loaded show from the first frame, as on a screen that slides in: their first search then runs on
    // the main thread, so it is for a list of few cards.
    listedAtOnce: Boolean = false,
) : ViewModel() {
    val cards: StateFlow<CardsInLanguage> = source.cards

    // The list's scroll position is restored too, and only matches the same filter.
    private var savedFilter by savedState.saved { which }
    private val mutableFilter = MutableStateFlow(savedFilter)

    val filter: StateFlow<CompendiumFilter> = mutableFilter.asStateFlow()

    // The names of the card groups that are open, saved with the filter; a fresh start has them all collapsed.
    private var savedOpenGroups by savedState.saved { emptySet<String>() }
    private val mutableOpenGroups = MutableStateFlow(savedOpenGroups)

    // A new letter drops the filter still running for the last one.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val browsed: Flow<BrowsedCards?> =
        combine(cards, mutableFilter, ::Pair)
            .mapLatest { (cards, filter) ->
                // mapLatest runs this in the coroutine that brings the next filter, until it first suspends.
                yield()
                val job = currentCoroutineContext().job
                cards.browse(filter, which, namedInCardLanguage) { job.ensureActive() }
            }.flowOn(filterDispatcher)

    // Toggling a group only redoes the cells, not the filter. Keeps the last ones until the filter ends.
    val results: StateFlow<SearchResults?> =
        combine(browsed, mutableOpenGroups) { found, open ->
            found?.results(open)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            if (listedAtOnce) {
                cards.value
                    .browse(
                        savedFilter,
                        which,
                        namedInCardLanguage,
                    )?.results(savedOpenGroups)
            } else {
                null
            },
        )

    private fun BrowsedCards.results(open: Set<String>) = SearchResults(filter, cells(open), foundWithoutFilters)

    fun toggleGroup(name: String) {
        val open = mutableOpenGroups.value.let { if (name in it) it - name else it + name }
        mutableOpenGroups.value = open
        savedOpenGroups = open
    }

    // Atomic, so a change made from a stale composed filter can't overwrite another one.
    open fun updateFilter(transform: (CompendiumFilter) -> CompendiumFilter) {
        savedFilter = mutableFilter.updateAndGet(transform)
    }
}

// For a CardBrowser to draw.
@Composable
internal fun CardBrowserViewModel.browsing(): CardBrowsing {
    val filter by filter.collectAsStateWithLifecycle()
    val results by results.collectAsStateWithLifecycle()
    return CardBrowsing(filter, results, ::updateFilter, ::toggleGroup)
}
