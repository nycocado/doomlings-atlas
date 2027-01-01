package dev.nycocado.atlas.scoring

import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.compendium.CardBrowserViewModel
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.FilterDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

// Browses the traits a game can have, by the names the rest of the game shows.
@HiltViewModel
class TraitPickerViewModel
    @Inject
    constructor(
        source: CardSource,
        @FilterDispatcher filterDispatcher: CoroutineDispatcher,
        savedState: SavedStateHandle,
    ) : CardBrowserViewModel(
            source,
            filterDispatcher,
            savedState,
            which = CompendiumFilter(CardKind.Trait, sets = scoredSets),
            namedInCardLanguage = true,
            // Of about a hundred cards: four times as long as that of the catastrophes, about a millisecond on a computer.
            listedAtOnce = true,
        )
