package dev.nycocado.atlas.scoring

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
              "dominant": false, "subspecies": [], "icons": [], "image": "a.webp"}]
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
    fun theEndingWorldsEndScoresEmptyPiles() {
        // The Big One: −2 for each of the 4 colors missing from an empty pile.
        assertEquals(listOf(-8, -8), anaAndBruno.copy(catastrophes = ended).scores(library))
    }

    @Test
    fun fewerThanTwoPlayersScoreNothingYet() {
        assertEquals(listOf(0), justAna.copy(catastrophes = ended).scores(library))
    }

    @Test
    fun fewerThanThreeCatastrophesScoreNothingYet() {
        assertEquals(listOf(0, 0), anaAndBruno.copy(catastrophes = ended.take(2) + null).scores(library))
    }

    @Test
    fun anIdThatIsNotACatastropheScoresNothingYet() {
        val game = anaAndBruno.copy(catastrophes = ended.take(2) + "classic/traits/adorable")

        assertEquals(listOf(0, 0), game.scores(library))
    }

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
        assertEquals(listOf("Classic"), library.scoredSetNames)
    }
}
