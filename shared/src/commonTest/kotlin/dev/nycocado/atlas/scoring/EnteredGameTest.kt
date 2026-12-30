package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor.Blue
import dev.nycocado.atlas.card.CardColor.Green
import dev.nycocado.atlas.card.CardColor.Red
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.Trait
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val traits: Map<String, Trait> = dropOfLifeCards + worldsEndTraits

private fun trait(name: String) = traits.getValue(name)

private fun catastrophe(name: String) = classicCatastrophes.getValue(name)

private const val SENTIENCE = "classic/traits/sentience"
private const val VIRAL = "classic/traits/viral"
private const val FAITH = "classic/traits/faith"
private const val PREPPER = "classic/traits/prepper"
private const val DENIAL = "classic/traits/denial"
private const val DEUS = "classic/catastrophes/deus-ex-machina"

// The cards of DropOfLifeTest and WorldsEndTest, which their data tests pin to the card data. Ana is player 0, Ben 1.
class EnteredGameTest {
    private val library =
        CardLibrary.of(
            traits.values + blackAndBlue + classicCatastrophes.values +
                GenePool("classic/gene-pools/blue", "classic", "b.webp"),
        )

    private val twoPlayers = SavedGame().withPlayer("Ana", "classic/gene-pools/blue").withPlayer("Ben", "gone")

    private fun SavedGame.endingOn(vararg names: String) = copy(catastrophes = names.map { catastrophe(it).id })

    private val game = twoPlayers.endingOn("Mega Tsunami", "Pulse Event", "Ice Age")

    private fun SavedGame.pile(
        player: Int,
        vararg names: String,
    ) = names.fold(this) { game, name -> game.addToPile(player, trait(name).id, library) }

    private fun SavedGame.hand(
        player: Int,
        vararg names: String,
    ) = names.fold(this) { game, name -> game.addToHand(player, trait(name).id, library) }

    private fun SavedGame.answer(
        player: Int,
        card: String,
        choice: SavedChoice?,
    ) = choose(player, card, choice, library)

    private fun SavedGame.player(player: Int) = entered(library).players.single { it.saved.id == player }

    private fun SavedGame.asking(player: Int) = player(player).questions.map { it.card.id }

    private fun SavedGame.missing(player: Int) = player(player).questions.filter { it.missing }.map { it.card.id }

    private fun SavedGame.scores() = entered(library).finished?.score()?.map { it.score }

    @Test
    fun aCompleteGameBecomesTheScoringGame() {
        val saved =
            game
                .pile(0, "Sentience", "Brave", "Altruistic")
                .hand(0, "Tiny", "Bark")
                .answer(0, SENTIENCE, Choice.Color(Red))
                .withGenePoolSize(0, 6)
                .withManualAdjustment(0, -2)
                .pile(1, "Antlers")

        val finished = saved.entered(library).finished

        assertEquals(
            FinishedGame(
                listOf(
                    Player(
                        "Ana",
                        listOf(trait("Sentience"), trait("Brave"), trait("Altruistic")),
                        listOf(trait("Tiny"), trait("Bark")),
                        6,
                        -2,
                        classicChoices(sentience = Red),
                    ),
                    Player("Ben", listOf(trait("Antlers")), emptyList(), null, 0),
                ),
                listOf(catastrophe("Mega Tsunami"), catastrophe("Pulse Event"), catastrophe("Ice Age")),
            ),
            finished,
        )
        // Ana: Ice Age -2, faces 2 + 1, Sentience 2, Brave 2 for Tiny, Altruistic 6, adjustment -2. Ben: 3 - 1.
        assertEquals(listOf(9, 2), saved.scores())
    }

    @Test
    fun anIncompleteGameHasNoScoringGame() {
        val onePlayer = SavedGame().withPlayer("Ana", "a").copy(catastrophes = game.catastrophes)

        assertNull(onePlayer.entered(library).finished)
        assertNull(game.copy(catastrophes = game.catastrophes.take(2) + null).entered(library).finished)
        // The data no longer has it, or it is no catastrophe.
        assertNull(game.pickCatastrophe(2, "classic/catastrophes/gone").entered(library).finished)
        assertNull(game.pickCatastrophe(2, trait("Adorable").id).entered(library).finished)
        assertNull(game.entered(CardLibrary.loading).finished)
    }

    @Test
    fun theScreensGetTheCardsOfAGameStillIncomplete() {
        val entered = SavedGame().withPlayer("Ana", "classic/gene-pools/blue").pile(0, "Adorable").entered(library)

        assertEquals(
            "classic/gene-pools/blue",
            entered.players
                .single()
                .genePool
                ?.id,
        )
        assertEquals(
            listOf(trait("Adorable")),
            entered.players
                .single()
                .player.pile,
        )
        assertEquals(listOf(null, null, null), entered.catastrophes)
        assertNull(game.player(1).genePool)
    }

    @Test
    fun aCardTheDataNoLongerHasCountsAsNotThere() {
        val ana = game.players[0].copy(pile = listOf("classic/traits/gone", trait("Adorable").id))
        val saved = game.copy(players = listOf(ana, game.players[1]))

        assertEquals(listOf(trait("Adorable")), saved.player(0).player.pile)
        assertEquals(listOf(4, 0), saved.scores())
    }

    @Test
    fun aCardOfASetNotScoredYetCountsAsNotThere() {
        val saved = game.addToPile(0, blackAndBlue.id, library)

        assertEquals(emptyList(), saved.player(0).player.pile)
    }

    @Test
    fun theHandIsAskedOfAPlayerWithATraitThatReadsIt() {
        listOf("Brave", "Camouflage", "Saudade").forEach {
            val saved = game.pile(0, it)

            assertEquals(mapOf(PlayerInput.Hand to listOf(trait(it))), saved.player(0).needs, it)
            // An empty one is an answer.
            assertFalse(saved.player(0).somethingMissing, it)
            assertEquals(emptyMap(), saved.player(1).needs, it)
        }
        assertEquals(emptyMap(), game.pile(0, "Antlers").player(0).needs)
        assertEquals(
            listOf(trait("Brave"), trait("Saudade")),
            game.pile(0, "Brave", "Antlers", "Saudade").player(0).needs[PlayerInput.Hand],
        )
    }

    @Test
    fun theGenePoolSizeIsMissingUntilGivenToATraitThatReadsIt() {
        listOf("Altruistic", "Random Fertilization").forEach {
            val saved = game.pile(0, it)
            val ana = saved.player(0)

            assertEquals(mapOf(PlayerInput.GenePoolSize to listOf(trait(it))), ana.needs, it)
            assertTrue(ana.genePoolSizeMissing && ana.somethingMissing, it)
            assertFalse(saved.withGenePoolSize(0, 1).player(0).somethingMissing, it)
            assertFalse(saved.player(1).somethingMissing, it)
        }
        assertFalse(game.pile(0, "Antlers").player(0).genePoolSizeMissing)
    }

    @Test
    fun aCardAsksOnlyThePlayerWithItInTheirPile() {
        val shapes =
            mapOf(
                "Sentience" to ChoiceShape.Color,
                "Viral" to ChoiceShape.Color,
                "Faith" to ChoiceShape.ColorChange,
                "Prepper" to ChoiceShape.Catastrophe,
                "Denial" to ChoiceShape.YesNo,
            )

        shapes.forEach { (name, shape) ->
            val saved = game.pile(0, name)

            assertEquals(listOf(Question(trait(name), shape, null)), saved.player(0).questions)
            assertEquals(emptyList(), saved.asking(1))
        }
    }

    @Test
    fun aColorAndACatastropheAreMissingUntilChosenAndNoChangeAndNoAreAnswers() {
        val saved = game.pile(0, "Sentience", "Faith", "Prepper").pile(1, "Viral", "Denial")

        assertEquals(listOf(SENTIENCE, PREPPER), saved.missing(0))
        assertEquals(listOf(VIRAL), saved.missing(1))

        val answered =
            saved
                .answer(0, SENTIENCE, Choice.Color(Blue))
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(catastrophe("Pulse Event").id))
                .answer(1, VIRAL, Choice.Color(Red))

        assertFalse(answered.player(0).somethingMissing)
        assertFalse(answered.player(1).somethingMissing)
        assertEquals(listOf(SENTIENCE), answered.answer(0, SENTIENCE, null).missing(0))
    }

    @Test
    fun anAnswerCountsForItsCard() {
        val saved =
            game
                .pile(0, "Faith", "Antlers", "Denial")
                .answer(0, FAITH, Choice.ColorChange(Red, Green))
                .answer(0, DENIAL, Choice.YesNo(true))

        assertEquals(
            classicChoices(faith = Choice.ColorChange(Red, Green), deniedThirdCatastrophe = true),
            saved
                .player(0)
                .player.choices,
        )
    }

    @Test
    fun deusExMachinaAsksEveryPlayerForTheirDrawOnceItEndsTheGame() {
        val deusEnds = twoPlayers.endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")

        assertEquals(listOf(DEUS), deusEnds.missing(0))
        assertEquals(listOf(DEUS), deusEnds.missing(1))
        assertEquals(emptyList(), twoPlayers.endingOn("Deus Ex Machina", "Pulse Event", "Ice Age").asking(0))

        // Tiny is worth 17, and gives at most 5.
        val drawn = deusEnds.answer(1, DEUS, SavedChoice.OfTrait(trait("Tiny").id))
        assertEquals(listOf(DEUS), drawn.missing(0))
        assertEquals(emptyList(), drawn.missing(1))
        assertEquals(listOf(0, 5), drawn.scores())
    }

    @Test
    fun aPlayerWhoseDenialIgnoredDeusExMachinaDrawsNothing() {
        val saved = twoPlayers.endingOn("Ice Age", "Pulse Event", "Deus Ex Machina").pile(0, "Denial")

        assertEquals(listOf(DENIAL, DEUS), saved.asking(0))
        val denied = saved.answer(0, DENIAL, Choice.YesNo(true))
        assertEquals(listOf(DENIAL), denied.asking(0))
        assertEquals(listOf(DEUS), denied.asking(1))
    }

    @Test
    fun thePrepperChoiceChangesWhatEveryPlayerIsAsked() {
        // Deus Ex Machina came first, and Denial ignored Ice Age, the 3rd.
        val saved =
            twoPlayers
                .endingOn("Deus Ex Machina", "Pulse Event", "Ice Age")
                .pile(0, "Prepper")
                .pile(1, "Denial")
                .answer(1, DENIAL, Choice.YesNo(true))
        assertEquals(listOf(PREPPER), saved.asking(0))
        assertEquals(listOf(DENIAL), saved.asking(1))

        val onDeus = saved.answer(0, PREPPER, SavedChoice.OfCatastrophe(DEUS))
        assertEquals(listOf(PREPPER, DEUS), onDeus.asking(0))
        assertEquals(listOf(DENIAL, DEUS), onDeus.asking(1))

        // And away from it, with Deus Ex Machina the 3rd.
        val away =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")
                .pile(0, "Prepper")
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(catastrophe("Ice Age").id))
        assertEquals(emptyList(), away.asking(1))
    }

    @Test
    fun aPrepperChoiceAsksBeforeTheThirdCatastropheIsPicked() {
        val saved =
            twoPlayers
                .pickCatastrophe(0, DEUS)
                .pile(0, "Prepper")
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(DEUS))

        assertEquals(listOf(DEUS), saved.asking(1))
        assertEquals(emptyList(), saved.answer(0, PREPPER, null).asking(1))
    }

    @Test
    fun aPrepperChoiceFollowsItsCatastropheAndIsMissingOnceItLeavesTheGame() {
        val iceAge = catastrophe("Ice Age").id
        val saved =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Mega Tsunami")
                .pile(0, "Prepper", "Antlers")
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(iceAge))
        // Faces 2 + 3, Ice Age -1 for Antlers.
        assertEquals(listOf(4, 0), saved.scores())

        val moved = saved.pickCatastrophe(1, iceAge)
        assertEquals(emptyList(), moved.missing(0))
        assertEquals(listOf(4, 0), moved.scores())

        // Mega Tsunami, the 3rd, only discards.
        val gone = saved.pickCatastrophe(0, catastrophe("Solar Flare").id)
        assertEquals(listOf(PREPPER), gone.missing(0))
        assertEquals(listOf(5, 0), gone.scores())
    }

    @Test
    fun anAnswerItsQuestionCantTakeIsNoAnswer() {
        val saved =
            game
                .pile(0, "Sentience", "Prepper")
                .answer(0, SENTIENCE, Choice.YesNo(true))
                .answer(0, PREPPER, Choice.Color(Red))
        assertEquals(listOf(SENTIENCE, PREPPER), saved.missing(0))

        val drawn =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")
                .answer(0, DEUS, SavedChoice.OfTrait("classic/traits/gone"))
        assertEquals(listOf(DEUS), drawn.missing(0))
        assertEquals(listOf(0, 0), drawn.scores())
    }

    @Test
    fun aCardInAPlaceTheGameAsksAboutIsTaken() {
        val saved =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")
                .pile(0, "Brave")
                .hand(0, "Bark")
                .answer(1, DEUS, SavedChoice.OfTrait(trait("Tiny").id))

        assertEquals(
            setOf("Brave", "Bark", "Tiny").map { trait(it).id }.toSet(),
            saved.entered(library).takenCards.keys,
        )
        listOf("Brave", "Bark", "Tiny").forEach {
            assertEquals(saved, saved.pile(1, it), it)
            assertEquals(saved, saved.hand(0, it), it)
            assertEquals(saved, saved.answer(0, DEUS, SavedChoice.OfTrait(trait(it).id)), it)
            // Nor while the cards load, before the game can tell what it asks for.
            assertEquals(saved, saved.addToPile(1, trait(it).id, CardLibrary.loading), it)
        }
    }

    @Test
    fun aHandNoLongerAskedForGivesItsCardsUpToAnotherPlace() {
        val saved =
            game
                .pile(0, "Brave")
                .hand(0, "Bark", "Tiny")
                .removeFromPile(0, trait("Brave").id)
        assertEquals(emptyMap(), saved.entered(library).takenCards)
        assertEquals(listOf("Bark", "Tiny"), saved.pile(0, "Brave").names { hand })

        val moved = saved.pile(1, "Bark").pile(0, "Brave")

        assertEquals(
            listOf("Bark"),
            moved
                .player(1)
                .player.pile
                .map { it.name },
        )
        assertEquals(listOf("Tiny"), moved.names { hand })
    }

    @Test
    fun aDrawNoLongerAskedForGivesItsCardUpToAnotherPlace() {
        val saved =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")
                .answer(0, DEUS, SavedChoice.OfTrait(trait("Tiny").id))
                .pickCatastrophe(2, catastrophe("Grey Goo").id)
        assertEquals(emptyMap(), saved.entered(library).takenCards)
        assertEquals(emptyList(), saved.pickCatastrophe(2, DEUS).missing(0))

        val moved = saved.pile(1, "Tiny").pickCatastrophe(2, DEUS)

        assertEquals(listOf(DEUS), moved.missing(0))
        assertEquals(
            listOf("Tiny"),
            moved
                .player(1)
                .player.pile
                .map { it.name },
        )
    }

    @Test
    fun aiTakeoverAsksNothingForTheCardsWhoseRuleItIgnores() {
        val taken = twoPlayers.endingOn("Ice Age", "Pulse Event", "AI Takeover")
        val saved = taken.pile(0, "Altruistic", "Saudade")

        assertEquals(emptyMap(), saved.player(0).needs)
        assertFalse(saved.player(0).somethingMissing)
        // Each is worth 2.
        assertEquals(listOf(4, 0), saved.scores())

        // Cards with a color keep their rule, and ask on their own.
        assertEquals(
            mapOf(
                PlayerInput.GenePoolSize to listOf(trait("Random Fertilization")),
                PlayerInput.Hand to listOf(trait("Brave")),
            ),
            saved.pile(0, "Random Fertilization", "Brave").player(0).needs,
        )
        // As one ended by another catastrophe does.
        assertEquals(
            setOf(PlayerInput.GenePoolSize, PlayerInput.Hand),
            saved
                .pickCatastrophe(2, catastrophe("Grey Goo").id)
                .player(0)
                .needs.keys,
        )
    }

    @Test
    fun aPlayerWhoseDenialIgnoredAiTakeoverIsAskedForTheirCards() {
        val saved =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "AI Takeover")
                .pile(0, "Denial", "Altruistic")
                .pile(1, "Saudade")
        assertEquals(emptyMap(), saved.player(0).needs)

        val denied = saved.answer(0, DENIAL, Choice.YesNo(true))

        assertTrue(denied.player(0).genePoolSizeMissing)
        assertEquals(emptyMap(), denied.player(1).needs)
    }

    // Prepper is colorless too, and its choice is what makes AI Takeover end the game or not.
    @Test
    fun aiTakeoverStillAsksForPreppersChoice() {
        val ai = catastrophe("AI Takeover").id
        val asked = twoPlayers.endingOn("Ice Age", "AI Takeover", "Grey Goo").pile(0, "Prepper", "Altruistic")
        assertEquals(listOf(PREPPER), asked.missing(0))
        assertTrue(asked.player(0).genePoolSizeMissing)

        val chosen = asked.answer(0, PREPPER, SavedChoice.OfCatastrophe(ai))
        assertEquals(
            listOf(
                Question(trait("Prepper"), ChoiceShape.Catastrophe, Choice.OfCatastrophe(catastrophe("AI Takeover"))),
            ),
            chosen.player(0).questions,
        )
        assertFalse(chosen.player(0).somethingMissing)

        // The 3rd, it ends the game before Prepper chooses, and the choice is missing.
        val third = twoPlayers.endingOn("Ice Age", "Grey Goo", "AI Takeover").pile(0, "Prepper", "Altruistic")
        assertEquals(listOf(PREPPER), third.missing(0))
        assertFalse(third.player(0).genePoolSizeMissing)
        assertTrue(
            third
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(catastrophe("Ice Age").id))
                .player(0)
                .genePoolSizeMissing,
        )
    }

    // A hand can stop being asked for and be asked for again: its cards that went elsewhere meanwhile don't come back.
    @Test
    fun aCardIsInOnePlaceOnceItsHandIsAskedForAgain() {
        val saudade = trait("Saudade").id
        val leaves =
            game.pile(0, "Saudade").hand(0, "Bark", "Tiny") to
                { game: SavedGame -> game.removeFromPile(0, saudade).pile(1, "Bark").pile(0, "Saudade") }
        val grey = catastrophe("Grey Goo").id
        val ends =
            twoPlayers.endingOn("Ice Age", "Pulse Event", "Grey Goo").pile(0, "Saudade").hand(0, "Bark", "Tiny") to
                { game: SavedGame ->
                    game.pickCatastrophe(2, catastrophe("AI Takeover").id).pile(1, "Bark").pickCatastrophe(2, grey)
                }

        listOf(leaves, ends).forEach { (asked, awayAndBack) ->
            assertEquals(asked, asked.pile(1, "Bark"))

            val again = awayAndBack(asked)

            assertEquals(listOf("Tiny"), again.names { hand })
            assertEquals(
                listOf(trait("Bark")),
                again
                    .player(1)
                    .player.pile,
            )
            assertEquals(
                listOf(saudade, trait("Bark").id, trait("Tiny").id).toSet(),
                again.entered(library).takenCards.keys,
            )
            assertEquals(again, again.hand(0, "Bark"))
        }
    }

    private fun SavedGame.names(place: Player.() -> List<Trait>) = player(0).player.place().map { it.name }

    @Test
    fun aRemovedPlayerFreesTheirCards() {
        val saved =
            twoPlayers
                .endingOn("Deus Ex Machina", "Pulse Event", "Ice Age")
                .pile(0, "Prepper", "Brave")
                .hand(0, "Bark")
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(DEUS))
                .answer(0, DEUS, SavedChoice.OfTrait(trait("Tiny").id))
                .removePlayer(0)

        assertEquals(emptyMap(), saved.entered(library).takenCards)
        assertEquals(emptyList(), saved.asking(1))
        assertEquals(
            listOf("Prepper", "Bark", "Tiny"),
            saved
                .pile(1, "Prepper", "Bark", "Tiny")
                .player(1)
                .player.pile
                .map { it.name },
        )
    }

    @Test
    fun eachTakenCardSaysWhereItIs() {
        val saved =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")
                .put(0, TraitSpot.Pile, "Brave")
                .put(0, TraitSpot.Hand, "Bark")
                .put(1, TraitSpot.Drawn(DEUS), "Tiny")

        assertEquals(
            mapOf(
                trait("Brave").id to TraitPlace(0, TraitSpot.Pile),
                trait("Bark").id to TraitPlace(0, TraitSpot.Hand),
                trait("Tiny").id to TraitPlace(1, TraitSpot.Drawn(DEUS)),
            ),
            saved.entered(library).takenCards,
        )

        val emptied =
            saved
                .entered(library)
                .takenCards.entries
                .fold(saved) { game, (card, place) -> game.takeTrait(place, card) }

        assertEquals(twoPlayers.endingOn("Ice Age", "Pulse Event", "Deus Ex Machina"), emptied)
    }

    private fun SavedGame.put(
        player: Int,
        spot: TraitSpot,
        name: String,
    ) = putTrait(TraitPlace(player, spot), trait(name).id, library)

    @Test
    fun whatTheScoreCountsWhileAnAnswerIsMissing() {
        // Faces only: Sentience and Viral 2 each, Altruistic and the draw 0. Prepper ends on the 3rd, which draws.
        val saved =
            twoPlayers
                .endingOn("Ice Age", "Pulse Event", "Deus Ex Machina")
                .pile(0, "Sentience", "Altruistic", "Prepper")
                .pile(1, "Viral", "Antlers")

        assertEquals(listOf(SENTIENCE, PREPPER, DEUS), saved.missing(0))
        assertTrue(saved.player(0).genePoolSizeMissing)
        assertEquals(listOf(4, 5), saved.scores())
    }

    @Test
    fun theWholeGameReadsBackFromItsFile() {
        val saved =
            twoPlayers
                .endingOn("Deus Ex Machina", "Pulse Event", "Ice Age")
                .pile(0, "Sentience", "Prepper", "Faith", "Brave")
                .hand(0, "Bark")
                .pile(1, "Viral", "Denial")
                .answer(0, SENTIENCE, Choice.Color(Blue))
                .answer(0, FAITH, Choice.ColorChange(Red, Green))
                .answer(0, PREPPER, SavedChoice.OfCatastrophe(DEUS))
                .answer(0, DEUS, SavedChoice.OfTrait(trait("Tiny").id))
                .answer(1, VIRAL, Choice.Color(Green))
                .answer(1, DENIAL, Choice.YesNo(true))
                .withGenePoolSize(0, 7)
                .withManualAdjustment(1, -3)

        val read = assertNotNull(SavedGame.decode(saved.encode()))

        assertEquals(saved, read)
        assertEquals(saved.entered(library), read.entered(library))
        assertEquals(classicChoices(viral = Green, deniedThirdCatastrophe = true), read.player(1).player.choices)
    }
}
