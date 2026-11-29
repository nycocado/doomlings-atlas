package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Trait

// A Classic trait built by hand, keyed by its name; the data tests pin each one to the card data.
internal fun classicTrait(
    name: String,
    points: Int?,
    colors: List<CardColor> = emptyList(),
    dominant: Boolean = false,
    scoring: ScoringRule? = null,
): Pair<String, Trait> {
    val id = name.lowercase().replace(' ', '-')
    return name to
        Trait(
            "classic/traits/$id",
            "classic",
            "classic/traits/$id.webp",
            name,
            null,
            emptyList(),
            null,
            points,
            colors,
            dominant,
            emptyList(),
            emptyList(),
            scoring,
        )
}

// The rules every test game follows: each card in one place only (a hand or a drawn trait included), at most 2
// dominants per pile and a Gene Pool of 1 to 8.
internal fun requireLegalGame(players: List<Player>) {
    val ids = players.flatMap { it.pile + it.hand + listOfNotNull(it.choices.drawnTrait) }.map { it.id }
    require(ids.size == ids.toSet().size) { "a card is in two places: $ids" }
    require(players.all { player -> player.pile.count { it.dominant } <= 2 }) { "a pile has more than 2 dominants" }
    require(players.all { it.genePoolSize in 1..8 }) { "a Gene Pool is 1 to 8" }
}
