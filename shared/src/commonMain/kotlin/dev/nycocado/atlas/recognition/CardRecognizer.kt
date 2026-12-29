package dev.nycocado.atlas.recognition

// The size of the image model's input.
private const val IMAGE_WIDTH = 224
private const val IMAGE_HEIGHT = 308

// How far ahead of the second card the first has to be to be sure of it (ADR 0017).
private const val MARGIN = 0.08f

// Under this similarity, what is in the photo is taken for no card. A first value, still to be measured.
private const val SIMILARITY_FLOOR = 0.60f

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
)

sealed interface Recognition {
    // What was found in the photo.
    val seen: SeenCard?

    class ThisCard(
        override val seen: SeenCard,
    ) : Recognition {
        val card: String get() = seen.likely.first().id
    }

    class OneOfThese(
        override val seen: SeenCard,
    ) : Recognition

    // With nothing seen when no corners make a card, and otherwise with what isn't similar enough to any card.
    class NoCard(
        override val seen: SeenCard?,
    ) : Recognition
}

// From a photo to a card, the same way as the Python of tools/recognition, which the accuracy was measured with. Both
// models get an image as red, green and blue from 0 to 255, pixel by pixel.
class CardRecognizer(
    // From a view of 512 x 512 to 4 maps of 128 x 128, one per corner of the card.
    private val detector: (FloatArray) -> FloatArray,
    // From a straightened card, 224 wide and 308 high, to its embedding, of any length.
    private val imageModel: (FloatArray) -> FloatArray,
    private val cardImages: CardEmbeddings,
) {
    // The photo is upright or on any side. among: the ids of the cards to look at. With one alone there is no margin, so
    // the answer is never sure of it.
    fun recognize(
        photo: Picture,
        among: (String) -> Boolean = { true },
    ): Recognition {
        if (cardImages.cards.none(among)) return Recognition.NoCard(null)
        val corners = findCorners(photo, detector) ?: return Recognition.NoCard(null)
        val seen = waysUp(corners).map { compare(photo, it, among) }.maxBy { it.likely.first().similarity }
        val first = seen.likely.first().similarity
        val second = seen.likely.getOrNull(1)?.similarity
        return when {
            // Not "less than the floor", which isn't true of a similarity that isn't a number.
            !(first >= SIMILARITY_FLOOR) -> Recognition.NoCard(seen)

            second != null && first - second >= MARGIN -> Recognition.ThisCard(seen)

            else -> Recognition.OneOfThese(seen)
        }
    }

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
