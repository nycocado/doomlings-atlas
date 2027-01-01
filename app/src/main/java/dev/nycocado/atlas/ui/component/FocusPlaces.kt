package dev.nycocado.atlas.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

// Which of the texts and controls of a page has a keyboard's focus, from the top. Of each page that has it, or has it back once
// the ones over it leave, by the page's id: Android remembers none of a page that leaves the screen.
class FocusPlaces internal constructor(
    private val places: HashMap<Int, Int>,
    // The player took the focus out of the pages. Until one has it again, none is about to.
    private var elsewhere: Boolean,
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
        elsewhere = false
    }

    // The first control of a page that opens has it.
    internal fun opens(page: Int) {
        places[page] = 0
    }

    // Whether the page is about to have the focus.
    internal fun isAwaitedBy(page: Int) = !elsewhere && page in places && page != last

    internal fun nowIn(page: Int): Int? = places[page].takeIf { page == last && !elsewhere }

    // The page has it back at this place.
    internal fun awaits(
        page: Int,
        place: Int,
    ) {
        places[page] = place
        last = null
        elsewhere = false
    }

    internal fun leave() {
        elsewhere = true
    }

    internal companion object {
        val Saver =
            Saver<FocusPlaces, Pair<HashMap<Int, Int>, Boolean>>(
                { HashMap(it.places) to it.elsewhere },
                { (places, elsewhere) -> FocusPlaces(places, elsewhere) },
            )
    }
}

@Composable
internal fun rememberFocusPlaces(): FocusPlaces =
    rememberSaveable(saver = FocusPlaces.Saver) { FocusPlaces(HashMap(), elsewhere = false) }
