package dev.nycocado.atlas.compendium

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import javax.inject.Inject

// What the list shows, and the filter it answers, which can be behind what is typed or tapped.
data class SearchResults(
    val filter: CompendiumFilter,
    val cells: List<GridCell>,
    // The search found nothing, and would without the colors and sets chosen.
    val foundWithoutFilters: Boolean = false,
)

private class Found(
    val filter: CompendiumFilter,
    val entries: List<CompendiumEntry>,
    val withoutFilters: Boolean,
)

@HiltViewModel
class CompendiumViewModel
    @Inject
    constructor(
        private val source: CardSource,
        @FilterDispatcher filterDispatcher: CoroutineDispatcher,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        val cards: StateFlow<CardsInLanguage> = source.cards

        // The list's scroll position is restored too, and only matches the same filter.
        private var savedFilter by savedState.saved { CompendiumFilter() }
        private val mutableFilter = MutableStateFlow(savedFilter)

        val filter: StateFlow<CompendiumFilter> = mutableFilter.asStateFlow()

        // Traits until the cards load: every set has them, so the row keeps its height.
        val kinds: StateFlow<List<CardKind>> =
            combine(cards, mutableFilter) { cards, filter ->
                cards.library.offeredKinds(filter)
                    ?: listOf(CardKind.Trait)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(CardKind.Trait))

        // The names of the card groups that are open, saved with the filter; a fresh start has them all collapsed.
        private var savedOpenGroups by savedState.saved { emptySet<String>() }
        private val mutableOpenGroups = MutableStateFlow(savedOpenGroups)

        // With the filter they answer. A new letter drops the filter still running for the last one.
        @OptIn(ExperimentalCoroutinesApi::class)
        private val entries: Flow<Found?> =
            combine(cards, mutableFilter, ::Pair)
                .mapLatest { (cards, filter) ->
                    // mapLatest runs this in the coroutine that brings the next filter, until it first suspends.
                    yield()
                    val job = currentCoroutineContext().job

                    fun search(filter: CompendiumFilter) = cards.filterCompendium(filter) { job.ensureActive() }
                    search(filter)?.let { found ->
                        val unfiltered = filter.copy(colors = emptySet(), sets = emptySet())
                        Found(
                            filter,
                            cards.library.groupByName(found),
                            withoutFilters =
                                found.isEmpty() && filter.query.isNotBlank() && filter != unfiltered &&
                                    !search(unfiltered).isNullOrEmpty(),
                        )
                    }
                }.flowOn(filterDispatcher)

        // Toggling a group only redoes the cells, not the filter. Keeps the last ones until the filter ends.
        val results: StateFlow<SearchResults?> =
            combine(entries, mutableOpenGroups) { found, open ->
                found?.let { SearchResults(it.filter, it.entries.toGridCells(open), it.withoutFilters) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        init {
            viewModelScope.launch {
                cards.first { !it.loading }
                updateFilter { it }
            }
        }

        fun chooseCardLanguage(language: CardLanguage) = source.chooseLanguage(language)

        fun toggleGroup(name: String) {
            val open = mutableOpenGroups.value.let { if (name in it) it - name else it + name }
            mutableOpenGroups.value = open
            savedOpenGroups = open
        }

        // Atomic, so a change made from a stale composed filter can't overwrite another one.
        fun updateFilter(transform: (CompendiumFilter) -> CompendiumFilter) {
            savedFilter =
                mutableFilter.updateAndGet { old -> cards.value.library.withAnOfferedKind(transform(old)) }
        }
    }
