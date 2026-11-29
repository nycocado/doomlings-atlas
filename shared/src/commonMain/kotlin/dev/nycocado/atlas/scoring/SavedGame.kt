package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.Catastrophe
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

// The game in progress, as the players entered it, cards kept by id: what the app saves so the game survives the app
// being killed. Its changes keep the game's rules: at most 6 players, one Gene Pool card per player, each catastrophe
// once; a change that would break them leaves the game as it is.
@Serializable
data class SavedGame(
    val players: List<SavedPlayer> = emptyList(),
    // The 3 catastrophes in order, null where none is picked yet.
    val catastrophes: List<String?> = List(CATASTROPHES) { null },
    // null for a game saved before the app kept it.
    val startedAt: Instant? = null,
) {
    fun encode(): String = Json.encodeToString(this)

    // Started and left without a player or a catastrophe: nothing worth keeping, so it counts as no game.
    val untouched: Boolean get() = players.isEmpty() && catastrophes.all { it == null }

    fun withPlayer(player: SavedPlayer): SavedGame =
        copy(players = players + player).takeIf { players.size < MAX_PLAYERS && it.followsTheRules } ?: this

    fun editPlayer(
        index: Int,
        player: SavedPlayer,
    ): SavedGame =
        if (index !in players.indices) {
            this
        } else {
            copy(players = players.toMutableList().also { it[index] = player }).takeIf { it.followsTheRules } ?: this
        }

    fun removePlayer(index: Int): SavedGame =
        if (index !in players.indices) this else copy(players = players.filterIndexed { i, _ -> i != index })

    fun pickCatastrophe(
        slot: Int,
        id: String,
    ): SavedGame =
        if (slot !in catastrophes.indices) {
            this
        } else {
            copy(catastrophes = catastrophes.toMutableList().also { it[slot] = id }).takeIf { it.followsTheRules }
                ?: this
        }

    private val followsTheRules: Boolean
        get() =
            players.size <= MAX_PLAYERS &&
                catastrophes.size == CATASTROPHES &&
                players.map { it.genePool }.let { it.size == it.toSet().size } &&
                catastrophes.filterNotNull().let { it.size == it.toSet().size }

    // Each player's live score, in player order. Until the game has its players and its 3 catastrophes there is
    // nothing to score but empty piles, so every score is 0.
    fun scores(library: CardLibrary): List<Int> {
        val picked =
            catastrophes.mapNotNull { id ->
                id?.let { (library.lookup(it) as? CardLookup.Found)?.card as? Catastrophe }
            }
        if (players.size !in MIN_PLAYERS..MAX_PLAYERS || picked.size != CATASTROPHES) return players.map { 0 }
        // The piles come with the Piles step. With empty piles no rule reads the Gene Pool size (Altruistic and
        // Random Fertilization do, from a pile), so any valid one scores the same until that step asks for it.
        return FinishedGame(
            players.map { Player(it.name, emptyList(), emptyList(), genePoolSize = 1, manualAdjustment = 0) },
            picked,
        ).score().map { it.score }
    }

    companion object {
        // null for a file that no longer reads or breaks the game's rules, as after a change to SavedGame: it counts
        // as no game.
        fun decode(json: String): SavedGame? =
            try {
                Json.decodeFromString<SavedGame>(json).takeIf { it.followsTheRules }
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
