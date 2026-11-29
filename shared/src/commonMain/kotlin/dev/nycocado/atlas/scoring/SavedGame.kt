package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.Catastrophe
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The game in progress, as the players entered it, cards kept by id: what the app saves so the game survives the app
// being killed.
@Serializable
data class SavedGame(
    val players: List<SavedPlayer> = emptyList(),
    // The 3 catastrophes in order, null where none is picked yet.
    val catastrophes: List<String?> = List(CATASTROPHES) { null },
) {
    fun encode(): String = Json.encodeToString(this)

    // Each player's live score, in player order. Until the game has its players and its 3 catastrophes there is
    // nothing to score but empty piles, so every score is 0.
    fun scores(library: CardLibrary): List<Int> {
        val picked =
            catastrophes.mapNotNull { id ->
                id?.let { (library.lookup(it) as? CardLookup.Found)?.card as? Catastrophe }
            }
        if (players.size !in MIN_PLAYERS..MAX_PLAYERS || picked.size != CATASTROPHES) return players.map { 0 }
        // The piles come with the Piles step. No Classic rule reads the Gene Pool size, so any valid one scores the
        // same until that step asks for it.
        return FinishedGame(
            players.map { Player(it.name, emptyList(), emptyList(), genePoolSize = 1, manualAdjustment = 0) },
            picked,
        ).score().map { it.score }
    }

    companion object {
        // null for a file that no longer reads, as after a change to SavedGame: it counts as no game.
        fun decode(json: String): SavedGame? =
            try {
                Json.decodeFromString<SavedGame>(json)
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}

@Serializable
data class SavedPlayer(
    val name: String,
    // The id of the Gene Pool card in front of the player, which no other player has.
    val genePool: String,
)

const val MIN_PLAYERS = 2
const val MAX_PLAYERS = 6
const val CATASTROPHES = 3
