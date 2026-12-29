package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLibrary
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.time.Instant

// The game in progress, as the players entered it, cards kept by id: what the app saves so the game survives the app
// being killed. Its changes keep the game's rules: at most 6 players, one Gene Pool card per player, each catastrophe
// once, each trait in one place, a Gene Pool of 1 to 8; a change that would break them, or to a player who isn't there,
// leaves the game as it is. What it means, with its cards, is EnteredGame's.
@Serializable
data class SavedGame(
    val players: List<SavedPlayer> = emptyList(),
    // The 3 catastrophes in order, null where none is picked yet.
    val catastrophes: List<String?> = List(CATASTROPHES) { null },
    // null for a game saved before the app kept it.
    val startedAt: Instant? = null,
    // The step the game was left on.
    val step: GameStep = GameStep.Match,
    // Only ever goes up, so the id of a removed player never comes back as someone else's.
    val nextPlayerId: Int = 0,
) {
    fun encode(): String = Json.encodeToString(this)

    // Started and left without a player or a catastrophe: nothing worth keeping, so it counts as no game.
    val untouched: Boolean get() = players.isEmpty() && catastrophes.all { it == null }

    fun withPlayer(
        name: String,
        genePool: String,
    ): SavedGame =
        copy(players = players + SavedPlayer(nextPlayerId, name, genePool), nextPlayerId = nextPlayerId + 1)
            .takeIf { it.followsTheRules } ?: this

    fun editPlayer(
        id: Int,
        name: String,
        genePool: String,
    ): SavedGame = changePlayer(id) { it.copy(name = name, genePool = genePool) }

    fun removePlayer(id: Int): SavedGame = copy(players = players.filterNot { it.id == id })

    // To the seat at that place in the list, whoever has it.
    fun movePlayer(
        id: Int,
        seat: Int,
    ): SavedGame = copy(players = players.withSeatTaken(players.indexOfFirst { it.id == id }, seat))

    // A card another slot has changes places with this slot's, or leaves its own empty when this one was.
    fun pickCatastrophe(
        slot: Int,
        id: String,
    ): SavedGame =
        if (slot !in catastrophes.indices) {
            this
        } else {
            copy(
                catastrophes =
                    catastrophes.toMutableList().also {
                        val other = it.indexOf(id)
                        if (other >= 0) it[other] = it[slot]
                        it[slot] = id
                    },
            )
        }

    fun addToPile(
        id: Int,
        card: String,
        library: CardLibrary,
    ): SavedGame = place(id, card, library) { it.copy(pile = it.pile + card) }

    fun addToHand(
        id: Int,
        card: String,
        library: CardLibrary,
    ): SavedGame = place(id, card, library) { it.copy(hand = it.hand + card) }

    // What the card asked for goes with it.
    fun removeFromPile(
        id: Int,
        card: String,
    ): SavedGame = changePlayer(id) { it.copy(pile = it.pile - card, choices = it.choices - card) }

    fun removeFromHand(
        id: Int,
        card: String,
    ): SavedGame = changePlayer(id) { it.copy(hand = it.hand - card) }

    // The player's answer to the card with that id; null takes it back. An answer to a catastrophe stays when another one
    // takes its slot, counting for nothing, so that correcting a slot doesn't lose what every player drew.
    fun choose(
        id: Int,
        asking: String,
        choice: SavedChoice?,
        library: CardLibrary,
    ): SavedGame =
        when (choice) {
            null -> {
                changePlayer(id) { it.copy(choices = it.choices - asking) }
            }

            is SavedChoice.OfTrait -> {
                place(
                    id,
                    choice.id,
                    library,
                ) { it.copy(choices = it.choices + (asking to choice)) }
            }

            else -> {
                changePlayer(id) { it.copy(choices = it.choices + (asking to choice)) }
            }
        }

    // By where it goes, for what puts and takes back cards the same way everywhere.
    fun putTrait(
        place: TraitPlace,
        card: String,
        library: CardLibrary,
    ): SavedGame =
        when (val spot = place.spot) {
            TraitSpot.Pile -> addToPile(place.player, card, library)
            TraitSpot.Hand -> addToHand(place.player, card, library)
            is TraitSpot.Drawn -> choose(place.player, spot.asking, SavedChoice.OfTrait(card), library)
        }

    fun takeTrait(
        place: TraitPlace,
        card: String,
    ): SavedGame =
        when (val spot = place.spot) {
            TraitSpot.Pile -> {
                removeFromPile(place.player, card)
            }

            TraitSpot.Hand -> {
                removeFromHand(place.player, card)
            }

            is TraitSpot.Drawn -> {
                changePlayer(place.player) { it.copy(choices = it.choices - spot.asking) }
            }
        }

    fun withGenePoolSize(
        id: Int,
        size: Int,
    ): SavedGame = changePlayer(id) { it.copy(genePoolSize = size) }

    fun withManualAdjustment(
        id: Int,
        points: Int,
    ): SavedGame = changePlayer(id) { it.copy(manualAdjustment = points) }

    private fun changePlayer(
        id: Int,
        change: (SavedPlayer) -> SavedPlayer,
    ): SavedGame =
        copy(players = players.map { if (it.id == id) change(it) else it })
            .takeIf { it.followsTheRules } ?: this

    // Puts a trait somewhere, out of any place that no longer counts (EnteredGame.takenCards), which can't be told while the
    // cards load.
    private fun place(
        id: Int,
        card: String,
        library: CardLibrary,
        put: (SavedPlayer) -> SavedPlayer,
    ): SavedGame =
        if (library.cards == null || players.none { it.id == id } || card in entered(library).takenCards) {
            this
        } else {
            copy(players = players.map { it.without(card) }).changePlayer(id, put)
        }

    private val followsTheRules: Boolean
        get() =
            players.size <= MAX_PLAYERS &&
                catastrophes.size == CATASTROPHES &&
                players.map { it.id }.let { it.size == it.toSet().size } &&
                players.all { it.id < nextPlayerId } &&
                players.map { it.genePool }.let { it.size == it.toSet().size } &&
                catastrophes.filterNotNull().let { it.size == it.toSet().size } &&
                players.flatMap { it.traits }.let { it.size == it.toSet().size } &&
                players.all { it.genePoolSize == null || it.genePoolSize in GENE_POOL_SIZES }

    companion object {
        // null for a file that no longer reads or breaks the game's rules, as after a change to SavedGame: it counts
        // as no game.
        fun decode(json: String): SavedGame? =
            try {
                Json
                    .decodeFromJsonElement(serializer(), Json.parseToJsonElement(json).jsonObject.withPlayerIds())
                    .takeIf { it.followsTheRules }
            } catch (_: IllegalArgumentException) {
                null
            }

        // A file from before the ids: its players get theirs in order.
        private fun JsonObject.withPlayerIds(): JsonObject {
            val players = this["players"]?.jsonArray?.map { it.jsonObject }.orEmpty()
            if ("nextPlayerId" in this || players.any { "id" in it }) return this
            return JsonObject(
                this +
                    mapOf(
                        "players" to
                            JsonArray(
                                players.mapIndexed {
                                    i,
                                    player,
                                    ->
                                    JsonObject(player + ("id" to JsonPrimitive(i)))
                                },
                            ),
                        "nextPlayerId" to JsonPrimitive(players.size),
                    ),
            )
        }
    }
}

// The players in the order they sit, once one of them takes the seat of another: those between the two seats move over by
// one, along the list. The first and the last are side by side, so they swap: moving everyone else over instead would
// leave each player beside the same people. Two players always are, so between them there is no move, nor is there one
// from or to a seat that isn't a player's.
fun <T> List<T>.withSeatTaken(
    from: Int,
    to: Int,
): List<T> {
    if (from == to || from !in indices || to !in indices || !seatsMatter(size)) return this
    val moved = toMutableList()
    if (minOf(from, to) == 0 && maxOf(from, to) == lastIndex) {
        moved[from] = this[to]
        moved[to] = this[from]
    } else {
        moved.add(to, moved.removeAt(from))
    }
    return moved
}

// Whether who sits where changes anything among this many players.
fun seatsMatter(players: Int) = players > 2

@Serializable
enum class GameStep { Match, Piles, Result }

@Serializable
data class SavedPlayer(
    // Who the player is, whatever their name, card or place in the list. Given by SavedGame.withPlayer.
    val id: Int,
    val name: String,
    // The id of the Gene Pool card in front of the player, which no other player has.
    val genePool: String,
    // Trait ids, in the order they were added.
    val pile: List<String> = emptyList(),
    val hand: List<String> = emptyList(),
    // null until given.
    val genePoolSize: Int? = null,
    val manualAdjustment: Int = 0,
    // By the id of the card that asks (ADR 0018).
    val choices: Map<String, SavedChoice> = emptyMap(),
) {
    // Everywhere a trait of the player can be.
    internal val traits: List<String>
        get() = pile + hand + choices.values.filterIsInstance<SavedChoice.OfTrait>().map { it.id }

    // Without a card in the hand or drawn.
    internal fun without(card: String) =
        copy(hand = hand - card, choices = choices.filterValues { it != SavedChoice.OfTrait(card) })
}

const val MIN_PLAYERS = 2
const val MAX_PLAYERS = 6
const val CATASTROPHES = 3
