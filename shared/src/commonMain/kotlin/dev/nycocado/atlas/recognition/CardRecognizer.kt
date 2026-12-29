package dev.nycocado.atlas.recognition

import kotlin.math.max
import kotlin.math.min

// The size of the image model's input.
private const val IMAGE_WIDTH = 224
private const val IMAGE_HEIGHT = 308

// The limits of the answer. All but the margin are first values, still to be measured (#453).

// How far ahead of the second card the first has to be to be sure of it (ADR 0017).
private const val MARGIN = 0.08f

// Under this similarity, the app is never sure of the first card, however far ahead it is.
private const val SIMILARITY_FLOOR = 0.60f

// The shape of a card seen in perspective: its short sides over its long ones, 0.72 seen from the front, and a side over
// the one across from it, where that is longer. A card has to be between the first two and over the third.
private const val THINNEST = 0.58f
private const val WIDEST = 0.9f
private const val OPPOSITE_SIDES = 0.75f

private const val LIKELY_CARDS = 5

data class LikelyCard(
    val id: String,
    // To the card image, from -1 to 1.
    val similarity: Float,
)

class SeenCard(
    // In the photo, clockwise from the top left of the card as it is straightened.
    val corners: List<Corner>,
    val straightened: Picture,
    // The most similar first, 5 at most.
    val likely: List<LikelyCard>,
) {
    val cardShaped: Boolean get() = cardShaped(corners)

    val overFloor: Boolean get() = likely.isNotEmpty() && likely[0].similarity >= SIMILARITY_FLOOR

    // Never with one card alone: with nothing to compare it to, it can't be told from another.
    val aheadByMargin: Boolean get() = likely.size > 1 && likely[0].similarity - likely[1].similarity >= MARGIN
}

sealed interface Recognition {
    class ThisCard(
        val seen: SeenCard,
    ) : Recognition {
        val card: String get() = seen.likely.first().id
    }

    class OneOfThese(
        val seen: SeenCard,
    ) : Recognition

    // No corners in the photo, or none with the shape of a card.
    data object NoCard : Recognition
}

// From a photo to a card. The views, the corners, the straightening, the comparison and the margin are the ones of the
// Python of tools/recognition, which the accuracy was measured with. The similarity floor and the shape of the corners
// are additions that accuracy doesn't include.
//
// Both models get an image as red, green and blue from 0 to 255, pixel by pixel. An answer of another size, with a value
// that isn't a finite number, or an embedding of zeros alone throws IllegalArgumentException.
class CardRecognizer(
    // From a view of 512 x 512 to 4 maps of 128 x 128, one per corner of the card.
    private val detector: (FloatArray) -> FloatArray,
    // From a straightened card, 224 wide and 308 high, to its embedding, of any length.
    private val imageModel: (FloatArray) -> FloatArray,
    private val cardImages: CardEmbeddings,
) {
    // The photo can be on any side. among: which cards to look at, by their ids.
    fun recognize(
        photo: Picture,
        among: (String) -> Boolean = { true },
    ): Recognition {
        // Asked for before the image model runs, which takes most of the time.
        val corners = findCorners(photo, detector)?.takeIf(::cardShaped) ?: return Recognition.NoCard
        val seen = compareBothWaysUp(photo, corners, among)
        return if (seen.overFloor && seen.aheadByMargin) Recognition.ThisCard(seen) else Recognition.OneOfThese(seen)
    }

    // What the photo gives before any limit is asked for, to measure them: null only when no corners close.
    fun see(
        photo: Picture,
        among: (String) -> Boolean = { true },
    ): SeenCard? = findCorners(photo, detector)?.let { compareBothWaysUp(photo, it, among) }

    private fun compareBothWaysUp(
        photo: Picture,
        corners: List<Corner>,
        among: (String) -> Boolean,
    ) = waysUp(corners).map { compare(photo, it, among) }.maxBy { it.likely.firstOrNull()?.similarity ?: 0f }

    private fun compare(
        photo: Picture,
        corners: List<Corner>,
        among: (String) -> Boolean,
    ): SeenCard {
        val straightened = photo.straightened(corners)
        val embedding = imageModel(straightened.shrunk(IMAGE_WIDTH, IMAGE_HEIGHT).rgb())
        val likely = cardImages.similarities(embedding, among).sortedByDescending { it.similarity }.take(LIKELY_CARDS)
        return SeenCard(corners, straightened, likely)
    }
}

// By the shape alone: a card seen from close takes most of the photo. In 32 bits, as in Python.
private fun cardShaped(corners: List<Corner>): Boolean {
    val (top, right, bottom, left) = List(4) { sideFrom(corners, it).toFloat() }
    val across = top + bottom
    val along = left + right
    val ratio = min(across, along) / max(across, along)
    val opposite = min(min(top, bottom) / max(top, bottom), min(left, right) / max(left, right))
    return ratio > THINNEST && ratio < WIDEST && opposite > OPPOSITE_SIDES
}
