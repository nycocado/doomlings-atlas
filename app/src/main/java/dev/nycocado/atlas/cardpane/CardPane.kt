package dev.nycocado.atlas.cardpane

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.navigation3.runtime.NavKey
import dev.nycocado.atlas.BackStack
import dev.nycocado.atlas.CompendiumKey
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.carddetail.CardDetailScreen
import dev.nycocado.atlas.ui.component.FocusPlaces
import dev.nycocado.atlas.ui.component.rememberFocusPlaces
import dev.nycocado.atlas.ui.theme.StatusBarIcons
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
data class CardKey(
    val id: String,
    // How many cards sit under this one, each opened from a name cited in the one below.
    val depth: Int = 0,
    // Tells one opening from the next, so each card starts at its top, with a tilt of its own: a card opened from the
    // list takes over the saved state of the one before it at its depth. Random, so it never repeats one of a card that
    // is still leaving the screen.
    val opening: Int = 0,
    // Opened from the list, or cited in one that was: it goes beside the list where there is room. One of any other screen
    // has the whole window.
    val fromList: Boolean = true,
) : NavKey

internal val NavKey.isCardOfList get() = this is CardKey && fromList

// The back stack is the only record of the open card, so it is restored with it.
@Composable
fun rememberCardPane(
    backStack: BackStack,
    cards: State<CardsInLanguage>,
    onLanguageChange: (CardLanguage) -> Unit,
): CardPane {
    val places = rememberFocusPlaces()
    val pane = remember(backStack) { CardPane(backStack, cards, onLanguageChange, places) }
    backStack.keys.lastOrNull { it.isCardOfList }?.let { open -> SideEffect { pane.lastCard = open as CardKey } }
    return pane
}

@Stable
class CardPane internal constructor(
    private val backStack: BackStack,
    private val cards: State<CardsInLanguage>,
    private val onLanguageChange: (CardLanguage) -> Unit,
    // Of the open cards, by their opening.
    private val places: FocusPlaces,
) {
    // The card's pane takes the card with it as it fades out: the card leaves the back stack before the pane hides,
    // so the list's detail placeholder shows the last card meanwhile (#48). Never cleared: the placeholder only shows
    // beside the list, and clearing it at the wrong frame would empty the pane mid-fade.
    internal var lastCard by mutableStateOf<CardKey?>(null)

    private val fade = CardPaneFade()

    // Whether the list's search is in use, which only matters while the list is beside the card.
    internal var searchHasFocus = false

    // For the picture of the list as it was.
    internal var listHeader by mutableStateOf(ListHeader())

    private val list = FocusRequester()

    // The left arrow goes to the list from the card. A key pressed in the list means that the player is there: a card that only
    // shows once the cards load doesn't take the focus back then.
    internal val aroundList =
        Modifier.focusRequester(list).onPreviewKeyEvent {
            places.leave()
            false
        }

    // Until the card on top takes it.
    internal fun waitsForTheFocus() =
        (backStack.keys.last() as? CardKey)?.let { places.isAwaitedBy(it.opening) } == true

    // From the list, also under another screen that is over both.
    val isOpen: Boolean get() = backStack.keys.any { it.isCardOfList }

    // In the name of the screen that asks, which back returns to.
    fun open(
        from: NavKey,
        id: String,
    ) {
        val fromList = from == CompendiumKey
        // The card already open beside the list stays as it is.
        val open = backStack.keys.filterIsInstance<CardKey>().filter { it.fromList }
        if (fromList && open.singleOrNull()?.id == id) return
        backStack.open(from, CardKey(id, opening = Random.nextInt(), fromList = fromList))
    }

    // Movable, so it keeps its tilt and scroll. One per depth, as a cited card and its citer are on screen together.
    private val contents = mutableMapOf<Int, @Composable (CardKey, ListDetailLayout) -> Unit>()

    private fun contentAt(depth: Int) =
        contents.getOrPut(depth) { movableContentOf { key: CardKey, layout: ListDetailLayout -> Content(key, layout) } }

    @Composable
    private fun Content(
        key: CardKey,
        layout: ListDetailLayout,
    ) {
        val (language, library, translations) = cards.value
        val lookup = library.lookup(key.id)
        // Also once a card over it leaves: a back gesture shows this one while the other is still on top.
        if (lookup == CardLookup.Missing) LaunchedEffect(key, backStack.inUse(key)) { backStack.leave(key) }
        // The sheet shows beside the list even while the cards load.
        Box(if (layout.sideBySide) Modifier.closesTheKeyboard { searchHasFocus }.sheet() else Modifier) {
            if (lookup is CardLookup.Found) {
                CardDetailScreen(
                    lookup.card,
                    key.opening,
                    translations,
                    language,
                    onLanguageChange,
                    layout,
                    library,
                    onBack = { backStack.leave(key) },
                    // On top of this one, which back returns to.
                    onCardClick = {
                        val cited = CardKey(it, key.depth + 1, Random.nextInt(), key.fromList)
                        places.opens(cited.opening)
                        backStack.open(key, cited)
                    },
                    atLeft = list.takeIf { layout.sideBySide },
                    inUse = backStack.inUse(key),
                    places = places,
                )
            }
        }
    }

    @Composable
    fun Detail(
        key: CardKey,
        layout: ListDetailLayout,
        // Around the card, at its place.
        modifier: Modifier = Modifier,
    ) = Box(Modifier.fadesInPlace(fade, drawnOver = modifier), propagateMinConstraints = true) {
        if (key.fromList) {
            contentAt(key.depth)(key, layout)
        } else {
            // Alone in the window, also in one with room for the list. No placeholder ever takes its place, so it has no need
            // to move.
            Content(key, ListDetailLayout.Single)
        }
    }

    @Composable
    fun DetailPlaceholder(
        layout: ListDetailLayout,
        // Around the card, at its place.
        modifier: Modifier = Modifier,
    ) {
        Box(Modifier.fadesInPlace(fade, drawnOver = modifier), propagateMinConstraints = true) {
            lastCard?.let { contentAt(it.depth)(it, layout) }
        }
    }
}

// The list's search is still on screen beside the card, so it lets go when the player goes back to the card: a press or a
// mouse wheel, seen before the card's own controls. Anything else keeps its focus, such as a name cited in the card.
@Composable
private fun Modifier.closesTheKeyboard(searchHasFocus: () -> Boolean): Modifier {
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val touched = event.type == PointerEventType.Press || event.type == PointerEventType.Scroll
                if (touched && searchHasFocus()) {
                    focusManager.clearFocus()
                }
            }
        }
    }
}

@Composable
fun CardStatusBarIcons(
    layout: ListDetailLayout,
    darkIcons: Boolean,
    stays: Boolean,
) {
    if (layout.cardOwnsStatusBar) StatusBarIcons(darkIcons, stays)
}
