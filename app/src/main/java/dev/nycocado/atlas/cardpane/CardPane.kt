package dev.nycocado.atlas.cardpane

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavKey
import dev.nycocado.atlas.BackStack
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.carddetail.CardDetailScreen
import dev.nycocado.atlas.ui.component.FocusPlaces
import dev.nycocado.atlas.ui.component.rememberFocusPlaces
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
data class CardKey(
    val id: String,
    // Tells one opening from the next, so each card starts at its top, with a tilt of its own. Random, so it never repeats one
    // of a card that is still leaving the screen.
    val opening: Int = 0,
) : NavKey

// The back stack is the only record of the open card, so it is restored with it.
@Composable
fun rememberCardPane(
    backStack: BackStack,
    cards: State<CardsInLanguage>,
    onLanguageChange: (CardLanguage) -> Unit,
): CardPane {
    val places = rememberFocusPlaces()
    return remember(backStack) { CardPane(backStack, cards, onLanguageChange, places) }
}

@Stable
class CardPane internal constructor(
    private val backStack: BackStack,
    private val cards: State<CardsInLanguage>,
    private val onLanguageChange: (CardLanguage) -> Unit,
    // Of the open cards, by their opening.
    private val places: FocusPlaces,
) {
    // Until the card on top takes it.
    internal fun waitsForTheFocus() =
        (backStack.keys.last() as? CardKey)?.let { places.isAwaitedBy(it.opening) } == true

    // Also under another screen, or under one it cites.
    val isOpen: Boolean get() = backStack.keys.any { it is CardKey }

    // In the name of the screen that asks, which back returns to.
    fun open(
        from: NavKey,
        id: String,
    ) = backStack.open(from, CardKey(id, Random.nextInt()))

    // Alone in the window.
    @Composable
    fun Detail(key: CardKey) {
        val (language, library, translations) = cards.value
        val lookup = library.lookup(key.id)
        // Also once a card over it leaves: a back gesture shows this one while the other is still on top.
        if (lookup == CardLookup.Missing) LaunchedEffect(key, backStack.inUse(key)) { backStack.leave(key) }
        if (lookup is CardLookup.Found) {
            CardDetailScreen(
                lookup.card,
                key.opening,
                translations,
                language,
                onLanguageChange,
                library,
                onBack = { backStack.leave(key) },
                // On top of this one, which back returns to.
                onCardClick = {
                    val cited = CardKey(it, Random.nextInt())
                    places.opens(cited.opening)
                    backStack.open(key, cited)
                },
                inUse = backStack.inUse(key),
                places = places,
            )
        }
    }
}
