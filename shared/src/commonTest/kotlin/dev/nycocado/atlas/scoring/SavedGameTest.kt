package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardLibrary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

// Card ids and texts from assets/doomlings/classic/cards.json; "Expansion" stands for a set not scored yet.
class SavedGameTest {
    private val library =
        CardLibrary.decode(
            """
            [{"id": "classic/catastrophes/ice-age", "type": "catastrophe", "set": "classic", "name": "Ice Age",
              "effects": [], "genePool": null, "image": "i.webp",
              "scoring": {"fn": "traitsOfColor", "color": "red", "each": -1}},
             {"id": "classic/catastrophes/grey-goo", "type": "catastrophe", "set": "classic", "name": "Grey Goo",
              "effects": [], "genePool": null, "image": "g.webp", "scoring": {"fn": "mostTraits", "points": -5}},
             {"id": "classic/catastrophes/the-big-one", "type": "catastrophe", "set": "classic",
              "name": "The Big One", "effects": [], "genePool": null, "image": "b.webp",
              "scoring": {"fn": "missingColors", "each": -2}},
             {"id": "expansion/catastrophes/other", "type": "catastrophe", "set": "expansion", "name": "Other",
              "effects": [], "genePool": null, "image": "o.webp"},
             {"id": "classic/gene-pools/blue", "type": "gene-pool", "set": "classic", "image": "blue.webp"},
             {"id": "expansion/gene-pools/red", "type": "gene-pool", "set": "expansion", "image": "red.webp"},
             {"id": "classic/traits/adorable", "type": "trait", "set": "classic", "name": "Adorable",
              "flavor": null, "effects": [], "genePool": null, "points": 4, "colors": ["purple"],
              "dominant": false, "subspecies": [], "icons": [], "image": "a.webp"},
             {"id": "expansion/traits/other", "type": "trait", "set": "expansion", "name": "Other",
              "flavor": null, "effects": [], "genePool": null, "points": 4, "colors": ["purple"],
              "dominant": false, "subspecies": [], "icons": [], "image": "t.webp"}]
            """,
            """[{"id": "classic", "name": "Classic", "year": null}, {"id": "expansion", "name": "Expansion", "year": 2024}]""",
        )

    private val blue = "classic/gene-pools/blue"
    private val pink = "classic/gene-pools/pink"
    private val justAna = SavedGame().withPlayer("Ana", blue)
    private val anaAndBruno = justAna.withPlayer("Bruno", pink)
    private val ended =
        listOf("classic/catastrophes/ice-age", "classic/catastrophes/grey-goo", "classic/catastrophes/the-big-one")

    @Test
    fun aGenePoolCardGoesToOnePlayer() {
        val (ana, bruno) = anaAndBruno.players.map { it.id }

        assertEquals(justAna, justAna.withPlayer("Carla", blue))
        assertEquals(anaAndBruno, anaAndBruno.editPlayer(bruno, "Bruno", blue))
        assertEquals(listOf("Carla", "Bruno"), anaAndBruno.editPlayer(ana, "Carla", blue).players.map { it.name })
    }

    @Test
    fun aGameHoldsAtMostSixPlayers() {
        val six = (1..6).fold(SavedGame()) { game, n -> game.withPlayer("P$n", "card-$n") }

        assertEquals(six, six.withPlayer("Seven", "card-7"))
    }

    @Test
    fun aRemovedPlayersIdIsNeverUsedAgain() {
        val (ana, bruno) = anaAndBruno.players.map { it.id }

        val withoutTheLast = anaAndBruno.removePlayer(bruno)
        assertEquals(listOf(ana), withoutTheLast.players.map { it.id })
        val carla =
            withoutTheLast
                .withPlayer("Carla", pink)
                .players
                .last()
                .id
        assertFalse(carla in listOf(ana, bruno))

        // Nor with every player gone and the game read back.
        val emptied = assertNotNull(SavedGame.decode(anaAndBruno.removePlayer(ana).removePlayer(bruno).encode()))
        val davi =
            emptied
                .withPlayer("Davi", blue)
                .players
                .single()
                .id
        assertFalse(davi in listOf(ana, bruno))
    }

    @Test
    fun anEditReachesItsPlayerAfterARemoval() {
        val three = anaAndBruno.withPlayer("Carla", "classic/gene-pools/green")
        val (ana, bruno, carla) = three.players.map { it.id }
        val withoutAna = three.removePlayer(ana)

        val edited = withoutAna.editPlayer(bruno, "Bia", blue)

        assertEquals(listOf(bruno, carla), edited.players.map { it.id })
        assertEquals(listOf("Bia", "Carla"), edited.players.map { it.name })
        assertEquals(withoutAna, withoutAna.editPlayer(ana, "Ana", blue))
        assertEquals(withoutAna, withoutAna.removePlayer(ana))
    }

    private val cards = listOf("blue", "black", "rainbow", "pink", "green", "orange").map { "classic/gene-pools/$it" }

    private fun seated(vararg names: String) =
        names.zip(cards).fold(SavedGame()) { game, (name, card) -> game.withPlayer(name, card) }

    private fun SavedGame.moved(
        name: String,
        seat: Int,
    ) = movePlayer(players.single { it.name == name }.id, seat)

    private val SavedGame.names get() = players.map { it.name }

    // Whoever sits to each one's left, wherever the list starts.
    private fun <T> List<T>.around() = zip(drop(1) + take(1)).toSet()

    // The approved mockup of #400: Bruno was entered last, and sits to Ana's left.
    @Test
    fun aPlayerTakesTheSeatAndWhoeverIsOnTheWayMovesOver() {
        val game = seated("Ana", "Bartolomeu", "Duda", "Christopher", "Bruno")

        assertEquals(listOf("Ana", "Bruno", "Bartolomeu", "Duda", "Christopher"), game.moved("Bruno", 1).names)
        assertEquals(listOf("Ana", "Duda", "Christopher", "Bartolomeu", "Bruno"), game.moved("Bartolomeu", 3).names)
    }

    @Test
    fun aPlayerWhoTakesTheSeatOfANeighborSwapsWithThem() {
        val game = seated("Ana", "Bruno", "Carla", "Davi")

        assertEquals(listOf("Ana", "Carla", "Bruno", "Davi"), game.moved("Bruno", 2).names)
        // The first and the last are neighbors too. Only shifting the rest over would leave everyone beside the same people.
        assertEquals(listOf("Davi", "Bruno", "Carla", "Ana"), game.moved("Davi", 0).names)
        assertEquals(listOf("Davi", "Bruno", "Carla", "Ana"), game.moved("Ana", 3).names)
    }

    @Test
    fun aMoveKeepsEveryonesDataAndTheOrderOfTheOthersAroundTheTable() {
        val all = arrayOf("Ana", "Bruno", "Carla", "Davi", "Eva", "Fernanda")
        (3..6).forEach { count ->
            val game = seated(*all.take(count).toTypedArray())
            (0 until count).forEach { from ->
                (0 until count).filter { it != from }.forEach { to ->
                    val mover = game.players[from]
                    val moved = game.movePlayer(mover.id, to)

                    val move = "$count players, from $from to $to"
                    assertEquals(mover, moved.players[to], move)
                    assertEquals(game.players.toSet(), moved.players.toSet(), move)
                    assertEquals((game.players - mover).around(), (moved.players - mover).around(), move)
                    assertTrue(game.players.around() != moved.players.around(), move)
                }
            }
        }
    }

    @Test
    fun aPlayerMovedToTheLastSeatAndBackLeavesTheTableAsItWas() {
        val game = seated("Ana", "Bruno", "Carla", "Davi")

        assertEquals(game, game.moved("Ana", 3).moved("Ana", 0))
        assertEquals(game, game.moved("Bruno", 3).moved("Bruno", 1))
    }

    @Test
    fun aMoveThatIsNoMoveLeavesTheGameAsItIs() {
        val three = seated("Ana", "Bruno", "Carla")

        assertEquals(three, three.moved("Bruno", 1))
        assertEquals(three, three.moved("Bruno", 3))
        assertEquals(three, three.moved("Bruno", -1))
        assertEquals(three, three.movePlayer(99, 0))
        // Two players are always beside each other.
        assertEquals(anaAndBruno, anaAndBruno.moved("Ana", 1))
    }

    @Test
    fun pickingTheCardOfAnotherSlotSwapsTheTwo() {
        val game = SavedGame(catastrophes = ended)

        assertEquals(listOf(ended[2], ended[1], ended[0]), game.pickCatastrophe(2, ended[0]).catastrophes)
        assertEquals(game, game.pickCatastrophe(1, ended[1]))
    }

    @Test
    fun pickingTheCardOfAnotherSlotForAnEmptyOneMovesIt() {
        val game = SavedGame().pickCatastrophe(0, ended[0]).pickCatastrophe(1, ended[1])

        assertEquals(listOf(null, ended[1], ended[0]), game.pickCatastrophe(2, ended[0]).catastrophes)
    }

    private val adorable = "classic/traits/adorable"

    @Test
    fun aCardGoesInOnePlaceAndLeavesItAlone() {
        val placed = anaAndBruno.addToPile(1, adorable, library)

        assertEquals(listOf(emptyList(), listOf(adorable)), placed.players.map { it.pile })
        assertEquals(placed, placed.addToPile(1, adorable, library))
        assertEquals(placed, placed.addToPile(0, adorable, library))
        assertEquals(placed, placed.removeFromPile(0, adorable))
        assertEquals(anaAndBruno, placed.removeFromPile(1, adorable))
        assertEquals(anaAndBruno, anaAndBruno.addToHand(0, adorable, library).removeFromHand(0, adorable))
    }

    @Test
    fun anAnswerLeavesThePileWithItsCard() {
        val answered = anaAndBruno.addToPile(0, "sentience", library).choose(0, "sentience", purple, library)
        assertEquals(mapOf("sentience" to purple), answered.players[0].choices)

        assertEquals(anaAndBruno, answered.removeFromPile(0, "sentience"))
        assertEquals(anaAndBruno.addToPile(0, "sentience", library), answered.choose(0, "sentience", null, library))
    }

    private val purple = Choice.Color(CardColor.Purple)

    @Test
    fun aGenePoolSizeIsOneToEight() {
        val sized = anaAndBruno.withGenePoolSize(0, 8)

        assertEquals(listOf(8, null), sized.players.map { it.genePoolSize })
        assertEquals(sized, sized.withGenePoolSize(0, 9))
        assertEquals(sized, sized.withGenePoolSize(0, 0))
    }

    @Test
    fun aChangeToAPlayerWhoIsNotThereLeavesTheGameAsItIs() {
        val placed = anaAndBruno.addToPile(1, adorable, library)

        assertEquals(placed, placed.addToPile(9, "other", library))
        assertEquals(placed, placed.addToHand(9, "other", library))
        assertEquals(placed, placed.removeFromPile(9, adorable))
        assertEquals(placed, placed.choose(9, adorable, purple, library))
        assertEquals(placed, placed.withGenePoolSize(9, 3))
        assertEquals(placed, placed.withManualAdjustment(9, 3))
    }

    @Test
    fun aPlayerEditedOrMovedKeepsWhatWasEnteredForThem() {
        val entered =
            anaAndBruno
                .withPlayer("Carla", "green")
                .addToPile(1, adorable, library)
                .withManualAdjustment(1, 3)

        val edited = entered.editPlayer(1, "Bia", pink).movePlayer(1, 0)

        assertEquals(entered.players[1].copy(name = "Bia"), edited.players[0])
    }

    @Test
    fun aSavedGameReadsBack() {
        val game = anaAndBruno.copy(catastrophes = ended, step = GameStep.Result)

        assertEquals(game, SavedGame.decode(game.encode()))
    }

    @Test
    fun aGameKeepsWhenItStarted() {
        val started = Instant.parse("2026-11-29T14:32:00Z")
        val game = anaAndBruno.copy(startedAt = started)

        assertEquals(started, SavedGame.decode(game.encode())?.startedAt)
    }

    @Test
    fun aFileFromBeforeTheStartTimeTheIdsAndTheStepReadsBack() {
        val game =
            assertNotNull(
                SavedGame.decode(
                    """{"players": [{"name": "Ana", "genePool": "$blue"}, {"name": "Bruno", "genePool": "$pink"}]}""",
                ),
            )

        assertEquals(listOf("Ana" to blue, "Bruno" to pink), game.players.map { it.name to it.genePool })
        assertEquals(GameStep.Match, game.step)
        assertNull(game.startedAt)
        val withCarla = game.withPlayer("Carla", "classic/gene-pools/green")
        assertEquals(
            3,
            withCarla.players
                .map { it.id }
                .toSet()
                .size,
        )
    }

    // As v0.5.0 wrote it, left on the Piles step, which had nothing to enter yet.
    @Test
    fun aFileFromBeforeThePilesReadsBack() {
        val game =
            assertNotNull(
                SavedGame.decode(
                    """{"players":[{"id":0,"name":"Ana","genePool":"$blue"},""" +
                        """{"id":2,"name":"Bruno","genePool":"$pink"}],""" +
                        """"catastrophes":["${ended[0]}",null,"${ended[2]}"],"startedAt":"2026-11-29T14:32:00Z",""" +
                        """"step":"Piles","nextPlayerId":3}""",
                ),
            )

        assertEquals(listOf(ended[0], null, ended[2]), game.catastrophes)
        assertEquals(GameStep.Piles, game.step)
        assertEquals(listOf(SavedPlayer(0, "Ana", blue), SavedPlayer(2, "Bruno", pink)), game.players)
        val ana = game.players[0]
        assertTrue(ana.pile.isEmpty() && ana.hand.isEmpty() && ana.choices.isEmpty())
        assertNull(ana.genePoolSize)
        assertEquals(0, ana.manualAdjustment)
        assertEquals(game, SavedGame.decode(game.encode()))
    }

    // What a change to these names would break: the games players have in progress.
    @Test
    fun theShapeOfAnAnswerIsWrittenByItsName() {
        val answers =
            mapOf(
                """{"shape":"color","color":"red"}""" to Choice.Color(CardColor.Red),
                """{"shape":"colorChange","from":"red","to":"blue"}""" to
                    Choice.ColorChange(CardColor.Red, CardColor.Blue),
                """{"shape":"catastrophe","id":"x"}""" to SavedChoice.OfCatastrophe("x"),
                """{"shape":"trait","id":"x"}""" to SavedChoice.OfTrait("x"),
                """{"shape":"yesNo","yes":true}""" to Choice.YesNo(true),
                """{"shape":"count","count":3}""" to Choice.Count(3),
            )

        answers.forEach { (json, choice) ->
            val file = """{"players":[{"id":0,"name":"A","genePool":"x","choices":{"card":$json}}],"nextPlayerId":1}"""

            assertEquals(
                choice,
                SavedGame
                    .decode(file)
                    ?.players
                    ?.single()
                    ?.choices
                    ?.get("card"),
                json,
            )
        }
    }

    @Test
    fun aFileWithACardInTwoPlacesOrASizeNoGenePoolHasIsNoGame() {
        fun file(
            ana: String,
            bruno: String = "",
        ) = """{"players": [{"id": 0, "name": "A", "genePool": "x"$ana}, {"id": 1, "name": "B", "genePool": "y"$bruno}],
            "nextPlayerId": 2}"""

        assertNotNull(SavedGame.decode(file(""", "pile": ["a"], "genePoolSize": 8""", """, "hand": ["b"]""")))
        assertNull(SavedGame.decode(file(""", "pile": ["a", "a"]""")))
        assertNull(SavedGame.decode(file(""", "pile": ["a"]""", """, "hand": ["a"]""")))
        val drawn = """, "choices": {"deus": {"shape": "trait", "id": "a"}}"""
        assertNull(SavedGame.decode(file(""", "pile": ["a"]""", drawn)))
        assertNull(SavedGame.decode(file(""", "genePoolSize": 9""")))
        assertNull(
            SavedGame.decode(
                file(""", "choices": {"faith": {"shape": "colorChange", "from": "red", "to": "red"}}"""),
            ),
        )
    }

    @Test
    fun aChangeToASlotThatIsNotThereLeavesTheGameAsItIs() {
        assertEquals(justAna, justAna.pickCatastrophe(3, ended[1]))
        assertEquals(justAna, justAna.pickCatastrophe(-1, ended[1]))
    }

    @Test
    fun aGameIsUntouchedUntilItHasAPlayerOrACatastrophe() {
        assertTrue(SavedGame(startedAt = Instant.parse("2026-11-29T14:32:00Z")).untouched)
        assertFalse(justAna.untouched)
        assertFalse(SavedGame().pickCatastrophe(2, ended[2]).untouched)
    }

    @Test
    fun aFileThatBreaksTheGamesRulesIsNoGame() {
        assertNull(SavedGame.decode("""{"players": [], "catastrophes": ["a", "b"]}"""))
        assertNull(
            SavedGame.decode(
                """{"players": [{"name": "A", "genePool": "x"}, {"name": "B", "genePool": "x"}]}""",
            ),
        )
        assertNull(SavedGame.decode("not json"))
        assertNull(SavedGame.decode("""{"players": 3}"""))
        assertNull(SavedGame.decode("""{"players": [3]}"""))
    }

    @Test
    fun aFileWhosePlayersCantBeToldApartIsNoGame() {
        fun file(
            secondId: String,
            next: String,
        ) = """{"players": [{"id": 0, "name": "A", "genePool": "x"}, {$secondId"name": "B", "genePool": "y"}]$next}"""

        assertNotNull(SavedGame.decode(file("\"id\": 1, ", ", \"nextPlayerId\": 2")))
        assertNull(SavedGame.decode(file("\"id\": 0, ", ", \"nextPlayerId\": 2")))
        assertNull(SavedGame.decode(file("", ", \"nextPlayerId\": 2")))
        // The next player would get the id of one already there.
        assertNull(SavedGame.decode(file("\"id\": 1, ", ", \"nextPlayerId\": 1")))
        assertNull(SavedGame.decode(file("\"id\": 1, ", "")))
    }

    @Test
    fun aGameIsPlayedWithTheCardsOfTheScoredSets() {
        assertEquals(listOf("classic/gene-pools/blue"), library.scoredGenePools.map { it.id })
        assertEquals(ended.toSet(), library.scoredCatastrophes.map { it.id }.toSet())
        assertEquals(listOf(adorable), library.scoredTraits.map { it.id })
        assertEquals(listOf("Classic"), library.scoredSetNames)
    }
}
