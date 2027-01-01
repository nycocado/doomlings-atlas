package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.Card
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
        require(players.size in MIN_PLAYERS..MAX_PLAYERS) { "a game has 2 to 6 players, not ${players.size}" }
        require(catastrophes.size == CATASTROPHES) { "a game has 3 catastrophes, not ${catastrophes.size}" }
    }

    val ending: Catastrophe get() = checkNotNull(endingOf(players, catastrophes))

    fun score(): List<PlayerScore> = players.map { PlayerScore(it, breakdown(it)) }

    private fun worldsEndOf(player: Player): WorldsEndRule? =
        ending.scoring?.takeUnless { player.ignores(ending, catastrophes) }

    // The pile without the traits the World's End scores in their place (AI Takeover).
    private fun keptPile(player: Player): List<Trait> =
        worldsEndOf(player).let { rule -> player.pile.filterNot { rule?.replaces(it, player) == true } }

    private fun breakdown(player: Player): Breakdown {
        val kept = keptPile(player)
        return Breakdown(
            worldsEndOf(player)?.count(ending, player, this)
                ?: WorldsEndValue(ending, 0, Counted.IgnoredByDenial).takeIf { ending.scoring != null },
            FaceValues(kept.size, kept.sumOf { it.faceValue }),
            kept.mapNotNull { card -> card.scoring?.count(card, player, this) },
            (players - player).flatMap { owner ->
                keptPile(owner).mapNotNull { card -> card.scoring?.countOnOpponent(card, owner, player, this) }
            },
            player.manualAdjustment,
        )
    }
}

// The catastrophe a game with these ends on: the 3rd, unless Prepper chose another of them. null while that one isn't picked.
internal fun endingOf(
    players: List<Player>,
    catastrophes: List<Catastrophe?>,
): Catastrophe? =
    players
        .flatMap { it.choicesOf<ScoringRule.ChooseCatastrophe, Choice.OfCatastrophe>() }
        .map { it.catastrophe }
        .firstOrNull { it in catastrophes } ?: catastrophes.last()

data class Player(
    val name: String,
    val pile: List<Trait>,
    val hand: List<Trait>,
    // null while not given, though a card may need it.
    val genePoolSize: Int?,
    val manualAdjustment: Int,
    // By the id of the card that asks, a trait or the catastrophe that ends the game. One whose card isn't there is ignored.
    val choices: Map<String, Choice> = emptyMap(),
) {
    private val colorChange = choicesOf<ScoringRule.ChangeColor, Choice.ColorChange>().firstOrNull()

    // Colors after Faith's change; a dual-color trait keeps its other color.
    fun colorsOf(trait: Trait): List<CardColor> {
        val change = colorChange ?: return trait.colors
        return trait.colors.map { if (it == change.from) change.to else it }.distinct()
    }

    // null when the player hasn't answered the card, or answered in another shape.
    internal inline fun <reified C : Choice> choiceFor(card: Card): C? = choices[card.id] as? C

    // The player's answers to the traits of their pile with that rule.
    internal inline fun <reified R : ScoringRule, reified C : Choice> choicesOf(): List<C> =
        pile.filter { it.scoring is R }.mapNotNull { choiceFor<C>(it) }

    // Denial ignores the 3rd catastrophe only, so a Prepper choice of another one still counts.
    internal fun ignores(
        ending: Catastrophe?,
        catastrophes: List<Catastrophe?>,
    ): Boolean =
        ending == catastrophes.last() &&
            choicesOf<ScoringRule.IgnoreCatastrophe, Choice.YesNo>().any { it.yes }

    // A null color counts the colorless traits, as Trait.colorsOrColorless does.
    fun traitsOf(color: CardColor?): Int = pile.count { color in colorsOf(it).ifEmpty { listOf(null) } }

    init {
        require(genePoolSize == null || genePoolSize in GENE_POOL_SIZES) { "a Gene Pool is 1 to 8, not $genePoolSize" }
    }
}

// The sizes a Gene Pool card shows.
val GENE_POOL_SIZES = 1..8

data class PlayerScore(
    val player: Player,
    val breakdown: Breakdown,
) {
    val score: Int get() =
        (breakdown.worldsEnd?.value ?: 0) + breakdown.faceValues.total + breakdown.rules.sumOf { it.value } +
            breakdown.opponentRules.sumOf { it.value } + breakdown.manualAdjustment
}

data class Breakdown(
    // The ending catastrophe's World's End; null when it only discards.
    val worldsEnd: WorldsEndValue?,
    // Without the traits the World's End scores in place of their face value (AI Takeover).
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
