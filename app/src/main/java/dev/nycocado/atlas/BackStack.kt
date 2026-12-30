package dev.nycocado.atlas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import dev.nycocado.atlas.ui.component.DockTab

@Composable
fun rememberBackStack(): BackStack {
    val stack = rememberNavBackStack(CompendiumKey)
    return remember(stack) { BackStack(stack) }
}

// The only code that changes the back stack. While one screen gives way to another both take taps, so a screen asks for a
// move in its own name and the move is dropped once that screen is no longer in use. Its lifecycle can't tell: a screen
// that arrives is only resumed when its animation ends, and taps on it count before that.
@Stable
class BackStack internal constructor(
    private val stack: NavBackStack<NavKey>,
    // Only a test gives a tab another screen.
    private val screenOf: (DockTab) -> NavKey? = DockTab::screen,
) {
    val keys: List<NavKey> get() = stack

    // The one the dock shows as open. Any but Cards sits over the list.
    val tab: DockTab get() = DockTab.entries.last { screenOf(it) in stack }

    // On top.
    fun inUse(screen: NavKey): Boolean = stack.last() == screen

    fun open(
        from: NavKey,
        key: NavKey,
    ) {
        if (inUse(from)) stack.add(key)
    }

    fun leave(screen: NavKey) {
        if (stack.last() == screen) back()
    }

    // For the system's back, which is no screen's.
    fun back() {
        if (stack.size > 1) stack.removeLastOrNull()
    }

    // The dock belongs to every tab, so it works from a screen that is leaving too, and wins over the one arriving. A tab
    // takes the place of the one that was over the list. False when the tab was already there.
    fun show(tab: DockTab): Boolean {
        val screen = screenOf(tab) ?: return false
        val before = stack.toList()
        dropAbove(if (tab == this.tab) screen else CompendiumKey)
        if (screen !in stack) stack.add(screen)
        return stack.toList() != before
    }

    private fun dropAbove(screen: NavKey) {
        while (stack.last() != screen) stack.removeLastOrNull()
    }
}
