package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait

// A card with its name in the card language.
data class GameCard<out T : NamedCard>(
    val card: T,
    val name: CardName,
)

// A player on the Piles step.
data class PlayerPile(
    val entry: PlayerEntry,
    // In the order they were added.
    val pile: List<GameCard<Trait>>,
    val asked: List<Asked>,
    // null with nothing in the pile, and in a game still without its players or its 3 catastrophes.
    val score: Int?,
) {
    val player get() = entry.player

    // A compass star has none.
    val faceValue get() = pile.sumOf { it.card.points ?: 0 }

    val missing get() = asked.filter { it.missing }
}

// What a player is asked beside the pile.
sealed interface Asked {
    // The same as long as it is asked.
    val key: String

    // It has no answer, and leaving it so isn't one.
    val missing: Boolean

    // A choice, of the trait or the World's End that asks for it.
    data class Choice(
        val card: GameCard<NamedCard>,
        val shape: ChoiceShape,
        val answer: dev.nycocado.atlas.scoring.Choice?,
        override val missing: Boolean,
        // The game's catastrophes by slot, null where none is picked; only for a choice of one.
        val options: List<GameCard<Catastrophe>?> = emptyList(),
        // The answer, for a choice of a trait.
        val drawn: GameCard<Trait>? = null,
    ) : Asked {
        override val key get() = card.card.id
    }

    data class GenePoolSize(
        // The cards that need it.
        val by: List<CardName>,
        val size: Int?,
    ) : Asked {
        override val key get() = GENE_POOL_SIZE
        override val missing get() = size == null
    }

    data class Hand(
        val by: List<CardName>,
        val cards: List<GameCard<Trait>>,
    ) : Asked {
        override val key get() = HAND

        // An empty hand is an answer.
        override val missing get() = false
    }

    companion object {
        const val GENE_POOL_SIZE = "gene-pool-size"
        const val HAND = "hand"
    }
}

internal fun EnteredGame.piles(cards: CardsInLanguage): List<PlayerPile> {
    val scores = finished?.score()
    return players.mapIndexed { i, player ->
        PlayerPile(
            PlayerEntry(player.saved, player.genePool),
            player.player.pile.map(cards::named),
            player.asked(cards, catastrophes),
            scores?.get(i)?.score?.takeIf { player.player.pile.isNotEmpty() },
        )
    }
}

private fun <T : NamedCard> CardsInLanguage.named(card: T) = GameCard(card, name(card))

// Each where the first card that asks for it is in the pile, so that a card added later never moves the ones before. What
// the World's End asks for comes last.
private fun EnteredPlayer.asked(
    cards: CardsInLanguage,
    catastrophes: List<Catastrophe?>,
): List<Asked> {
    fun place(card: NamedCard) = player.pile.indexOf(card).let { if (it < 0) player.pile.size else it }
    val choices =
        questions.map { question ->
            place(question.card) to
                Asked.Choice(
                    cards.named(question.card),
                    question.shape,
                    question.answer,
                    question.missing,
                    if (question.shape ==
                        ChoiceShape.Catastrophe
                    ) {
                        catastrophes.map { it?.let(cards::named) }
                    } else {
                        emptyList()
                    },
                    (question.answer as? Choice.OfTrait)?.let { cards.named(it.trait) },
                )
        }
    val inputs =
        needs.map { (input, by) ->
            val names = by.map(cards::name)
            by.minOf(::place) to
                when (input) {
                    PlayerInput.GenePoolSize -> Asked.GenePoolSize(names, player.genePoolSize)
                    PlayerInput.Hand -> Asked.Hand(names, player.hand.map(cards::named))
                }
        }
    return (choices + inputs).sortedBy { (place) -> place }.map { (_, asked) -> asked }
}
