package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLibrary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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

    private val ana = SavedPlayer("Ana", "classic/gene-pools/blue")
    private val bruno = SavedPlayer("Bruno", "classic/gene-pools/pink")
    private val ended =
        listOf("classic/catastrophes/ice-age", "classic/catastrophes/grey-goo", "classic/catastrophes/the-big-one")

    @Test
    fun theEndingWorldsEndScoresEmptyPiles() {
        // The Big One: −2 for each of the 4 colors missing from an empty pile.
        assertEquals(listOf(-8, -8), SavedGame(listOf(ana, bruno), ended).scores(library))
    }

    @Test
    fun fewerThanTwoPlayersScoreNothingYet() {
        assertEquals(listOf(0), SavedGame(listOf(ana), ended).scores(library))
    }

    @Test
    fun fewerThanThreeCatastrophesScoreNothingYet() {
        assertEquals(listOf(0, 0), SavedGame(listOf(ana, bruno), ended.take(2) + null).scores(library))
    }

    @Test
    fun anIdThatIsNotACatastropheScoresNothingYet() {
        val game = SavedGame(listOf(ana, bruno), ended.take(2) + "classic/traits/adorable")

        assertEquals(listOf(0, 0), game.scores(library))
    }

    @Test
    fun aGenePoolCardGoesToOnePlayer() {
        val game = SavedGame().withPlayer(ana)

        assertEquals(game, game.withPlayer(SavedPlayer("Carla", ana.genePool)))
        val withBruno = game.withPlayer(bruno)
        assertEquals(withBruno, withBruno.editPlayer(1, SavedPlayer("Bruno", ana.genePool)))
        assertEquals(
            listOf("Carla", "Bruno"),
            withBruno.editPlayer(0, ana.copy(name = "Carla")).players.map { it.name },
        )
    }

    @Test
    fun aGameHoldsAtMostSixPlayers() {
        val six = (1..6).fold(SavedGame()) { game, n -> game.withPlayer(SavedPlayer("P$n", "card-$n")) }

        assertEquals(six, six.withPlayer(SavedPlayer("Seven", "card-7")))
    }

    @Test
    fun aCatastropheComesUpOnce() {
        val game = SavedGame().pickCatastrophe(0, ended[0])

        assertEquals(game, game.pickCatastrophe(1, ended[0]))
        assertEquals(listOf(ended[0], ended[1], null), game.pickCatastrophe(1, ended[1]).catastrophes)
    }

    @Test
    fun aSavedGameReadsBack() {
        val game = SavedGame(listOf(ana, bruno), ended)

        assertEquals(game, SavedGame.decode(game.encode()))
    }

    @Test
    fun aGameKeepsWhenItStarted() {
        val started = Instant.parse("2026-11-29T14:32:00Z")
        val game = SavedGame(listOf(ana, bruno), ended, started)

        assertEquals(started, SavedGame.decode(game.encode())?.startedAt)
    }

    @Test
    fun aFileFromBeforeTheStartTimeReadsBackWithoutOne() {
        val game = SavedGame.decode("""{"players": [{"name": "Ana", "genePool": "classic/gene-pools/blue"}]}""")

        assertEquals(listOf(ana), game?.players)
        assertNull(game?.startedAt)
    }

    @Test
    fun aChangeToAPlayerOrSlotThatIsNotThereLeavesTheGameAsItIs() {
        val game = SavedGame(listOf(ana), ended.take(1) + null + null)

        assertEquals(game, game.editPlayer(1, bruno))
        assertEquals(game, game.editPlayer(-1, bruno))
        assertEquals(game, game.removePlayer(1))
        assertEquals(game, game.removePlayer(-1))
        assertEquals(game, game.pickCatastrophe(3, ended[1]))
        assertEquals(game, game.pickCatastrophe(-1, ended[1]))
    }

    @Test
    fun aGameIsUntouchedUntilItHasAPlayerOrACatastrophe() {
        assertTrue(SavedGame(startedAt = Instant.parse("2026-11-29T14:32:00Z")).untouched)
        assertFalse(SavedGame().withPlayer(ana).untouched)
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
    }

    @Test
    fun aGameIsPlayedWithTheCardsOfTheScoredSets() {
        assertEquals(listOf("classic/gene-pools/blue"), library.scoredGenePools.map { it.id })
        assertEquals(ended.toSet(), library.scoredCatastrophes.map { it.id }.toSet())
        assertEquals(listOf("Classic"), library.scoredSetNames)
    }
}
