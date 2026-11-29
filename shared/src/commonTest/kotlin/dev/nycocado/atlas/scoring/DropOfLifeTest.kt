package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardColor.Blue
import dev.nycocado.atlas.card.CardColor.Green
import dev.nycocado.atlas.card.CardColor.Purple
import dev.nycocado.atlas.card.CardColor.Red
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private fun trait(
    name: String,
    points: Int?,
    colors: List<CardColor> = emptyList(),
    dominant: Boolean = false,
    scoring: ScoringRule? = null,
): Pair<String, Trait> {
    val id = name.lowercase().replace(' ', '-')
    return name to
        Trait(
            "classic/traits/$id",
            "classic",
            "classic/traits/$id.webp",
            name,
            null,
            emptyList(),
            null,
            points,
            colors,
            dominant,
            emptyList(),
            emptyList(),
            scoring,
        )
}

// Classic cards with their printed points, colors, dominance and rules, which DropOfLifeDataTest pins to the card
// data; expected scores are worked out by hand from the printed text.
internal val dropOfLifeCards =
    mapOf(
        trait("Adorable", 4, listOf(Purple)),
        trait("Antlers", 3, listOf(Red)),
        trait("Bark", 2, listOf(Green)),
        trait("Big Ears", 1, listOf(Purple)),
        trait("Deep Roots", 2, listOf(Green)),
        trait("Delicious", 4),
        trait("Fangs", 1, listOf(Red)),
        trait("Bad", 1, listOf(Red)),
        trait("Leaves", 1, listOf(Green)),
        trait("Quick", 2, listOf(Red)),
        trait("Trunk", 1, listOf(Green)),
        trait("Woody Stems", 1, listOf(Green)),
        trait("Confusion", -2),
        trait("Kidney", null, listOf(Red), scoring = ScoringRule.CountByName(Zone.OwnPile)),
        trait("Random Fertilization", null, listOf(Green), scoring = ScoringRule.GenePoolSize),
        trait("Gratitude", null, scoring = ScoringRule.DifferentColors),
        trait("Egg Clusters", -1, listOf(Blue), scoring = ScoringRule.TraitsOfColor(Blue)),
        trait("Heat Vision", -1, listOf(Red), scoring = ScoringRule.TraitsOfColor(Red)),
        trait("Overgrowth", -1, listOf(Green), scoring = ScoringRule.TraitsOfColor(Green)),
        trait("Sticky Secretions", -1, listOf(Purple), scoring = ScoringRule.TraitsOfColor(Purple)),
        trait("Mindful", 0, scoring = ScoringRule.TraitsOfColor(null)),
        trait("Pollination", 1, listOf(Green), scoring = ScoringRule.TraitsWithFaceValue(1)),
        trait("Immunity", 4, listOf(Blue), true, ScoringRule.NegativeFaceValues(2)),
        trait("Tiny", 17, listOf(Blue), true, ScoringRule.TraitCount(-1)),
        trait("Pack Behavior", 3, listOf(Green), true, ScoringRule.ColorPairs),
        trait("Branches", 0, listOf(Green), scoring = ScoringRule.OpponentPairsOfColor(Green)),
        trait("Apex Predator", 4, listOf(Red), true, ScoringRule.MoreTraitsThanOpponents(4)),
        trait("Symbiosis", 3, listOf(Green), true, ScoringRule.LowestColorCount(2)),
        trait("Brave", 1, listOf(Red), scoring = ScoringRule.DominantsInHand(2)),
        trait("Camouflage", 1, listOf(Purple), true, ScoringRule.HandSize),
        trait("Saudade", 1, scoring = ScoringRule.HandColors),
        trait("Sentience", 2, listOf(Red), true, ScoringRule.ChosenColor),
        trait("Viral", 2, listOf(Purple), true, ScoringRule.OpponentsChosenColor(-1)),
        trait("Faith", 4, dominant = true, scoring = ScoringRule.ChangeColor),
    )

private fun card(name: String) = dropOfLifeCards.getValue(name)

private val catastrophes =
    listOf("ai-takeover", "deus-ex-machina", "glacial-meltdown").map {
        Catastrophe("classic/catastrophes/$it", "classic", "classic/catastrophes/$it.webp", it, emptyList(), null)
    }

private fun player(
    name: String,
    vararg pile: String,
    hand: List<String> = emptyList(),
    choices: Choices = Choices(),
) = Player(name, pile.map(::card), hand.map(::card), 5, 0, choices)

// Every game is one the rules allow: each card in one place only and at most 2 dominants per pile.
private fun scoresOf(vararg players: Player): List<PlayerScore> {
    val cards = players.flatMap { it.pile + it.hand }.map { it.name }
    require(cards.size == cards.toSet().size) { "a card is in two places: $cards" }
    require(players.all { player -> player.pile.count { it.dominant } <= 2 }) { "a pile has more than 2 dominants" }
    return FinishedGame(players.toList(), catastrophes).score()
}

private fun PlayerScore.rule(name: String) = breakdown.rules.single { it.card.name == name }

private val filler = player("Filler", "Delicious")

class DropOfLifeTest {
    @Test
    fun colorBonusesCountTheirColorIncludingThemselves() {
        // Blue: Egg Clusters, Immunity. Red: Heat Vision, Antlers. Green: Overgrowth. Purple: Sticky Secretions, Adorable.
        val pile =
            arrayOf("Egg Clusters", "Heat Vision", "Overgrowth", "Sticky Secretions", "Immunity", "Antlers", "Adorable")
        val score = scoresOf(player("Ana", *pile), filler).first()

        assertEquals(RuleValue(card("Egg Clusters"), 2, Counted.TraitsOfColor(Blue)), score.rule("Egg Clusters"))
        assertEquals(RuleValue(card("Heat Vision"), 2, Counted.TraitsOfColor(Red)), score.rule("Heat Vision"))
        assertEquals(RuleValue(card("Overgrowth"), 1, Counted.TraitsOfColor(Green)), score.rule("Overgrowth"))
        assertEquals(
            RuleValue(card("Sticky Secretions"), 2, Counted.TraitsOfColor(Purple)),
            score.rule("Sticky Secretions"),
        )
    }

    @Test
    fun mindfulCountsTheColorlessTraitsIncludingItself() {
        val score = scoresOf(player("Ana", "Mindful", "Saudade", "Confusion", "Adorable"), filler).first()

        // Faces 0 + 1 - 2 + 4, Mindful 3.
        assertEquals(RuleValue(card("Mindful"), 3, Counted.TraitsOfColor(null)), score.rule("Mindful"))
        assertEquals(6, score.score)
    }

    @Test
    fun pollinationCountsTheFaceValuesOfOneIncludingItself() {
        // Kidney, a compass star, has no face value of 1.
        val score = scoresOf(player("Ana", "Pollination", "Fangs", "Bad", "Adorable", "Kidney"), filler).first()

        assertEquals(RuleValue(card("Pollination"), 3, Counted.FaceValue(1)), score.rule("Pollination"))
    }

    @Test
    fun immunityGivesTwoForEachNegativeFaceValue() {
        val score = scoresOf(player("Ana", "Immunity", "Confusion", "Egg Clusters", "Adorable"), filler).first()

        assertEquals(RuleValue(card("Immunity"), 2, Counted.NegativeFaceValues, 4), score.rule("Immunity"))
        // Faces 4 - 2 - 1 + 4, Immunity 4, Egg Clusters 2.
        assertEquals(11, score.score)
    }

    @Test
    fun tinyLosesOneForEachTraitIncludingItself() {
        val score = scoresOf(player("Ana", "Tiny", "Adorable", "Antlers"), filler).first()

        assertEquals(RuleValue(card("Tiny"), 3, Counted.Traits, -3), score.rule("Tiny"))
        assertEquals(21, score.score)
    }

    @Test
    fun packBehaviorCountsThePairsOfEachColor() {
        // Green 3: 1 pair. Red 2: 1 pair. Purple 1: none. Colorless traits have no color.
        val pile = arrayOf("Pack Behavior", "Bark", "Overgrowth", "Antlers", "Fangs", "Adorable", "Mindful", "Saudade")
        val score = scoresOf(player("Ana", *pile), filler).first()

        assertEquals(RuleValue(card("Pack Behavior"), 2, Counted.ColorPairs), score.rule("Pack Behavior"))
    }

    @Test
    fun branchesCountsTheGreenPairsOfEachOpponentApart() {
        // Ben's 3 greens make 1 pair; Cy's and Di's single greens make no pair between them; Ana's greens don't count.
        val scores =
            scoresOf(
                player("Ana", "Branches", "Overgrowth"),
                player("Ben", "Bark", "Pollination", "Pack Behavior"),
                player("Cy", "Symbiosis"),
                player("Di", "Random Fertilization"),
            )

        assertEquals(RuleValue(card("Branches"), 1, Counted.OpponentPairsOfColor(Green)), scores[0].rule("Branches"))
    }

    @Test
    fun branchesReadsTheColorsAfterAnOpponentsFaith() {
        // Ben's 3 greens would make a pair; his Faith turns them blue.
        val ben =
            player("Ben", "Faith", "Bark", "Deep Roots", "Leaves", choices = Choices(faith = FaithChange(Green, Blue)))
        val scores = scoresOf(player("Ana", "Branches"), ben)

        assertEquals(RuleValue(card("Branches"), 0, Counted.OpponentPairsOfColor(Green)), scores[0].rule("Branches"))
    }

    @Test
    fun apexPredatorNeedsMoreTraitsThanEveryOpponentAndTiesDontCount() {
        val apex = card("Apex Predator")
        val ahead = scoresOf(player("Ana", "Apex Predator", "Fangs"), player("Ben", "Bark"), player("Cy", "Bad"))
        val tied =
            scoresOf(player("Ana", "Apex Predator", "Fangs"), player("Ben", "Bark"), player("Cy", "Bad", "Leaves"))

        assertEquals(RuleValue(apex, 1, Counted.MoreTraitsThanOpponents(2, 1), 4), ahead[0].rule("Apex Predator"))
        assertEquals(9, ahead[0].score)
        assertEquals(RuleValue(apex, 0, Counted.MoreTraitsThanOpponents(2, 2), 0), tied[0].rule("Apex Predator"))
        assertEquals(5, tied[0].score)
    }

    @Test
    fun symbiosisCountsTheLowestColorAmongThoseInThePile() {
        // Green 3, red 1, no blue or purple: the lowest count with a trait is red.
        val score = scoresOf(player("Ana", "Symbiosis", "Bark", "Overgrowth", "Fangs", "Mindful"), filler).first()

        assertEquals(RuleValue(card("Symbiosis"), 1, Counted.LowestColorCount(Red), 2), score.rule("Symbiosis"))
    }

    @Test
    fun symbiosisMustHaveTwoColorsOrMore() {
        val score = scoresOf(player("Ana", "Symbiosis", "Bark", "Mindful"), filler).first()

        assertEquals(RuleValue(card("Symbiosis"), 0, Counted.LowestColorCount(null), 0), score.rule("Symbiosis"))
    }

    @Test
    fun handBonusesReadTheHand() {
        // Apex Predator and Immunity are dominant; red, blue, green and a colorless trait.
        val hand = listOf("Apex Predator", "Immunity", "Bark", "Mindful")
        val score = scoresOf(player("Ana", "Brave", "Camouflage", "Saudade", hand = hand), filler).first()

        assertEquals(RuleValue(card("Brave"), 2, Counted.DominantsInHand, 4), score.rule("Brave"))
        assertEquals(RuleValue(card("Camouflage"), 4, Counted.CardsInHand), score.rule("Camouflage"))
        assertEquals(RuleValue(card("Saudade"), 3, Counted.ColorsInHand), score.rule("Saudade"))
        assertEquals(setOf(PlayerInput.Hand), needsOf(listOf(card("Brave"), card("Camouflage"), card("Saudade"))))
    }

    @Test
    fun saudadeReadsTheHandsPrintedColorsUnderFaith() {
        val ana =
            player(
                "Ana",
                "Faith",
                "Saudade",
                hand = listOf("Fangs", "Bark"),
                choices = Choices(faith = FaithChange(Red, Green)),
            )
        val score = scoresOf(ana, filler).first()

        assertEquals(RuleValue(card("Saudade"), 2, Counted.ColorsInHand), score.rule("Saudade"))
    }

    @Test
    fun sentienceCountsTheChosenColor() {
        val ana = player("Ana", "Sentience", "Bark", "Overgrowth", "Fangs", choices = Choices(sentience = Green))
        val score = scoresOf(ana, filler).first()

        assertEquals(RuleValue(card("Sentience"), 2, Counted.TraitsOfColor(Green)), score.rule("Sentience"))
        assertEquals(setOf(PlayerInput.SentienceColor), card("Sentience").scoring?.needs)
    }

    @Test
    fun sentienceWithoutAChoiceMarksItMissing() {
        val score = scoresOf(player("Ana", "Sentience", "Fangs"), filler).first()

        assertEquals(listOf(RuleValue(card("Sentience"), 0, Counted.ChoiceMissing)), score.breakdown.rules)
    }

    @Test
    fun viralTakesFromEachOpponentInTheirBreakdown() {
        val viral = card("Viral")
        val scores =
            scoresOf(
                player("Ana", "Viral", "Leaves", choices = Choices(viral = Green)),
                player("Ben", "Bark", "Overgrowth", "Fangs"),
                player("Cy", "Antlers"),
            )

        assertEquals(emptyList(), scores[0].breakdown.rules)
        assertEquals(emptyList(), scores[0].breakdown.opponentRules)
        assertEquals(listOf(RuleValue(viral, 2, Counted.TraitsOfColor(Green), -2)), scores[1].breakdown.opponentRules)
        // Faces 2 - 1 + 1, Overgrowth 2, Viral -2.
        assertEquals(2, scores[1].score)
        assertEquals(listOf(RuleValue(viral, 0, Counted.TraitsOfColor(Green), 0)), scores[2].breakdown.opponentRules)
        assertEquals(setOf(PlayerInput.ViralColor), viral.scoring?.needs)
    }

    @Test
    fun viralWithoutAChoiceMarksItMissingAndTakesNothing() {
        val scores = scoresOf(player("Ana", "Viral"), player("Ben", "Bark"))

        assertEquals(listOf(RuleValue(card("Viral"), 0, Counted.ChoiceMissing)), scores[0].breakdown.rules)
        assertEquals(emptyList(), scores[1].breakdown.opponentRules)
    }

    @Test
    fun faithDeclaresItsChange() {
        assertEquals(setOf(PlayerInput.FaithColors), card("Faith").scoring?.needs)
        assertFailsWith<IllegalArgumentException> { FaithChange(Red, Red) }
    }

    @Test
    fun faithMovesTraitsIntoTheColorSentienceCounts() {
        // Green 1 (Bark) without Faith; Sentience and Fangs turn green with it.
        val choices = Choices(sentience = Green, faith = FaithChange(Red, Green))
        val score = scoresOf(player("Ana", "Faith", "Sentience", "Fangs", "Bark", choices = choices), filler).first()

        assertEquals(RuleValue(card("Sentience"), 3, Counted.TraitsOfColor(Green)), score.rule("Sentience"))
    }

    @Test
    fun faithMovesTraitsIntoAndOutOfTheColorViralCounts() {
        // Without Faith, Ben has 1 green (Deep Roots) and Cy 2 (Trunk, Woody Stems).
        val scores =
            scoresOf(
                player("Ana", "Viral", "Leaves", choices = Choices(viral = Green)),
                player("Ben", "Faith", "Deep Roots", "Quick", choices = Choices(faith = FaithChange(Red, Green))),
                player("Cy", "Trunk", "Woody Stems"),
            )
        val viral = card("Viral")

        assertEquals(RuleValue(viral, 2, Counted.TraitsOfColor(Green), -2), scores[1].breakdown.opponentRules.single())
        assertEquals(RuleValue(viral, 2, Counted.TraitsOfColor(Green), -2), scores[2].breakdown.opponentRules.single())

        val out =
            scoresOf(
                player("Ana", "Viral", "Leaves", choices = Choices(viral = Green)),
                player("Ben", "Faith", "Deep Roots", "Quick", choices = Choices(faith = FaithChange(Green, Red))),
            )

        assertEquals(RuleValue(viral, 0, Counted.TraitsOfColor(Green), 0), out[1].breakdown.opponentRules.single())
    }

    @Test
    fun faithMovingTheLowestColorOutLeavesSymbiosisWithOneColor() {
        // Without Faith: green 2, purple 1, so +2. Big Ears turns green: one color only.
        val ana =
            player(
                "Ana",
                "Faith",
                "Symbiosis",
                "Big Ears",
                "Woody Stems",
                choices = Choices(faith = FaithChange(Purple, Green)),
            )
        val score = scoresOf(ana, filler).first()

        assertEquals(RuleValue(card("Symbiosis"), 0, Counted.LowestColorCount(null), 0), score.rule("Symbiosis"))
    }

    @Test
    fun faithChangesTheColorsGratitudeCounts() {
        // Red, green and purple without Faith; Big Ears turns red.
        val ana =
            player(
                "Ana",
                "Faith",
                "Gratitude",
                "Fangs",
                "Bark",
                "Big Ears",
                choices = Choices(faith = FaithChange(Purple, Red)),
            )
        val score = scoresOf(ana, filler).first()

        assertEquals(RuleValue(card("Gratitude"), 2, Counted.Colors), score.rule("Gratitude"))
    }

    @Test
    fun faithChangeAlsoMovesTheCountOfColorBonuses() {
        val ana =
            player(
                "Ana",
                "Faith",
                "Heat Vision",
                "Overgrowth",
                "Fangs",
                choices = Choices(faith = FaithChange(Green, Red)),
            )
        val score = scoresOf(ana, filler).first()

        assertEquals(RuleValue(card("Heat Vision"), 3, Counted.TraitsOfColor(Red)), score.rule("Heat Vision"))
        assertEquals(RuleValue(card("Overgrowth"), 0, Counted.TraitsOfColor(Green)), score.rule("Overgrowth"))
    }

    @Test
    fun aChoiceWithoutItsCardIsIgnored() {
        val choices = Choices(sentience = Red, viral = Green, faith = FaithChange(Green, Red))
        val scores = scoresOf(player("Ana", "Heat Vision", "Overgrowth", choices = choices), player("Ben", "Bark"))

        assertEquals(RuleValue(card("Heat Vision"), 1, Counted.TraitsOfColor(Red)), scores[0].rule("Heat Vision"))
        assertEquals(RuleValue(card("Overgrowth"), 1, Counted.TraitsOfColor(Green)), scores[0].rule("Overgrowth"))
        assertEquals(emptyList(), scores[1].breakdown.opponentRules)
    }
}
