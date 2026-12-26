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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.carddetail.CardDetailScreen
import dev.nycocado.atlas.leave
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
) : NavKey

// The back stack is the only record of the open card, so it is restored with it.
@Composable
fun rememberCardPane(
    backStack: NavBackStack<NavKey>,
    cards: State<CardsInLanguage>,
    onLanguageChange: (CardLanguage) -> Unit,
): CardPane {
    val pane = remember(backStack) { CardPane(backStack, cards, onLanguageChange) }
    backStack.lastOrNull { it is CardKey }?.let { open -> SideEffect { pane.lastCard = open as CardKey } }
    return pane
}

@Stable
class CardPane internal constructor(
    private val backStack: NavBackStack<NavKey>,
    private val cards: State<CardsInLanguage>,
    private val onLanguageChange: (CardLanguage) -> Unit,
) {
    // The card's pane takes the card with it as it fades out: the card leaves the back stack before the pane hides,
    // so the list's detail placeholder shows the last card meanwhile (#48). Never cleared: the placeholder only shows
    // beside the list, and clearing it at the wrong frame would empty the pane mid-fade.
    internal var lastCard by mutableStateOf<CardKey?>(null)

    // Whether the list's search is in use, which only matters while the list is beside the card.
    internal var searchHasFocus = false

    val isOpen: Boolean get() = backStack.any { it is CardKey }

    fun open(id: String) {
        // The card already open stays as it is.
        if (openCards.singleOrNull()?.id == id) return
        val key = CardKey(id, opening = Random.nextInt())
        backStack.removeAll { it is CardKey }
        backStack.add(key)
    }

    // On top of the open card, which back returns to.
    fun openCited(id: String) {
        backStack.add(CardKey(id, openCards.size, Random.nextInt()))
    }

    private val openCards get() = backStack.filterIsInstance<CardKey>()

    fun close(key: CardKey) = backStack.leave(key)

    // Movable, so it keeps its tilt and scroll. One per depth, as a cited card and its citer are on screen together.
    private val contents = mutableMapOf<Int, @Composable (CardKey, ListDetailLayout, Boolean, () -> Unit) -> Unit>()

    private fun contentAt(depth: Int) =
        contents.getOrPut(depth) {
            movableContentOf { key: CardKey, layout: ListDetailLayout, interactive: Boolean, onAboutClick: () -> Unit ->
                val (language, library, translations) = cards.value
                val lookup = library.lookup(key.id)
                if (lookup == CardLookup.Missing && interactive) LaunchedEffect(key) { close(key) }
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
                            onBack = if (interactive) ({ close(key) }) else ({}),
                            onAboutClick = onAboutClick,
                            onCardClick = if (interactive) ::openCited else ({}),
                        )
                    }
                }
            }
        }

    @Composable
    fun Detail(
        key: CardKey,
        layout: ListDetailLayout,
        onAboutClick: () -> Unit,
    ) = contentAt(key.depth)(key, layout, true, onAboutClick)

    @Composable
    fun DetailPlaceholder(layout: ListDetailLayout) {
        lastCard?.let { contentAt(it.depth)(it, layout, false, {}) }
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
) {
    if (layout.cardSetsStatusBarIcons) StatusBarIcons(darkIcons)
}
