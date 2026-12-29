package dev.nycocado.atlas.recognition

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.sqrt

private const val FLOAT_BYTES = 4

// How far from 1 the length of a row may be. In 32 bits it is off by less than a millionth.
private const val LENGTH_ERROR = 1e-3

@Serializable
private data class Header(
    val dimensions: Int,
    val cards: List<String>,
)

// What the image model answers for every card image, made on a computer because a phone takes minutes. The file is:
//
// 1. One line of JSON in UTF-8, ended by \n and with no other line break in it, with these two keys alone:
//    {"dimensions": 384, "cards": ["classic/traits/...", ...]}. The cards are the ids of cards.json, each once.
// 2. Right after it, one row per card in the order of that list, with nothing between rows or after the last. A row is
//    `dimensions` floats of 32 bits, lowest byte first, normalized to length 1. In numpy: rows.astype("<f4").tobytes()
//
// The ids are in the file, and not only their number, so that a row can't end up on another card if the order changes.
// Nothing here can tell that an id isn't in cards.json or that two are swapped: whoever makes the file has to check that
// its ids are the ones of cards.json, each on the row of its own card image.
class CardEmbeddings private constructor(
    val cards: List<String>,
    private val dimensions: Int,
    private val values: FloatArray,
) {
    // How similar an answer of the image model is to each of these cards, from -1 to 1. The answer has any length.
    internal fun similarities(
        embedding: FloatArray,
        among: (String) -> Boolean,
    ): List<LikelyCard> {
        require(embedding.size == dimensions) { "${embedding.size} values from the image model, not $dimensions" }
        val length = lengthOf(embedding, 0, dimensions)
        require(length.isFinite() && length > 0) { "An embedding of length $length from the image model" }
        return cards.mapIndexedNotNull { row, card ->
            if (!among(card)) return@mapIndexedNotNull null
            val from = row * dimensions
            var sum = 0.0
            for (i in 0 until dimensions) sum += embedding[i].toDouble() * values[from + i]
            LikelyCard(card, (sum / length).toFloat())
        }
    }

    companion object {
        // Throws IllegalArgumentException for a file that isn't exactly as described above.
        fun decode(file: ByteArray): CardEmbeddings {
            val lineEnd = file.indexOf('\n'.code.toByte())
            require(lineEnd >= 0) { "The embeddings have no header" }
            val (dimensions, cards) = Json.decodeFromString<Header>(file.decodeToString(0, lineEnd))
            require(dimensions > 0 && cards.isNotEmpty()) { "The embeddings are empty" }
            require(cards.toSet().size == cards.size) { "The embeddings have a card twice" }
            val start = lineEnd + 1
            val bytes = file.size - start
            require(bytes.toLong() == cards.size.toLong() * dimensions * FLOAT_BYTES) {
                "$bytes bytes of embeddings for ${cards.size} cards of $dimensions values"
            }
            // By hand: Kotlin's common library doesn't read numbers from bytes, and java.nio isn't in this source set.
            val values =
                FloatArray(cards.size * dimensions) {
                    val at = start + it * FLOAT_BYTES
                    var bits = 0
                    for (i in FLOAT_BYTES - 1 downTo 0) bits = (bits shl 8) or (file[at + i].toInt() and 0xff)
                    Float.fromBits(bits)
                }
            for ((row, card) in cards.withIndex()) {
                val length = lengthOf(values, row * dimensions, dimensions)
                require(abs(length - 1) < LENGTH_ERROR) { "The embedding of $card has length $length" }
            }
            return CardEmbeddings(cards, dimensions, values)
        }

        private fun lengthOf(
            values: FloatArray,
            from: Int,
            count: Int,
        ): Double {
            var sum = 0.0
            for (i in from until from + count) sum += values[i].toDouble() * values[i]
            return sqrt(sum)
        }
    }
}
