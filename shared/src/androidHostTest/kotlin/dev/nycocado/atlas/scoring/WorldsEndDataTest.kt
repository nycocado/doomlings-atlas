package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardAssets
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.decodeCards
import kotlin.test.Test
import kotlin.test.assertEquals

// WorldsEndTest builds its cards by hand; this pins them to the real Classic data.
class WorldsEndDataTest {
    private val classic = decodeCards(CardAssets.cardsJson).filter { it.set == "classic" }

    @Test
    fun handMadeCatastrophesMatchTheClassicData() {
        val real = classic.filterIsInstance<Catastrophe>().associateBy { it.name }

        assertEquals(real.keys, classicCatastrophes.keys)
        classicCatastrophes.values.forEach { assertEquals(real.getValue(it.name).scoring, it.scoring, it.name) }
    }

    @Test
    fun handMadeTraitsMatchTheClassicData() {
        val real = classic.filterIsInstance<Trait>().associateBy { it.name }

        worldsEndTraits.values.forEach { card ->
            val trait = real.getValue(card.name)
            assertEquals(
                listOf(trait.points, trait.colors, trait.dominant, trait.scoring),
                listOf(card.points, card.colors, card.dominant, card.scoring),
                card.name,
            )
        }
    }
}
