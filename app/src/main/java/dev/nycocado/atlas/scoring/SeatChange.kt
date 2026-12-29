package dev.nycocado.atlas.scoring

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed

// A player on the way to another seat of the table, by the link of their sheet or under a finger. The game only knows once
// they have it.
@Stable
class SeatChange(
    choosing: Int? = null,
) {
    // The id of the player whose new seat the next tap picks. Saved, as an open sheet is.
    var choosing by mutableStateOf(choosing)
        private set

    // The id of the player under the finger. It isn't saved: a finger doesn't outlive the screen.
    var held by mutableStateOf<Int?>(null)
        private set

    // The seat under the finger, null over anything that isn't a player's. Their own until the finger itself moves.
    var over by mutableStateOf<Int?>(null)
        private set

    // The last player who got another seat, in front of the others on the way there.
    internal var moved by mutableStateOf<Int?>(null)

    // Where the player under the finger is, from the table's top left corner, as everything here but root.
    internal var heldAt by mutableStateOf(Offset.Zero)
        private set

    private var finger = Offset.Zero

    // How far the finger has gone since it lifted them, without what the table moved under it, and how far is a move.
    private var gone = Offset.Zero
    private var slop = 0f
    private var moves = false

    // Where the table is in the window, null until its first layout.
    private var root: Offset? = null

    // Where each player's token rests, written as the table is laid out.
    internal var seats = emptyList<Rect>()

    fun choose(id: Int) {
        choosing = id
    }

    fun giveUp() {
        choosing = null
        letGo()
    }

    internal fun letGo() {
        held = null
        over = null
    }

    internal fun seatAt(at: Offset): Int? = seats.indexOfFirst { at in it }.takeIf { it >= 0 }

    internal fun lift(
        id: Int,
        seat: Int,
        at: Offset,
        slop: Float,
    ) {
        finger = at
        gone = Offset.Zero
        moves = false
        this.slop = slop
        heldAt = seats[seat].topLeft
        over = seat
        held = id
    }

    internal fun fingerAt(at: Offset) {
        // Given up with the finger still down.
        if (held == null) return
        gone += at - finger
        if (gone.getDistance() > slop) moves = true
        goesTo(at)
    }

    private fun goesTo(at: Offset) {
        heldAt += at - finger
        finger = at
        if (moves) over = seatAt(at)
    }

    // The same for a table that is now there: tableAt only hears of it once the frame's layout is over, a frame late for the
    // player to stay under the finger.
    internal fun heldAt(table: Offset) = heldAt + (root ?: table) - table

    // The page scrolls, or its header closes, under a finger that stays where it is.
    internal fun tableAt(at: Offset) {
        val by = at - (root ?: at)
        root = at
        if (held != null && by != Offset.Zero) goesTo(finger - by)
    }

    companion object {
        val Saver = Saver<SeatChange, Int>({ it.choosing }, { SeatChange(it) })

        // For previews, where no finger can hold anyone.
        internal fun holding(
            id: Int,
            over: Int,
            at: Offset,
        ) = SeatChange().apply {
            held = id
            this.over = over
            heldAt = at
        }
    }
}

// Holding a player lifts them, and they go with that finger until it leaves. For the whole table, whose place under the finger
// changes less than a token's.
// Handwritten: detectDragGesturesAfterLongPress goes on with another finger once the first one leaves, and lets the token
// below take a hold as a tap.
internal suspend fun PointerInputScope.liftPlayers(
    seats: SeatChange,
    // False to leave the finger alone.
    onLift: (seat: Int, at: Offset) -> Boolean,
    onDrop: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val seat = seats.seatAt(down.position) ?: return@awaitEachGesture
    val hold = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
    // A finger that went sideways scrolls nothing, so nothing stopped the wait.
    if ((hold.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
    if (!onLift(seat, hold.position)) return@awaitEachGesture
    var dropped = false
    try {
        while (true) {
            // Before the token and the page, for neither to see a tap or a scroll in it.
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.find { it.id == hold.id } ?: break
            // As it comes when Android cancels the touch.
            if (change.isConsumed) break
            change.consume()
            if (change.changedToUpIgnoreConsumed()) {
                dropped = true
                break
            }
            seats.fingerAt(change.position)
        }
    } finally {
        if (dropped) onDrop()
        seats.letGo()
    }
}
