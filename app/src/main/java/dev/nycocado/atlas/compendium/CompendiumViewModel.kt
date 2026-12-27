package dev.nycocado.atlas.compendium

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// Browses every card.
@HiltViewModel
class CompendiumViewModel
    @Inject
    constructor(
        private val source: CardSource,
        @FilterDispatcher filterDispatcher: CoroutineDispatcher,
        savedState: SavedStateHandle,
    ) : CardBrowserViewModel(source, filterDispatcher, savedState) {
        // Traits until the cards load: every set has them, so the row keeps its height.
        val kinds: StateFlow<List<CardKind>> =
            combine(cards, filter) { cards, filter ->
                cards.library.offeredKinds(filter)
                    ?: listOf(CardKind.Trait)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), listOf(CardKind.Trait))

        init {
            viewModelScope.launch {
                cards.first { !it.loading }
                updateFilter { it }
            }
        }

        fun chooseCardLanguage(language: CardLanguage) = source.chooseLanguage(language)

        override fun updateFilter(transform: (CompendiumFilter) -> CompendiumFilter) =
            super.updateFilter { old -> cards.value.library.withAnOfferedKind(transform(old)) }
    }
