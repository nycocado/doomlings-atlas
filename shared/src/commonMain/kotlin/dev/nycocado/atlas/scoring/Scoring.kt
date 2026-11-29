package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait

// The final state of a game, after the table resolved every World's End that moves cards.
data class FinishedGame(
    val players: List<Player>,
    // In the order they came; the 3rd one's World's End counts.
    val catastrophes: List<Catastrophe>,
) {
    init {
        require(players.size in 2..6) { "a game has 2 to 6 players, not ${players.size}" }
        require(catastrophes.size == 3) { "a game has 3 catastrophes, not ${catastrophes.size}" }
    }

    fun score(): List<PlayerScore> = players.map { PlayerScore(it, breakdown(it)) }

    private fun breakdown(player: Player) =
        Breakdown(
            FaceValues(player.pile.size, player.pile.sumOf { it.faceValue }),
            player.pile.mapNotNull { card -> card.scoring?.count(card, player, this) },
            (players - player).flatMap { owner ->
                owner.pile.mapNotNull { card -> card.scoring?.countOnOpponent(card, owner, player, this) }
            },
            player.manualAdjustment,
        )
}

data class Player(
    val name: String,
    val pile: List<Trait>,
    val hand: List<Trait>,
    val genePoolSize: Int,
    val manualAdjustment: Int,
    val choices: Choices = Choices(),
) {
    // Colors after Faith's change, which needs Faith in the pile; a dual-color trait keeps its other color.
    fun colorsOf(trait: Trait): List<CardColor> {
        val change = choices.faith?.takeIf { pile.any { it.scoring is ScoringRule.ChangeColor } } ?: return trait.colors
        return trait.colors.map { if (it == change.from) change.to else it }.distinct()
    }

    // A null color counts the colorless traits, as Trait.colorsOrColorless does.
    fun traitsOf(color: CardColor?): Int = pile.count { color in colorsOf(it).ifEmpty { listOf(null) } }

    init {
        require(genePoolSize in 1..8) { "a Gene Pool is 1 to 8, not $genePoolSize" }
    }
}

// The World's End choices that change the score without moving cards; null when not made. A choice whose card isn't
// in the pile is ignored.
data class Choices(
    val sentience: CardColor? = null,
    val viral: CardColor? = null,
    val faith: FaithChange? = null,
)

// Faith: every trait of `from` in the player's pile becomes `to`.
data class FaithChange(
    val from: CardColor,
    val to: CardColor,
) {
    init {
        require(from != to) { "Faith changes a color to another one" }
    }
}

data class PlayerScore(
    val player: Player,
    val breakdown: Breakdown,
) {
    val score: Int get() =
        breakdown.faceValues.total + breakdown.rules.sumOf { it.value } +
            breakdown.opponentRules.sumOf { it.value } + breakdown.manualAdjustment
}

data class Breakdown(
    val faceValues: FaceValues,
    // One per card with a rule, in pile order.
    val rules: List<RuleValue>,
    // Rules of other players' cards that score on this player, such as Viral.
    val opponentRules: List<RuleValue>,
    val manualAdjustment: Int,
)

data class FaceValues(
    val traits: Int,
    val total: Int,
)

internal val Trait.faceValue: Int get() = points ?: 0

// Players by score, tied players in one group. The table breaks a tie its own way; `tieOrder` is the order it chose,
// as indices in `scores`, which unlike a Player can't stand for two equal players. A tie breaks only when every tied
// player is in it; otherwise it stays.
fun ranking(
    scores: List<PlayerScore>,
    tieOrder: List<Int> = emptyList(),
): List<List<PlayerScore>> =
    scores.indices
        .groupBy { scores[it].score }
        .entries
        .sortedByDescending { it.key }
        .flatMap { (_, tied) ->
            if (tieOrder.containsAll(tied)) tied.sortedBy(tieOrder::indexOf).map(::listOf) else listOf(tied)
        }.map { group -> group.map(scores::get) }
