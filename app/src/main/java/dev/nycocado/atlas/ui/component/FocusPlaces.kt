package dev.nycocado.atlas.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

// Which of the texts and controls of a page has a keyboard's focus, from the top. Of each page that has it, or has it back once
// the ones over it leave, by the page's id: Android remembers none of a page that leaves the screen.
class FocusPlaces internal constructor(
    private val places: HashMap<Int, Int>,
) {
    // The page that had it last. None in a window made again.
    private var last: Int? = null

    internal operator fun get(page: Int): Int? = places[page]

    internal operator fun set(
        page: Int,
        place: Int,
    ) {
        places[page] = place
        last = page
    }

    // The first control of a page that opens has it.
    internal fun opens(page: Int) {
        places[page] = 0
    }

    // Whether the page is about to have the focus.
    internal fun isAwaitedBy(page: Int) = page in places && page != last

    // The player took the focus elsewhere.
    internal fun clear() = places.clear()

    internal companion object {
        val Saver = Saver<FocusPlaces, HashMap<Int, Int>>({ HashMap(it.places) }, { FocusPlaces(it) })
    }
}

@Composable
internal fun rememberFocusPlaces(): FocusPlaces = rememberSaveable(saver = FocusPlaces.Saver) { FocusPlaces(HashMap()) }
