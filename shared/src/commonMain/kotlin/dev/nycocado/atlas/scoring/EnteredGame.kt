package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import kotlinx.serialization.Serializable

// The saved game with its cards, as far as it was entered: the one place where ids become cards, for the score, for what
// each player is asked and for the screens. An id with no card of the scored sets, as one the data no longer has, counts
// as not there.
data class EnteredGame(
    val players: List<EnteredPlayer>,
    // The 3 in order, null where none is picked.
    val catastrophes: List<Catastrophe?>,
) {
    // What scoring reads; null until the game has its players and its 3 catastrophes. An answer still missing doesn't hold
    // it back: its card's rule counts nothing meanwhile, only its face value, and a Prepper without a choice ends the game
    // on the 3rd.
    val finished: FinishedGame? by lazy {
        val picked = catastrophes.filterNotNull()
        if (players.size in MIN_PLAYERS..MAX_PLAYERS && picked.size == CATASTROPHES) {
            FinishedGame(players.map { it.player }, picked)
        } else {
            null
        }
    }

    // Where each card in a pile, in a hand the game asks for or drawn for a question it asks is, by its id. None of them can
    // go to another place, but one in a hand or drawn for a question no longer asked can: no screen shows it there.
    val takenCards: Map<String, TraitPlace> by lazy {
        buildMap {
            players.forEach { player ->
                val id = player.saved.id
                player.saved.pile.forEach { put(it, TraitPlace(id, TraitSpot.Pile)) }
                if (PlayerInput.Hand in player.needs) {
                    player.saved.hand.forEach { put(it, TraitPlace(id, TraitSpot.Hand)) }
                }
                player.questions.forEach { question ->
                    val drawn = question.answer as? Choice.OfTrait ?: return@forEach
                    put(drawn.trait.id, TraitPlace(id, TraitSpot.Drawn(question.card.id)))
                }
            }
        }
    }
}

// Where a trait is, or is to go: with the player of that id.
data class TraitPlace(
    val player: Int,
    val spot: TraitSpot,
)

@Serializable
sealed interface TraitSpot {
    @Serializable
    data object Pile : TraitSpot

    @Serializable
    data object Hand : TraitSpot

    // The answer to the card with that id.
    @Serializable
    data class Drawn(
        val asking: String,
    ) : TraitSpot
}

data class EnteredPlayer(
    val saved: SavedPlayer,
    val genePool: GenePool?,
    val player: Player,
    // What to ask beside the pile, each with the cards in play that need it.
    val needs: Map<PlayerInput, List<NamedCard>>,
    // The choices to ask for: the traits' in pile order, then the World's End's.
    val questions: List<Question>,
) {
    // A hand is never missing: an empty one is an answer.
    val genePoolSizeMissing: Boolean get() = PlayerInput.GenePoolSize in needs && player.genePoolSize == null

    val somethingMissing: Boolean get() = genePoolSizeMissing || questions.any { it.missing }
}

// A choice a card in play asks of a player.
data class Question(
    val card: NamedCard,
    val shape: ChoiceShape,
    // null for no answer, or one that no longer holds, as a catastrophe that left the game.
    val answer: Choice?,
) {
    // Leaving these two unanswered answers them: Faith changes no color, and Denial ignored nothing.
    val missing: Boolean
        get() =
            answer == null &&
                when (shape) {
                    ChoiceShape.ColorChange, ChoiceShape.YesNo -> false
                    ChoiceShape.Color, ChoiceShape.Catastrophe, ChoiceShape.Trait, ChoiceShape.Count -> true
                }
}

fun SavedGame.entered(library: CardLibrary): EnteredGame {
    val cards = catastrophes.map { id -> id?.let { library.scoredCard(it) } as? Catastrophe }

    fun SavedPlayer.question(
        card: NamedCard,
        shape: ChoiceShape,
    ) = Question(card, shape, choices[card.id]?.answering(shape, cards, library))

    val asked =
        players.map { saved ->
            val pile = library.scoredTraits(saved.pile)
            val questions = pile.mapNotNull { card -> card.scoring?.asks?.let { saved.question(card, it) } }
            EnteredPlayer(
                saved,
                library.scoredCard(saved.genePool) as? GenePool,
                Player(
                    saved.name,
                    pile,
                    library.scoredTraits(saved.hand),
                    saved.genePoolSize,
                    saved.manualAdjustment,
                    questions.answers(),
                ),
                emptyMap(),
                questions,
            )
        }

    // The piles come first: a Prepper in any of them picks the catastrophe the World's End of every player is of.
    val ending = endingOf(asked.map { it.player }, cards)
    val rule = ending?.scoring
    return EnteredGame(
        asked.map {
            val faced = rule?.takeUnless { _ -> it.player.ignores(ending, cards) }
            val questions = it.questions + listOfNotNull(faced?.asks?.let { shape -> it.saved.question(ending, shape) })
            it.copy(
                player = it.player.copy(choices = questions.answers()),
                needs = it.player.needsFacing(ending.takeIf { faced != null }),
                questions = questions,
            )
        },
        cards,
    )
}

// A trait whose rule the World's End ignores (AI Takeover) needs nothing.
private fun Player.needsFacing(ending: Catastrophe?): Map<PlayerInput, List<NamedCard>> {
    val counted = pile.filterNot { ending?.scoring?.replaces(it, this) == true }
    return PlayerInput.entries
        .associateWith { input ->
            counted.filter { input in it.scoring?.needs.orEmpty() } +
                listOfNotNull(ending?.takeIf { input in it.scoring?.needs.orEmpty() })
        }.filterValues { it.isNotEmpty() }
}

private fun List<Question>.answers(): Map<String, Choice> =
    mapNotNull { question -> question.answer?.let { question.card.id to it } }.toMap()

// null when the answer isn't of the shape asked for, or its card isn't there.
private fun SavedChoice.answering(
    shape: ChoiceShape,
    catastrophes: List<Catastrophe?>,
    library: CardLibrary,
): Choice? =
    when (shape) {
        ChoiceShape.Color -> {
            this as? Choice.Color
        }

        ChoiceShape.ColorChange -> {
            this as? Choice.ColorChange
        }

        ChoiceShape.Catastrophe -> {
            (this as? SavedChoice.OfCatastrophe)
                ?.let { saved -> catastrophes.find { it?.id == saved.id } }
                ?.let(Choice::OfCatastrophe)
        }

        ChoiceShape.Trait -> {
            (this as? SavedChoice.OfTrait)
                ?.let { library.scoredCard(it.id) as? Trait }
                ?.let(Choice::OfTrait)
        }

        ChoiceShape.YesNo -> {
            this as? Choice.YesNo
        }

        ChoiceShape.Count -> {
            this as? Choice.Count
        }
    }

private fun CardLibrary.scoredTraits(ids: List<String>): List<Trait> = ids.mapNotNull { scoredCard(it) as? Trait }
