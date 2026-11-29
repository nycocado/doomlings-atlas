package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

// A catastrophe's `scoring` entry in the card data (ADR 0005), as ScoringRule is a trait's. A catastrophe whose World's
// End only discards has none: the table resolved it.
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("fn")
sealed interface WorldsEndRule {
    val needs: Set<PlayerInput> get() = emptySet()

    fun count(
        catastrophe: Catastrophe,
        player: Player,
        game: FinishedGame,
    ): WorldsEndValue

    // A trait the World's End scores in place of its face value and scoring rule.
    fun replaces(
        trait: Trait,
        player: Player,
    ): Boolean = false

    @Serializable
    @SerialName("traitsOfColor")
    data class TraitsOfColor(
        val color: CardColor,
        val each: Int,
    ) : WorldsEndRule {
        override fun count(
            catastrophe: Catastrophe,
            player: Player,
            game: FinishedGame,
        ) = player.traitsOf(color).let { WorldsEndValue(catastrophe, it, Counted.TraitsOfColor(color), it * each) }
    }

    @Serializable
    @SerialName("missingColors")
    data class MissingColors(
        val each: Int,
    ) : WorldsEndRule {
        override fun count(
            catastrophe: Catastrophe,
            player: Player,
            game: FinishedGame,
        ) = CardColor.entries.count { player.traitsOf(it) == 0 }.let {
            WorldsEndValue(catastrophe, it, Counted.MissingColors, it * each)
        }
    }

    // The count is 1 for each player tied for the most traits.
    @Serializable
    @SerialName("mostTraits")
    data class MostTraits(
        val points: Int,
    ) : WorldsEndRule {
        override fun count(
            catastrophe: Catastrophe,
            player: Player,
            game: FinishedGame,
        ): WorldsEndValue {
            val most = game.players.maxOf { it.pile.size }
            val hit = player.pile.size == most
            return WorldsEndValue(
                catastrophe,
                if (hit) 1 else 0,
                Counted.MostTraits(player.pile.size, most),
                if (hit) points else 0,
            )
        }
    }

    // The count is 1 for each player tied for the fewest traits.
    @Serializable
    @SerialName("fewestTraits")
    data class FewestTraits(
        val points: Int,
    ) : WorldsEndRule {
        override fun count(
            catastrophe: Catastrophe,
            player: Player,
            game: FinishedGame,
        ): WorldsEndValue {
            val fewest = game.players.minOf { it.pile.size }
            val hit = player.pile.size == fewest
            return WorldsEndValue(
                catastrophe,
                if (hit) 1 else 0,
                Counted.FewestTraits(player.pile.size, fewest),
                if (hit) points else 0,
            )
        }
    }

    // AI Takeover: the "(Excluding dominants.)" of its text keeps Denial, Faith and Optimistic Nihilism as they are.
    @Serializable
    @SerialName("colorlessWorth")
    data class ColorlessWorth(
        val worth: Int,
    ) : WorldsEndRule {
        override fun replaces(
            trait: Trait,
            player: Player,
        ) = !trait.dominant && player.colorsOf(trait).isEmpty()

        override fun count(
            catastrophe: Catastrophe,
            player: Player,
            game: FinishedGame,
        ) = player.pile.count { replaces(it, player) }.let {
            WorldsEndValue(catastrophe, it, Counted.ColorlessTraitsWorth(worth), it * worth)
        }
    }

    // Deus Ex Machina: the count is the drawn trait's face value, a compass star's 0; only a positive value is capped.
    @Serializable
    @SerialName("drawnTrait")
    data class DrawnTrait(
        val max: Int,
    ) : WorldsEndRule {
        override val needs = setOf(PlayerInput.DrawnTrait)

        override fun count(
            catastrophe: Catastrophe,
            player: Player,
            game: FinishedGame,
        ) = player.choices.drawnTrait?.let {
            WorldsEndValue(catastrophe, it.faceValue, Counted.DrawnTrait(it), minOf(it.faceValue, max))
        } ?: WorldsEndValue(catastrophe, 0, Counted.ChoiceMissing, 0)
    }
}

data class WorldsEndValue(
    val catastrophe: Catastrophe,
    val count: Int,
    val counted: Counted,
    val value: Int = count,
)
