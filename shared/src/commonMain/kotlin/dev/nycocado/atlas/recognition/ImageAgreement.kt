package dev.nycocado.atlas.recognition

import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private val HELD_BACK_FOR = 2.seconds

// On a slow phone, at 1.7 s per image, two bad images in a row already take longer than that, and would open again a card
// still in front of the camera. On a fast one, more than three fit in it.
private const val IMAGES_WITHOUT_TO_LET_GO = 3

// What the images agree on while the player points the camera. A new one starts each time the camera opens, and with it
// the 2 seconds, so the time spent reading a card doesn't count.
class ImageAgreement(
    // The last card opened, whichever way: it doesn't open again until it is gone.
    private var heldBack: String? = null,
    private val time: TimeSource = TimeSource.Monotonic,
) {
    private var lastRecognized = time.markNow()
    private var imagesWithout = 0
    private var before: String? = null

    // The card to open after this image, null for none.
    fun see(answer: Recognition): String? {
        val card = (answer as? Recognition.ThisCard)?.card
        if (imagesWithout >= IMAGES_WITHOUT_TO_LET_GO && lastRecognized.elapsedNow() >= HELD_BACK_FOR) heldBack = null
        if (card != null && card == heldBack) {
            hold(card)
            return null
        }
        imagesWithout++
        if (card != null && card == before) {
            hold(card)
            return card
        }
        before = card
        return null
    }

    private fun hold(card: String) {
        heldBack = card
        lastRecognized = time.markNow()
        imagesWithout = 0
        before = null
    }
}
