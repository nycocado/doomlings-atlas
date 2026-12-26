package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardAssets
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.decodeCards
import kotlin.test.Test
import kotlin.test.assertEquals

// DropOfLifeTest builds its cards by hand; this pins them, and each Classic bonus's rule, to the real card data.
class DropOfLifeDataTest {
    private val traits = decodeCards(CardAssets.cardsJson).filterIsInstance<Trait>()
    private val classic = traits.filter { it.set == "classic" }.associateBy { it.name }

    @Test
    fun handMadeCardsMatchTheCardData() {
        (dropOfLifeCards.values + blackAndBlue).forEach { card ->
            val real = traits.single { it.id == card.id }
            assertEquals(
                listOf(real.name, real.points, real.colors, real.dominant, real.scoring),
                listOf(card.name, card.points, card.colors, card.dominant, card.scoring),
                card.name,
            )
        }
    }

    @Test
    fun classicBonusesCallTheirRules() {
        val expected =
            mapOf(
                "Egg Clusters" to ScoringRule.TraitsOfColor(CardColor.Blue),
                "Heat Vision" to ScoringRule.TraitsOfColor(CardColor.Red),
                "Overgrowth" to ScoringRule.TraitsOfColor(CardColor.Green),
                "Sticky Secretions" to ScoringRule.TraitsOfColor(CardColor.Purple),
                "Mindful" to ScoringRule.TraitsOfColor(null),
                "Pollination" to ScoringRule.TraitsWithFaceValue(1),
                "Immunity" to ScoringRule.NegativeFaceValues(2),
                "Tiny" to ScoringRule.TraitCount(-1),
                "Pack Behavior" to ScoringRule.ColorPairs,
                "Branches" to ScoringRule.OpponentPairsOfColor(CardColor.Green),
                "Apex Predator" to ScoringRule.MoreTraitsThanOpponents(4),
                "Symbiosis" to ScoringRule.LowestColorCount(2),
                "Brave" to ScoringRule.DominantsInHand(2),
                "Camouflage" to ScoringRule.HandSize,
                "Saudade" to ScoringRule.HandColors,
                "Sentience" to ScoringRule.ChosenColor,
                "Viral" to ScoringRule.OpponentsChosenColor(-1),
                "Faith" to ScoringRule.ChangeColor,
            )

        expected.forEach { (name, rule) -> assertEquals(rule, classic.getValue(name).scoring, name) }
    }
}
