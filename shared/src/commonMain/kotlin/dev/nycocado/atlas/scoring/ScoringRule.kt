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

    // The shape of the choice the card has its player make, which the rule reads from the player by the card's id; null
    // when it asks for none.
    val asks: ChoiceShape? get() = null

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
        ) = player.genePoolSize?.let { RuleValue(card, it, Counted.GenePoolSize) }
            ?: RuleValue(card, 0, Counted.ChoiceMissing)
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
        ) = player.pile.count { it.faceValue < 0 }.let {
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
            val traits = player.pile.size
            val mostOpponentTraits = (game.players - player).maxOf { it.pile.size }
            val ahead = traits > mostOpponentTraits
            return RuleValue(
                card,
                if (ahead) 1 else 0,
                Counted.MoreTraitsThanOpponents(traits, mostOpponentTraits),
                if (ahead) bonus else 0,
            )
        }
    }

    // Among the colors with at least 1 trait, and only when there are 2 or more of them. A tie takes the first color,
    // as the card lets the player pick any.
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
            val counts = CardColor.entries.associateWith(player::traitsOf).filterValues { it > 0 }
            val lowest = counts.entries.minByOrNull { it.value }?.takeIf { counts.size >= 2 }
            val count = lowest?.value ?: 0
            return RuleValue(card, count, Counted.LowestColorCount(lowest?.key), count * each)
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

    @Serializable
    @SerialName("chosenColor")
    data object ChosenColor : ScoringRule {
        override val asks = ChoiceShape.Color

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ) = player
            .choiceFor<Choice.Color>(card)
            ?.let { RuleValue(card, player.traitsOf(it.color), Counted.TraitsOfColor(it.color)) }
            ?: RuleValue(card, 0, Counted.ChoiceMissing)
    }

    @Serializable
    @SerialName("opponentsChosenColor")
    data class OpponentsChosenColor(
        val each: Int,
    ) : ScoringRule {
        override val asks = ChoiceShape.Color

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue? =
            RuleValue(card, 0, Counted.ChoiceMissing).takeIf { player.choiceFor<Choice.Color>(card) == null }

        override fun countOnOpponent(
            card: Trait,
            owner: Player,
            opponent: Player,
            game: FinishedGame,
        ) = owner.choiceFor<Choice.Color>(card)?.let { (color) ->
            opponent.traitsOf(color).let { RuleValue(card, it, Counted.TraitsOfColor(color), it * each) }
        }
    }

    // Faith: it scores nothing itself, but every color count reads its change (Player.colorsOf).
    @Serializable
    @SerialName("changeColor")
    data object ChangeColor : ScoringRule {
        override val asks = ChoiceShape.ColorChange

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue? = null
    }

    // Prepper: it scores nothing itself, but its choice picks the catastrophe the game ends on (FinishedGame.ending).
    @Serializable
    @SerialName("chooseCatastrophe")
    data object ChooseCatastrophe : ScoringRule {
        override val asks = ChoiceShape.Catastrophe

        override fun count(
            card: Trait,
            player: Player,
            game: FinishedGame,
        ): RuleValue? = null
    }

    // Denial: it scores nothing itself, but its choice exempts its player from the 3rd catastrophe's World's End.
    @Serializable
    @SerialName("ignoreCatastrophe")
    data object IgnoreCatastrophe : ScoringRule {
        override val asks = ChoiceShape.YesNo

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

enum class PlayerInput {
    Hand,
    GenePoolSize,
}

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

    data class MoreTraitsThanOpponents(
        val traits: Int,
        val mostOpponentTraits: Int,
    ) : Counted

    // null when the pile has fewer than 2 colors.
    data class LowestColorCount(
        val color: CardColor?,
    ) : Counted

    data object DominantsInHand : Counted

    data object ColorsInHand : Counted

    data object MissingColors : Counted

    // Grey Goo and Overpopulation: the player's traits against the most, or the fewest, of any player.
    data class TraitsAgainst(
        val traits: Int,
        val target: Int,
    ) : Counted

    // AI Takeover's non-dominant colorless traits, each worth `worth`.
    data class ColorlessTraitsWorth(
        val worth: Int,
    ) : Counted

    // Deus Ex Machina's drawn trait, which the app writes in the card language.
    data class DrawnTrait(
        val trait: Trait,
    ) : Counted

    data object IgnoredByDenial : Counted

    // The rule needs a choice or a Gene Pool size the player hasn't given, so it counts nothing and the app asks for it.
    data object ChoiceMissing : Counted
}

// A compass star's value is its count; a Drop of Life bonus may give a value apart from it.
data class RuleValue(
    val card: Trait,
    val count: Int,
    val counted: Counted,
    val value: Int = count,
)
