package dev.nycocado.atlas.recognition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class ImageAgreementTest {
    private val time = TestTimeSource()

    private fun agreement(held: String? = null) = ImageAgreement(held, time)

    private fun seen(vararg ids: String) =
        SeenCard(emptyList(), Picture(1, 1, IntArray(1)), ids.map { LikelyCard(it, 0.9f) })

    private fun sureOf(id: String) = Recognition.ThisCard(seen(id))

    private val noCard = Recognition.NoCard(null)

    // What opens at each image, with the seconds since the image before.
    private fun ImageAgreement.opens(vararg images: Pair<Double, Recognition>) =
        images.map { (seconds, answer) ->
            time += seconds.seconds
            see(answer)
        }

    @Test
    fun oneSureImageDoesNotOpenAndTwoOfTheSameCardDo() {
        assertEquals(listOf(null, "Swarm"), agreement().opens(0.2 to sureOf("Swarm"), 0.2 to sureOf("Swarm")))
    }

    @Test
    fun theTwoImagesHaveToBeInARow() {
        val images = agreement().opens(0.2 to sureOf("Swarm"), 0.2 to noCard, 0.2 to sureOf("Swarm"))
        assertEquals(listOf<String?>(null, null, null), images)
    }

    @Test
    fun twoImagesSureOfDifferentCardsDoNotOpen() {
        val images = agreement().opens(0.2 to sureOf("Swarm"), 0.2 to sureOf("Kidney"), 0.2 to sureOf("Swarm"))
        assertEquals(listOf<String?>(null, null, null), images)
    }

    @Test
    fun imagesThatAreNotSureNeverOpen() {
        val unsure = Recognition.OneOfThese(seen("Swarm", "Kidney"))
        assertEquals(listOf<String?>(null, null, null), agreement().opens(0.2 to unsure, 0.2 to unsure, 0.2 to unsure))
    }

    @Test
    fun theCardJustOpenedDoesNotOpenAgainWhileRecognizedNowAndThen() {
        val agreement = agreement()
        agreement.opens(0.2 to sureOf("Swarm"), 0.2 to sureOf("Swarm"))
        repeat(5) {
            val images =
                agreement.opens(0.2 to sureOf("Swarm"), 0.2 to sureOf("Swarm"), 0.7 to noCard, 0.7 to noCard)
            assertEquals(listOf<String?>(null, null, null, null), images)
        }
    }

    @Test
    fun theCardJustOpenedOpensAgainAfterTwoSecondsWithoutBeingRecognized() {
        val agreement = agreement("Swarm")
        agreement.opens(1.0 to noCard, 1.0 to noCard)
        assertEquals(listOf(null, "Swarm"), agreement.opens(0.1 to sureOf("Swarm"), 0.1 to sureOf("Swarm")))
    }

    @Test
    fun lessThanTwoSecondsHoldItBackHoweverManyTheImages() {
        val agreement = agreement("Swarm")
        repeat(9) { agreement.opens(0.2 to noCard) }
        assertEquals(listOf<String?>(null, null), agreement.opens(0.1 to sureOf("Swarm"), 0.1 to sureOf("Swarm")))
    }

    @Test
    fun oneImageWithoutItIsNotEnoughHoweverLongItTook() {
        val agreement = agreement("Swarm")
        agreement.opens(5.0 to noCard)
        assertEquals(listOf<String?>(null, null), agreement.opens(1.7 to sureOf("Swarm"), 1.7 to sureOf("Swarm")))
    }

    @Test
    fun beingRecognizedStartsTheTwoSecondsOver() {
        val agreement = agreement("Swarm")
        agreement.opens(1.0 to noCard, 0.9 to noCard, 0.05 to sureOf("Swarm"), 1.0 to noCard, 0.9 to noCard)
        assertEquals(listOf<String?>(null, null), agreement.opens(0.05 to sureOf("Swarm"), 0.1 to sureOf("Swarm")))
    }

    @Test
    fun beingOnlyAmongTheLikelyCardsIsNotBeingRecognized() {
        val agreement = agreement("Swarm")
        val unsure = Recognition.OneOfThese(seen("Swarm", "Kidney"))
        agreement.opens(1.0 to unsure, 1.0 to unsure)
        assertEquals(listOf(null, "Swarm"), agreement.opens(0.1 to sureOf("Swarm"), 0.1 to sureOf("Swarm")))
    }

    @Test
    fun anotherCardOpensAtOnceAndIsThenTheOneHeldBack() {
        val agreement = agreement("Swarm")
        assertEquals(listOf(null, "Kidney"), agreement.opens(0.1 to sureOf("Kidney"), 0.1 to sureOf("Kidney")))
        assertEquals(listOf<String?>(null, null), agreement.opens(0.1 to sureOf("Kidney"), 0.1 to sureOf("Kidney")))
        assertEquals(listOf(null, "Swarm"), agreement.opens(0.1 to sureOf("Swarm"), 0.1 to sureOf("Swarm")))
    }

    @Test
    fun aSureImageFromBeforeTheHeldCardWasLetGoDoesNotCount() {
        val agreement = agreement("Swarm")
        agreement.opens(0.1 to sureOf("Swarm"), 1.0 to noCard, 1.0 to noCard)
        assertNull(agreement.opens(0.1 to sureOf("Swarm")).single())
    }
}
