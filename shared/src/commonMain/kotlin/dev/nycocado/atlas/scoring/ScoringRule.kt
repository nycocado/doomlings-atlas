package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Trait
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

// A card's `scoring` entry in the card data (ADR 0005): the serial name is the function's `fn`, the properties its
// parameters. Decoding is strict, so an unknown function or a bad parameter fails.
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("fn")
sealed interface ScoringRule {
    // What the rule reads from a player beyond the trait piles, so the app asks only for that.
    val needs: Set<PlayerInput> get() = emptySet()

    // null when the rule gives its own player no row.
    fun count(
        card: Trait,
        player: Player,
        game: FinishedGame,
    ): RuleValue?

    // What the rule of `owner`'s card gives `opponent`, in the opponent's breakdown.
    fun countOnOpponent(
        card: Trait,
        owner: Player,
        opponent: Player,
        game: FinishedGame,
    ): RuleValue? = null

    // A card's own name, so a variant of any set counts as one (GLOSSARY, Variant).
    @Serializable
    @SerialName("countByName")
    data class CountByName(
        val zone: Zone,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue {
            val piles =
                when (zone) {
                    Zone.OwnPile -> listOf(player.pile)
                    Zone.AllPiles -> game.players.map { it.pile }
                }
            return RuleValue(
                card,
                piles.sumOf { pile ->
                    pile.count { it.name == card.name }
                },
                Counted.SameName,
            )
        }
    }

    @Serializable
    @SerialName("genePoolSize")
    data object GenePoolSize : ScoringRule {
        override val needs = setOf(PlayerInput.GenePoolSize)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, player.genePoolSize, Counted.GenePoolSize)
    }

    @Serializable
    @SerialName("handSize")
    data object HandSize : ScoringRule {
        override val needs = setOf(PlayerInput.Hand)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, player.hand.size, Counted.CardsInHand)
    }

    @Serializable
    @SerialName("handWithEffects")
    data object HandWithEffects : ScoringRule {
        override val needs = setOf(PlayerInput.Hand)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, player.hand.count { !it.effectless }, Counted.CardsInHandWithEffects)
    }

    // A dual-color trait counts for both colors, a colorless one for none.
    @Serializable
    @SerialName("differentColors")
    data object DifferentColors : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(
            card,
            player.pile
                .flatMap(player::colorsOf)
                .distinct()
                .size,
            Counted.Colors,
        )
    }

    // A null color counts the colorless traits.
    @Serializable
    @SerialName("traitsOfColor")
    data class TraitsOfColor(
        val color: CardColor?,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, player.traitsOf(color), Counted.TraitsOfColor(color))
    }

    @Serializable
    @SerialName("traitsWithFaceValue")
    data class TraitsWithFaceValue(
        val faceValue: Int,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, player.pile.count { it.points == faceValue }, Counted.FaceValue(faceValue))
    }

    @Serializable
    @SerialName("negativeFaceValues")
    data class NegativeFaceValues(
        val each: Int,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = player.pile.count { (it.points ?: 0) < 0 }.let {
            RuleValue(
                card,
                it,
                Counted.NegativeFaceValues,
                it * each,
            )
        }
    }

    @Serializable
    @SerialName("traitCount")
    data class TraitCount(
        val each: Int,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, player.pile.size, Counted.Traits, player.pile.size * each)
    }

    @Serializable
    @SerialName("colorPairs")
    data object ColorPairs : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(card, CardColor.entries.sumOf { player.traitsOf(it) / 2 }, Counted.ColorPairs)
    }

    // Pairs are counted in each opponent's pile apart.
    @Serializable
    @SerialName("opponentPairsOfColor")
    data class OpponentPairsOfColor(
        val color: CardColor,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(
            card,
            (game.players - player).sumOf { it.traitsOf(color) / 2 },
            Counted.OpponentPairsOfColor(color),
        )
    }

    // The count is 1 when the pile has more traits than every opponent's; a tie gives 0.
    @Serializable
    @SerialName("moreTraitsThanOpponents")
    data class MoreTraitsThanOpponents(
        val bonus: Int,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue {
            val ahead = (game.players - player).all { it.pile.size < player.pile.size }
            return RuleValue(card, if (ahead) 1 else 0, Counted.MoreTraitsThanOpponents, if (ahead) bonus else 0)
        }
    }

    // Among the colors with at least 1 trait, and only when there are 2 or more of them.
    @Serializable
    @SerialName("lowestColorCount")
    data class LowestColorCount(
        val each: Int,
    ) : ScoringRule {
        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue {
            val counts = CardColor.entries.map(player::traitsOf).filter { it > 0 }
            val lowest = if (counts.size >= 2) counts.min() else 0
            return RuleValue(card, lowest, Counted.LowestColorCount, lowest * each)
        }
    }

    @Serializable
    @SerialName("dominantsInHand")
    data class DominantsInHand(
        val each: Int,
    ) : ScoringRule {
        override val needs = setOf(PlayerInput.Hand)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = player.hand.count { it.dominant }.let { RuleValue(card, it, Counted.DominantsInHand, it * each) }
    }

    // Faith changes the pile only, so the hand keeps its printed colors.
    @Serializable
    @SerialName("handColors")
    data object HandColors : ScoringRule {
        override val needs = setOf(PlayerInput.Hand)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = RuleValue(
            card,
            player.hand
                .flatMap { it.colors }
                .distinct()
                .size,
            Counted.ColorsInHand,
        )
    }

    // Sentience.
    @Serializable
    @SerialName("chosenColor")
    data object ChosenColor : ScoringRule {
        override val needs = setOf(PlayerInput.SentienceColor)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = player.choices.sentience?.let { RuleValue(card, player.traitsOf(it), Counted.TraitsOfColor(it)) }
    }

    // Viral.
    @Serializable
    @SerialName("opponentsChosenColor")
    data class OpponentsChosenColor(
        val each: Int,
    ) : ScoringRule {
        override val needs = setOf(PlayerInput.ViralColor)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue? = null

        override fun countOnOpponent(
            card: Trait,
            owner: Player,
            opponent: Player,
            game: FinishedGame,
        ) = owner.choices.viral?.let {
            opponent.traitsOf(it).let { n -> RuleValue(card, n, Counted.TraitsOfColor(it), n * each) }
        }
    }

    // Faith: it scores nothing itself, but every color count reads its change (Player.colorsOf).
    @Serializable
    @SerialName("changeColor")
    data object ChangeColor : ScoringRule {
        override val needs = setOf(PlayerInput.FaithChange)

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue? = null
    }
}

@Serializable
enum class Zone {
    @SerialName("ownPile")
    OwnPile,

    @SerialName("allPiles")
    AllPiles,
}

enum class PlayerInput { Hand, GenePoolSize, SentienceColor, ViralColor, FaithChange }

// What a rule counted, as data: the app writes it in the interface language ("4 Kidneys").
sealed interface Counted {
    // Traits named as the rule's card, which the app writes in the card language.
    data object SameName : Counted

    data object GenePoolSize : Counted

    data object CardsInHand : Counted

    data object CardsInHandWithEffects : Counted

    data object Colors : Counted

    // A null color is the colorless traits.
    data class TraitsOfColor(
        val color: CardColor?,
    ) : Counted

    data class FaceValue(
        val faceValue: Int,
    ) : Counted

    data object NegativeFaceValues : Counted

    data object Traits : Counted

    data object ColorPairs : Counted

    data class OpponentPairsOfColor(
        val color: CardColor,
    ) : Counted

    data object MoreTraitsThanOpponents : Counted

    data object LowestColorCount : Counted

    data object DominantsInHand : Counted

    data object ColorsInHand : Counted
}

private fun Player.traitsOf(color: CardColor?) =
    pile.count { trait -> colorsOf(trait).let { if (color == null) it.isEmpty() else color in it } }

// A compass star's value is its count; a Drop of Life bonus may give a value apart from it.
data class RuleValue(
    val card: Trait,
    val count: Int,
    val counted: Counted,
    val value: Int = count,
)

fun needsOf(pile: List<Trait>): Set<PlayerInput> = pile.flatMapTo(mutableSetOf()) { it.scoring?.needs.orEmpty() }

// The sets whose every scoring card has its rule; a game's cards come only from these.
val scoredSets: Set<String> = setOf("classic")
