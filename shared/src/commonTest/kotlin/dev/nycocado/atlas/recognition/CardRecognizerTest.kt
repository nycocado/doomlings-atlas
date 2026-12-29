package dev.nycocado.atlas.recognition

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

// What Python gives for one drawn photo, in RecognitionScenes.kt. A picture is given by some of its pixels, in hex.
internal class Scene(
    val name: String,
    val width: Int,
    val height: Int,
    // Where the detector's 4 maps have their highest place, in cells, in each of its two looks.
    val looks: List<List<Pair<Double, Double>>>,
    val views: List<String>,
    // From the top left of the better way up.
    val corners: List<Pair<Double, Double>>,
    // The two ways up, and the same ones as the image model gets them.
    val straightened: List<String>,
    val shrunk: List<String>,
    val bestWayUp: Int,
    val likely: List<Pair<String, Double>>,
)

private const val MAP_SIDE = 128

class CardRecognizerTest {
    // The drawing, the maps, the image model and the card images of tools/recognition/kotlin_test_values.py.
    private fun draw(
        width: Int,
        height: Int,
    ) = Picture(
        width,
        height,
        IntArray(width * height) {
            val x = it % width
            val y = it / width
            val red = (x / 3 + y * 5 % 64) % 256
            val green = (x / 9 + y / 7) % 2 * 200 + 20
            val blue = (y / 3 + x * x / 50 % 64) % 256
            (0xff shl 24) or (red shl 16) or (green shl 8) or blue
        },
    )

    private fun maps(peaks: List<Pair<Double, Double>>) =
        FloatArray(4 * MAP_SIDE * MAP_SIDE) {
            val (peakX, peakY) = peaks[it / (MAP_SIDE * MAP_SIDE)]
            val x = it % MAP_SIDE - peakX
            val y = it / MAP_SIDE % MAP_SIDE - peakY
            max(-(x * x + y * y) / 4.5, -3.0).toFloat()
        }

    private fun describe(rgb: FloatArray): FloatArray {
        val sums = DoubleArray(24)
        for (i in rgb.indices) {
            val x = i / 3 % 224
            val y = i / 3 / 224
            sums[(y / 77 * 2 + x / 112) * 3 + i % 3] += rgb[i].toDouble()
        }
        return FloatArray(24) { (sums[it] / (77 * 112) - 127.5).toFloat() }
    }

    private val drawnCards =
        embeddings(
            (0 until 7).associate { i ->
                "card $i" to List(24) { d -> ((i * 37 + d * 23 + i * d * 11) % 17 - 8).toDouble() }
            },
        )

    private fun embeddings(rows: Map<String, List<Double>>): CardEmbeddings {
        val header =
            rows.keys.joinToString(
                prefix = """{"dimensions": ${rows.values.first().size}, "cards": [""",
                postfix = "]}\n",
            ) {
                "\"$it\""
            }
        val bytes =
            rows.values.flatMap { row ->
                val length = sqrt(row.sumOf { it * it })
                row.flatMap { value ->
                    val bits = (value / length).toFloat().toRawBits()
                    List(4) { (bits shr 8 * it).toByte() }
                }
            }
        return CardEmbeddings.decode(header.encodeToByteArray() + bytes)
    }

    // Python and OpenCV compute in 32 bits, and Kotlin places the pixels in 64, so a value that falls next to a half can
    // round to the other side: on real photos, in about 4 of 10,000. Anything else, such as a pixel's corner taken
    // for its center or another rule for halves, changes far more of them or by more than 1.
    private fun assertSamples(
        expected: String,
        rgb: FloatArray,
        width: Int,
        what: String,
    ) {
        val values = expected.filterNot { it.isWhitespace() }.chunked(2).map { it.toInt(16) }
        val height = rgb.size / 3 / width
        val apart =
            values.mapIndexed { i, value ->
                val x = i / 3 % 12 * (width - 1) / 11
                val y = i / 3 / 12 * (height - 1) / 11
                abs(value - rgb[(y * width + x) * 3 + i % 3])
            }
        assertEquals(12 * 12 * 3, values.size, what)
        assertTrue(apart.max() <= 1f, "$what: ${apart.max()} apart")
        assertTrue(apart.count { it > 0f } <= 4, "$what: ${apart.count { it > 0f }} values differ")
    }

    @Test
    fun theDetectorGetsTheTwoViewsPythonGivesIt() {
        for (scene in recognitionScenes) {
            val views = mutableListOf<FloatArray>()
            val detector = { view: FloatArray ->
                views += view
                maps(scene.looks[views.size - 1])
            }
            CardRecognizer(detector, ::describe, drawnCards).recognize(draw(scene.width, scene.height))
            assertEquals(2, views.size, scene.name)
            for ((expected, view) in scene.views.zip(views)) assertSamples(expected, view, 512, scene.name)
        }
    }

    private fun see(
        scene: Scene,
        imageModel: (FloatArray) -> FloatArray = ::describe,
        cards: CardEmbeddings = drawnCards,
    ): SeenCard {
        var look = 0
        val recognizer = CardRecognizer({ maps(scene.looks[look++]) }, imageModel, cards)
        return checkNotNull(recognizer.see(draw(scene.width, scene.height)))
    }

    // The maps are in 32 bits, which moves a corner by less than a thousandth of a pixel.
    @Test
    fun theCornersAreTheOnesPythonReads() {
        for (scene in recognitionScenes) {
            for ((expected, corner) in scene.corners.zip(see(scene).corners)) {
                assertEquals(expected.first, corner.x, 0.001, scene.name)
                assertEquals(expected.second, corner.y, 0.001, scene.name)
            }
        }
    }

    @Test
    fun theCardIsStraightenedBothWaysUpAsInPython() {
        val cards = embeddings(mapOf("this" to listOf(1.0, 0.0), "other" to listOf(0.0, 1.0)))
        for (scene in recognitionScenes) {
            for (better in 0..1) {
                val shrunk = mutableListOf<FloatArray>()
                val imageModel = { card: FloatArray ->
                    shrunk += card
                    if (shrunk.size - 1 == better) floatArrayOf(1f, 0f) else floatArrayOf(1f, 1f)
                }
                val straightened = see(scene, imageModel, cards).straightened
                assertEquals(541, straightened.width)
                assertSamples(scene.straightened[better], straightened.rgb(), 541, "${scene.name}, way up $better")
                assertEquals(2, shrunk.size)
                for ((expected, card) in scene.shrunk.zip(shrunk)) assertSamples(expected, card, 224, scene.name)
            }
        }
    }

    // A ten-thousandth is far more than the values that round to the other side change, and far less than the margin.
    @Test
    fun theCardsComeInPythonsOrder() {
        for (scene in recognitionScenes) {
            val seen = see(scene)
            assertEquals(scene.likely.map { it.first }, seen.likely.map { it.id }, scene.name)
            for ((expected, card) in scene.likely.zip(seen.likely)) {
                assertEquals(expected.second, card.similarity.toDouble(), 0.0001, scene.name)
            }
            assertSamples(scene.straightened[scene.bestWayUp], seen.straightened.rgb(), 541, scene.name)
        }
    }

    // From here on, the images don't matter: only what the two models answer.
    private val square = listOf(40.0 to 30.0, 80.0 to 30.0, 80.0 to 90.0, 40.0 to 90.0)

    // Six cards, each with a direction of its own: how similar the photo is to each is what the image model answers.
    private val sixCards =
        embeddings((0 until 6).associate { i -> "card $i" to List(7) { if (it == i) 1.0 else 0.0 } })

    // An answer with these similarities to the six cards. It isn't normalized, as the real model's.
    private fun similar(vararg similarities: Double): FloatArray {
        val all = similarities.toList() + List(6 - similarities.size) { 0.0 }
        return (all + sqrt(1 - all.sumOf { it * it })).map { (it * 40).toFloat() }.toFloatArray()
    }

    private fun answer(
        vararg waysUp: FloatArray,
        among: (String) -> Boolean = { true },
    ): Recognition {
        var way = 0
        return CardRecognizer({ maps(square) }, { waysUp[way++ % waysUp.size] }, sixCards)
            .recognize(draw(64, 64), among)
    }

    @Test
    fun aCardAheadByTheMarginIsThisCard() {
        val answer = assertIs<Recognition.ThisCard>(answer(similar(0.1, 0.60, 0.691)))
        assertEquals("card 2", answer.card)
        assertEquals(5, answer.seen.likely.size)
    }

    @Test
    fun aCardNotAheadByTheMarginIsOneOfTheFiveMostSimilar() {
        val answer = assertIs<Recognition.OneOfThese>(answer(similar(0.1, 0.62, 0.69, 0.05, 0.2, 0.15)))
        assertEquals(listOf("card 2", "card 1", "card 4", "card 5", "card 0"), answer.seen.likely.map { it.id })
    }

    @Test
    fun aCardUnderTheFloorIsNeverThisCardHoweverFarAhead() {
        val answer = assertIs<Recognition.OneOfThese>(answer(similar(0.599, 0.1)))
        assertEquals(
            "card 0",
            answer.seen.likely
                .first()
                .id,
        )
        assertIs<Recognition.ThisCard>(answer(similar(0.601, 0.1)))
    }

    @Test
    fun theBetterWayUpHasTheHighestSimilarityAndTheMarginIsWithinIt() {
        // The first way up is further ahead, and the second has the highest similarity.
        assertIs<Recognition.OneOfThese>(answer(similar(0.68, 0.1), similar(0.1, 0.70, 0.65)))
        // The second card of the other way up doesn't count.
        val answer = assertIs<Recognition.ThisCard>(answer(similar(0.70, 0.1), similar(0.1, 0.69)))
        assertEquals("card 0", answer.card)
    }

    @Test
    fun onlyTheCardsAskedForAreCompared() {
        val image = similar(0.1, 0.68, 0.70)
        assertIs<Recognition.OneOfThese>(answer(image))
        val answer = assertIs<Recognition.ThisCard>(answer(image) { it != "card 2" })
        assertEquals("card 1", answer.card)
        assertEquals(
            listOf("card 1", "card 0"),
            answer.seen.likely
                .take(2)
                .map { it.id },
        )
        // The better way up is the better one for them, not for every card.
        val ways = arrayOf(similar(0.1, 0.65), similar(0.9, 0.2))
        assertEquals("card 1", assertIs<Recognition.ThisCard>(answer(*ways) { it != "card 0" }).card)
    }

    // The margin compares it with nothing, so it can't tell that card from another one.
    @Test
    fun oneCardAloneIsNeverSure() {
        val answer = assertIs<Recognition.OneOfThese>(answer(similar(0.9)) { it == "card 0" })
        assertEquals(listOf("card 0"), answer.seen.likely.map { it.id })
    }

    // Its corners are still those of a card.
    @Test
    fun amongNoCardsThereAreNoLikelyOnes() {
        val answer = assertIs<Recognition.OneOfThese>(answer(similar(0.9)) { false })
        assertEquals(emptyList(), answer.seen.likely)
        assertEquals(4, answer.seen.corners.size)
    }

    @Test
    fun cornersThatMakeNoCardAreNoCard() {
        val notACard =
            mapOf(
                "the wrong way around" to square.reversed(),
                "crossed" to listOf(square[0], square[2], square[1], square[3]),
                "a corner inside the others" to listOf(square[0], square[1], 50.0 to 45.0, square[3]),
                "three in a line" to listOf(square[0], square[1], 60.0 to 60.0, square[3]),
                "all in one place" to List(4) { square[0] },
            )
        for ((name, corners) in notACard) {
            var looks = 0
            val detector = { _: FloatArray ->
                looks++
                maps(corners)
            }
            val answer =
                CardRecognizer(detector, { error("nothing to straighten") }, sixCards).recognize(draw(64, 64))
            assertIs<Recognition.NoCard>(answer, name)
            assertEquals(1, looks, name)
        }
    }

    // The answers of card_shaped in tools/recognition/corner_detection.py, without its limits for the size.
    @Test
    fun cornersTooThinOrTooCrookedForACardAreNoCard() {
        // By the length of the top, of the bottom and the height, in cells of the maps.
        val shapes =
            mapOf(
                Triple(57, 57, 100) to false,
                Triple(59, 59, 100) to true,
                Triple(89, 89, 100) to true,
                Triple(90, 90, 100) to false,
                Triple(100, 100, 57) to false,
                Triple(100, 100, 59) to true,
                // One side seen from much closer than the one across.
                Triple(45, 60, 70) to false,
                Triple(46, 60, 70) to true,
                Triple(60, 45, 70) to false,
            )
        for ((shape, isCard) in shapes) {
            val (top, bottom, height) = shape
            val right = 10.0 + maxOf(top, bottom)
            val corners =
                listOf(
                    right - top to 14.0,
                    right to 14.0,
                    right to 14.0 + height,
                    right - bottom to 14.0 + height,
                )
            var looks = 0
            var straightened = 0
            // The second look finds nothing, so the corners are exactly these.
            val detector = { _: FloatArray -> maps(if (looks++ == 0) corners else corners.reversed()) }
            val imageModel = { _: FloatArray ->
                straightened++
                similar(0.9)
            }
            val answer = CardRecognizer(detector, imageModel, sixCards).recognize(draw(512, 512))
            if (isCard) {
                assertIs<Recognition.ThisCard>(answer, "$shape")
            } else {
                assertIs<Recognition.NoCard>(answer, "$shape")
            }
            assertEquals(2, looks, "$shape")
            assertEquals(if (isCard) 2 else 0, straightened, "$shape")
        }
    }

    // However close, or far, it is seen from.
    @Test
    fun aCardOfAnySizeIsACard() {
        val close = listOf(5.0 to 5.0, 85.0 to 5.0, 85.0 to 120.0, 5.0 to 120.0)
        val far = listOf(60.0 to 60.0, 67.0 to 60.0, 67.0 to 70.0, 60.0 to 70.0)
        for (corners in listOf(close, far)) {
            var looks = 0
            val detector = { _: FloatArray -> maps(if (looks++ == 0) corners else corners.reversed()) }
            assertIs<Recognition.ThisCard>(
                CardRecognizer(detector, { similar(0.9) }, sixCards).recognize(draw(512, 512)),
            )
        }
    }

    @Test
    fun aSecondLookThatIsNoCardKeepsTheCornersOfTheFirst() {
        var look = 0
        val answer =
            CardRecognizer({ maps(if (look++ == 0) square else square.reversed()) }, { similar(0.9) }, sixCards)
                .recognize(draw(512, 512))
        // A cell of the map is 4 pixels of the photo here.
        val corners = listOf(Corner(161.5, 121.5), Corner(321.5, 121.5), Corner(321.5, 361.5), Corner(161.5, 361.5))
        for ((expected, corner) in corners.zip(assertIs<Recognition.ThisCard>(answer).seen.corners)) {
            assertEquals(expected.x, corner.x, 0.001)
            assertEquals(expected.y, corner.y, 0.001)
        }
    }

    @Test
    fun aPhotoOfAnyShapeGetsAnAnswer() {
        for ((width, height) in listOf(1 to 1, 1 to 900, 3000 to 2, 541 to 757)) {
            CardRecognizer({ maps(square) }, { similar(0.9) }, sixCards).recognize(draw(width, height))
        }
        // The second look has only what is beyond the photo.
        val corner = listOf(1.0 to 1.0, 2.0 to 1.0, 2.0 to 2.0, 1.0 to 2.0)
        CardRecognizer({ maps(corner) }, { similar(0.9) }, sixCards).recognize(draw(1200, 40))
    }

    // Either would otherwise pass for an answer: a way up that isn't a number is ordered above every similarity.
    @Test
    fun aModelThatGoesWrongThrows() {
        val good = similar(0.9)
        for (wrong in listOf(FloatArray(7) { Float.NaN }, FloatArray(7), good.copyOf(6), good.infinite())) {
            assertFailsWith<IllegalArgumentException> { answer(wrong, good) }
            assertFailsWith<IllegalArgumentException> { answer(good, wrong) }
        }
        val maps = maps(square)
        for (wrong in listOf(maps.copyOf().also { it[70] = Float.NaN }, maps.copyOf(9), maps.infinite())) {
            assertFailsWith<IllegalArgumentException> {
                CardRecognizer({ wrong }, { good }, sixCards).recognize(draw(64, 64))
            }
        }
    }

    private fun FloatArray.infinite() = copyOf().also { it[1] = Float.POSITIVE_INFINITY }

    @Test
    fun theFirstCardCanBeSeenBeforeTheShapeAndTheFloorAreAskedFor() {
        fun see(
            corners: List<Pair<Double, Double>>,
            image: FloatArray,
        ) = CardRecognizer({ maps(corners) }, { image }, sixCards).see(draw(64, 64))

        val thin = listOf(40.0 to 30.0, 60.0 to 30.0, 60.0 to 90.0, 40.0 to 90.0)
        val refused = checkNotNull(see(thin, similar(0.1, 0.5, 0.2)))
        assertEquals("card 1", refused.likely.first().id)
        assertEquals(0.3f, refused.likely[0].similarity - refused.likely[1].similarity, 0.0001f)
        assertEquals(listOf(false, false, true), listOf(refused.cardShaped, refused.overFloor, refused.aheadByMargin))

        val sure = checkNotNull(see(square, similar(0.9)))
        assertEquals(listOf(true, true, true), listOf(sure.cardShaped, sure.overFloor, sure.aheadByMargin))
        val close = checkNotNull(see(square, similar(0.7, 0.65)))
        assertEquals(listOf(true, true, false), listOf(close.cardShaped, close.overFloor, close.aheadByMargin))

        assertNull(see(square.reversed(), similar(0.9)))
    }
}
