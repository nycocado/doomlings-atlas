package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardAssets
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.decodeCards
import kotlin.test.Test
import kotlin.test.assertEquals

// DropOfLifeTest builds each card's rule by hand; this pins the real Classic data to the same rules.
class DropOfLifeDataTest {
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
        val classic =
            decodeCards(CardAssets.cardsJson)
                .filterIsInstance<Trait>()
                .filter { it.set == "classic" && it.name in expected }

        assertEquals(expected.keys, classic.map { it.name }.toSet())
        classic.forEach { assertEquals(expected[it.name], it.scoring, it.id) }
    }
}
