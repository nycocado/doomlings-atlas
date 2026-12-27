package dev.nycocado.atlas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import dev.nycocado.atlas.cardpane.CardKey
import dev.nycocado.atlas.ui.component.DockTab

@Composable
fun rememberBackStack(sideBySide: Boolean): BackStack {
    val stack = rememberNavBackStack(CompendiumKey)
    val latest by rememberUpdatedState(sideBySide)
    return remember(stack) { BackStack(stack) { latest } }
}

// The only code that changes the back stack. While one screen gives way to another both take taps, so a screen asks for a
// move in its own name and the move is dropped once that screen is no longer in use. Its lifecycle can't tell: a screen
// that arrives is only resumed when its animation ends, and taps on it count before that.
@Stable
class BackStack internal constructor(
    private val stack: NavBackStack<NavKey>,
    // The window has room for a card beside the list.
    private val sideBySide: () -> Boolean,
) {
    val keys: List<NavKey> get() = stack

    val cardBesideList: Boolean get() = sideBySide() && stack.last() is CardKey

    // On top, or the list with a card beside it.
    fun inUse(screen: NavKey): Boolean = stack.last() == screen || (screen == CompendiumKey && cardBesideList)

    // What the list opens takes the place of the card beside it.
    fun open(
        from: NavKey,
        key: NavKey,
    ) {
        if (!inUse(from)) return
        dropAbove(from)
        stack.add(key)
    }

    fun leave(screen: NavKey) {
        if (stack.last() == screen) back()
    }

    // How many screens closed by a button are still finishing their move.
    internal var closing = 0

    // A screen's own back button. The one of the screen that was closed over it was at the same place, so a second quick tap
    // was for that one, and is dropped.
    fun backFrom(screen: NavKey) {
        if (closing == 0) leave(screen)
    }

    // For the system's back, which is no screen's.
    fun back() {
        if (stack.size > 1) stack.removeLastOrNull()
    }

    // The dock belongs to both tabs, so it works from a screen that is leaving too, and wins over the one arriving. False
    // when the tab was already there.
    fun show(tab: DockTab): Boolean {
        val before = stack.toList()
        if (ScoreKey in stack) {
            dropAbove(ScoreKey)
            if (tab == DockTab.Cards) back()
        } else {
            // A card beside the list stays.
            while (!inUse(CompendiumKey)) back()
            if (tab == DockTab.Score) stack.add(ScoreKey)
        }
        return stack.toList() != before
    }

    private fun dropAbove(screen: NavKey) {
        while (stack.last() != screen) stack.removeLastOrNull()
    }
}
