package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor.Blue
import dev.nycocado.atlas.card.CardColor.Green
import dev.nycocado.atlas.card.CardColor.Purple
import dev.nycocado.atlas.card.CardColor.Red
import dev.nycocado.atlas.card.Catastrophe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun catastropheCard(
    name: String,
    scoring: WorldsEndRule? = null,
): Pair<String, Catastrophe> {
    val id = name.lowercase().replace(' ', '-')
    return name to
        Catastrophe(
            "classic/catastrophes/$id",
            "classic",
            "classic/catastrophes/$id.webp",
            name,
            emptyList(),
            null,
            scoring,
        )
}

// Classic cards as printed, beyond DropOfLifeTest's; WorldsEndDataTest pins them to the card data.
internal val worldsEndTraits =
    mapOf(
        classicTrait("Altruistic", null, scoring = ScoringRule.GenePoolSize),
        classicTrait("Blubber", 4, listOf(Blue)),
        classicTrait("Denial", 4, dominant = true, scoring = ScoringRule.IgnoreCatastrophe),
        classicTrait("Fear", 1),
        classicTrait("Optimistic Nihilism", 4, dominant = true),
        classicTrait("Prepper", 2, scoring = ScoringRule.ChooseCatastrophe),
        classicTrait("Retractable Claws", 5, listOf(Red)),
    )

internal val classicCatastrophes =
    mapOf(
        catastropheCard("AI Takeover", WorldsEndRule.ColorlessWorth(2)),
        catastropheCard("Deus Ex Machina", WorldsEndRule.DrawnTrait(5)),
        catastropheCard("Glacial Meltdown"),
        catastropheCard("Grey Goo", WorldsEndRule.MostTraits(-5)),
        catastropheCard("Ice Age", WorldsEndRule.TraitsOfColor(Red, -1)),
        catastropheCard("Mass Extinction"),
        catastropheCard("Mega Tsunami"),
        catastropheCard("Nuclear Winter"),
        catastropheCard("Overpopulation", WorldsEndRule.FewestTraits(4)),
        catastropheCard("Pulse Event"),
        catastropheCard("Retrovirus", WorldsEndRule.TraitsOfColor(Green, -1)),
        catastropheCard("Solar Flare", WorldsEndRule.TraitsOfColor(Purple, -1)),
        catastropheCard("Super Volcano", WorldsEndRule.TraitsOfColor(Blue, -1)),
        catastropheCard("The Big One", WorldsEndRule.MissingColors(-2)),
        catastropheCard("The Four Horsemen"),
    )

private fun card(name: String) = worldsEndTraits[name] ?: dropOfLifeCards.getValue(name)

private fun catastrophe(name: String) = classicCatastrophes.getValue(name)

private fun player(
    name: String,
    vararg pile: String,
    genePoolSize: Int = 5,
    choices: Map<String, Choice> = emptyMap(),
) = Player(name, pile.map(::card), emptyList(), genePoolSize, 0, choices)

// The 3rd catastrophe ends the game.
private fun scoresOf(
    third: String,
    vararg players: Player,
    first: String = "Mega Tsunami",
    second: String = "Pulse Event",
): List<PlayerScore> {
    requireLegalGame(players.toList())
    return FinishedGame(players.toList(), listOf(first, second, third).map(::catastrophe)).score()
}

private val filler = player("Filler", "Delicious")

class WorldsEndTest {
    @Test
    fun colorCatastrophesTakeOneForEachTraitOfTheirColor() {
        // Red: Antlers, Fangs. Green: Bark. Purple: Adorable, Big Ears. Blue: Blubber, Egg Clusters, Immunity.
        val pile = arrayOf("Antlers", "Fangs", "Bark", "Adorable", "Big Ears", "Blubber", "Egg Clusters", "Immunity")
        val counts = mapOf("Ice Age" to (Red to 2), "Retrovirus" to (Green to 1))
        val more = mapOf("Solar Flare" to (Purple to 2), "Super Volcano" to (Blue to 3))

        (counts + more).forEach { (name, expected) ->
            val (color, traits) = expected
            val score = scoresOf(name, player("Ana", *pile), filler).first()

            assertEquals(
                WorldsEndValue(catastrophe(name), traits, Counted.TraitsOfColor(color), -traits),
                score.breakdown.worldsEnd,
                name,
            )
        }
    }

    @Test
    fun iceAgeReadsTheColorsAfterFaith() {
        // Faith turns Antlers and Fangs green: no red left.
        val ana =
            player("Ana", "Faith", "Antlers", "Fangs", choices = classicChoices(faith = Choice.ColorChange(Red, Green)))
        val score = scoresOf("Ice Age", ana, filler).first()

        assertEquals(
            WorldsEndValue(catastrophe("Ice Age"), 0, Counted.TraitsOfColor(Red), 0),
            score.breakdown.worldsEnd,
        )
        assertEquals(8, score.score)
    }

    @Test
    fun theBigOneTakesTwoForEachMissingColor() {
        // Red and green only, colorless counts for none: blue and purple are missing.
        val score = scoresOf("The Big One", player("Ana", "Antlers", "Bark", "Fear"), filler)

        assertEquals(
            WorldsEndValue(catastrophe("The Big One"), 2, Counted.MissingColors, -4),
            score[0].breakdown.worldsEnd,
        )
        // Faces 3 + 2 + 1, then -4.
        assertEquals(2, score[0].score)
        // Delicious is colorless: all 4 missing.
        assertEquals(-4, score[1].score)
    }

    @Test
    fun greyGooTakesFiveFromEachPlayerWithTheMostTraits() {
        val scores =
            scoresOf(
                "Grey Goo",
                player("Ana", "Antlers", "Bark", "Fear"),
                player("Ben", "Adorable", "Big Ears", "Blubber"),
                player("Cy", "Delicious"),
            )

        assertEquals(
            WorldsEndValue(catastrophe("Grey Goo"), 1, Counted.TraitsAgainst(3, 3), -5),
            scores[0].breakdown.worldsEnd,
        )
        assertEquals(
            WorldsEndValue(catastrophe("Grey Goo"), 0, Counted.TraitsAgainst(1, 3), 0),
            scores[2].breakdown.worldsEnd,
        )
        // Ana 6 - 5, Ben 9 - 5, Cy 4.
        assertEquals(listOf(1, 4, 4), scores.map { it.score })
    }

    @Test
    fun overpopulationGivesFourToEachPlayerWithTheFewestTraits() {
        val scores =
            scoresOf(
                "Overpopulation",
                player("Ana", "Antlers", "Bark"),
                player("Ben", "Adorable"),
                player("Cy", "Delicious"),
            )

        assertEquals(
            WorldsEndValue(catastrophe("Overpopulation"), 0, Counted.TraitsAgainst(2, 1), 0),
            scores[0].breakdown.worldsEnd,
        )
        assertEquals(
            WorldsEndValue(catastrophe("Overpopulation"), 1, Counted.TraitsAgainst(1, 1), 4),
            scores[1].breakdown.worldsEnd,
        )
        assertEquals(listOf(5, 8, 8), scores.map { it.score })
    }

    @Test
    fun aiTakeoverMakesACompassStarWorthTwo() {
        // Altruistic would be the Gene Pool, 7.
        val score = scoresOf("AI Takeover", player("Ana", "Altruistic", "Antlers", genePoolSize = 7), filler).first()

        assertEquals(
            WorldsEndValue(catastrophe("AI Takeover"), 1, Counted.ColorlessTraitsWorth(2), 2),
            score.breakdown.worldsEnd,
        )
        assertEquals(FaceValues(traits = 1, total = 3), score.breakdown.faceValues)
        assertEquals(emptyList(), score.breakdown.rules)
        assertEquals(5, score.score)
    }

    @Test
    fun aiTakeoverMakesMindfulWorthTwoWithNoBonus() {
        // Mindful, Fear and Confusion are worth 2 each; Mindful's +3 is ignored.
        val score = scoresOf("AI Takeover", player("Ana", "Mindful", "Fear", "Confusion", "Bark"), filler).first()

        assertEquals(
            WorldsEndValue(catastrophe("AI Takeover"), 3, Counted.ColorlessTraitsWorth(2), 6),
            score.breakdown.worldsEnd,
        )
        assertEquals(emptyList(), score.breakdown.rules)
        assertEquals(8, score.score)
    }

    @Test
    fun aiTakeoverLeavesDominantColorlessTraitsUntouched() {
        // Faith and Optimistic Nihilism keep their 4; Faith still turns Bark blue, so Egg Clusters counts 2.
        val ana =
            player(
                "Ana",
                "Faith",
                "Optimistic Nihilism",
                "Bark",
                "Egg Clusters",
                "Fear",
                choices = classicChoices(faith = Choice.ColorChange(Green, Blue)),
            )
        val score = scoresOf("AI Takeover", ana, filler).first()

        assertEquals(
            WorldsEndValue(catastrophe("AI Takeover"), 1, Counted.ColorlessTraitsWorth(2), 2),
            score.breakdown.worldsEnd,
        )
        assertEquals(FaceValues(traits = 4, total = 9), score.breakdown.faceValues)
        assertEquals(listOf(RuleValue(card("Egg Clusters"), 2, Counted.TraitsOfColor(Blue))), score.breakdown.rules)
        assertEquals(13, score.score)
    }

    @Test
    fun immunityStillCountsThePrintedNegativeUnderAiTakeover() {
        val score = scoresOf("AI Takeover", player("Ana", "Immunity", "Confusion"), filler).first()

        assertEquals(
            listOf(RuleValue(card("Immunity"), 1, Counted.NegativeFaceValues, 2)),
            score.breakdown.rules,
        )
        // Immunity 4 + 2, Confusion 2 in place of its -2.
        assertEquals(8, score.score)
    }

    @Test
    fun pollinationStillCountsThePrintedOneUnderAiTakeover() {
        val score = scoresOf("AI Takeover", player("Ana", "Pollination", "Fear"), filler).first()

        // Itself and Fear.
        assertEquals(listOf(RuleValue(card("Pollination"), 2, Counted.FaceValue(1))), score.breakdown.rules)
        // Pollination 1 + 2, Fear 2 in place of its 1.
        assertEquals(5, score.score)
    }

    @Test
    fun deusExMachinaAddsTheDrawnTraitsFaceValueUpToFive() {
        val deus = catastrophe("Deus Ex Machina")
        val scores =
            scoresOf(
                "Deus Ex Machina",
                player("Ana", "Antlers", choices = classicChoices(drawnTrait = card("Tiny"))),
                player("Ben", "Bark", choices = classicChoices(drawnTrait = card("Confusion"))),
                player("Cy", "Fear", choices = classicChoices(drawnTrait = card("Kidney"))),
                player("Di", "Leaves", choices = classicChoices(drawnTrait = card("Retractable Claws"))),
                player("Ed", "Trunk"),
            )

        assertEquals(
            listOf(
                WorldsEndValue(deus, 17, Counted.DrawnTrait(card("Tiny")), 5),
                WorldsEndValue(deus, -2, Counted.DrawnTrait(card("Confusion")), -2),
                WorldsEndValue(deus, 0, Counted.DrawnTrait(card("Kidney")), 0),
                WorldsEndValue(deus, 5, Counted.DrawnTrait(card("Retractable Claws")), 5),
                WorldsEndValue(deus, 0, Counted.ChoiceMissing, 0),
            ),
            scores.map { it.breakdown.worldsEnd },
        )
        assertEquals(listOf(8, 0, 1, 6, 1), scores.map { it.score })
    }

    @Test
    fun catastrophesThatOnlyDiscardScoreNothing() {
        val discarding =
            listOf(
                "Glacial Meltdown",
                "Mass Extinction",
                "Mega Tsunami",
                "Nuclear Winter",
                "Pulse Event",
                "The Four Horsemen",
            )

        discarding.forEach { name ->
            val score =
                scoresOf(name, player("Ana", "Antlers", "Bark"), filler, first = "Ice Age", second = "Grey Goo").first()

            assertNull(score.breakdown.worldsEnd, name)
            assertEquals(5, score.score, name)
        }
    }

    @Test
    fun prepperChoosesAnotherCatastropheToEndOnForEveryPlayer() {
        // Ice Age came first; Grey Goo, the 3rd, doesn't count.
        val scores =
            scoresOf(
                "Grey Goo",
                player("Ana", "Prepper", "Bark", choices = classicChoices(prepper = catastrophe("Ice Age"))),
                player("Ben", "Antlers", "Fangs", "Heat Vision"),
                first = "Ice Age",
            )

        assertEquals(
            WorldsEndValue(catastrophe("Ice Age"), 3, Counted.TraitsOfColor(Red), -3),
            scores[1].breakdown.worldsEnd,
        )
        // Ana 2 + 2. Ben faces 3 + 1 - 1, Heat Vision 3, Ice Age -3.
        assertEquals(listOf(4, 3), scores.map { it.score })
    }

    @Test
    fun prepperChoiceWithoutPrepperInThePileIsIgnored() {
        val ana = player("Ana", "Antlers", choices = classicChoices(prepper = catastrophe("Overpopulation")))
        val score = scoresOf("Ice Age", ana, filler, first = "Overpopulation").first()

        assertEquals(
            WorldsEndValue(catastrophe("Ice Age"), 1, Counted.TraitsOfColor(Red), -1),
            score.breakdown.worldsEnd,
        )
    }

    @Test
    fun prepperChoiceOutsideTheGamesCatastrophesIsIgnored() {
        // Overpopulation isn't one of the 3, so the game ends on Ice Age, the 3rd.
        val ana = player("Ana", "Prepper", "Antlers", choices = classicChoices(prepper = catastrophe("Overpopulation")))
        val scores = scoresOf("Ice Age", ana, player("Ben", "Bark", "Fear", "Blubber"))

        assertEquals(
            WorldsEndValue(catastrophe("Ice Age"), 1, Counted.TraitsOfColor(Red), -1),
            scores[0].breakdown.worldsEnd,
        )
        // Ana 2 + 3 - 1, Ben 2 + 1 + 4.
        assertEquals(listOf(4, 7), scores.map { it.score })
    }

    @Test
    fun aPlayerExemptedByDenialStillCountsForTheMostTraits() {
        // Ana has the most, 3, so Ben's 2 aren't.
        val ana = player("Ana", "Denial", "Antlers", "Fangs", choices = classicChoices(deniedThirdCatastrophe = true))
        val scores = scoresOf("Grey Goo", ana, player("Ben", "Bark", "Quick"))

        assertEquals(listOf(8, 4), scores.map { it.score })
    }

    @Test
    fun aPlayerExemptedByDenialStillCountsForTheFewestTraits() {
        // Ana has the fewest, 1, so Ben's 2 aren't.
        val ana = player("Ana", "Denial", choices = classicChoices(deniedThirdCatastrophe = true))
        val scores = scoresOf("Overpopulation", ana, player("Ben", "Bark", "Quick"))

        assertEquals(listOf(4, 4), scores.map { it.score })
    }

    @Test
    fun denialExemptsItsPlayerFromTheThirdCatastrophe() {
        val ana = player("Ana", "Denial", "Antlers", "Fangs", choices = classicChoices(deniedThirdCatastrophe = true))
        val scores = scoresOf("Ice Age", ana, player("Ben", "Quick"))

        assertEquals(
            WorldsEndValue(catastrophe("Ice Age"), 0, Counted.IgnoredByDenial, 0),
            scores[0].breakdown.worldsEnd,
        )
        assertEquals(listOf(8, 1), scores.map { it.score })
    }

    @Test
    fun denialUnderAiTakeoverKeepsTheColorlessTraits() {
        val ana =
            player(
                "Ana",
                "Denial",
                "Altruistic",
                "Mindful",
                genePoolSize = 6,
                choices = classicChoices(deniedThirdCatastrophe = true),
            )
        val score = scoresOf("AI Takeover", ana, filler).first()

        // Faces 4 + 0 + 0, Altruistic 6, Mindful 3 (Denial, Altruistic and itself).
        assertEquals(13, score.score)
    }

    @Test
    fun denialWithoutDenialInThePileIsIgnored() {
        val score =
            scoresOf(
                "Ice Age",
                player("Ana", "Antlers", choices = classicChoices(deniedThirdCatastrophe = true)),
                filler,
            ).first()

        assertEquals(2, score.score)
    }

    @Test
    fun denialOfTheThirdDoesNotExemptFromThePrepperChoice() {
        // Denial ignored Grey Goo, the 3rd catastrophe; Prepper ended on Ice Age, which Denial didn't ignore.
        val scores =
            scoresOf(
                "Grey Goo",
                player("Ana", "Denial", "Antlers", choices = classicChoices(deniedThirdCatastrophe = true)),
                player("Ben", "Prepper", choices = classicChoices(prepper = catastrophe("Ice Age"))),
                first = "Ice Age",
            )

        assertEquals(
            WorldsEndValue(catastrophe("Ice Age"), 1, Counted.TraitsOfColor(Red), -1),
            scores[0].breakdown.worldsEnd,
        )
    }

    @Test
    fun eachRuleDeclaresTheShapeOfItsChoice() {
        assertEquals(ChoiceShape.Catastrophe, card("Prepper").scoring?.asks)
        assertEquals(ChoiceShape.YesNo, card("Denial").scoring?.asks)
        assertEquals(ChoiceShape.Trait, catastrophe("Deus Ex Machina").scoring?.asks)
        assertNull(catastrophe("Ice Age").scoring?.asks)
    }
}
