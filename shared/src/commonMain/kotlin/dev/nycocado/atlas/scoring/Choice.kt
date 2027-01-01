package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

// The shape of the answer to what a card asks its player (ADR 0018). The screen draws a question by its shape, so a new
// card that asks needs only a rule that names one of these.
enum class ChoiceShape {
    Color,
    ColorChange,

    // One of the game's 3.
    Catastrophe,

    // Drawn, so out of every pile and hand.
    Trait,
    YesNo,
    Count,
}

// What a player answered to one card, with the cards it names.
sealed interface Choice {
    @Serializable
    @SerialName("color")
    data class Color(
        val color: CardColor,
    ) : Choice,
        SavedChoice

    // Every trait of `from` in the player's pile becomes `to`.
    @Serializable
    @SerialName("colorChange")
    data class ColorChange(
        val from: CardColor,
        val to: CardColor,
    ) : Choice,
        SavedChoice {
        init {
            require(from != to) { "a color changes to another one" }
        }
    }

    data class OfCatastrophe(
        val catastrophe: Catastrophe,
    ) : Choice

    data class OfTrait(
        val trait: Trait,
    ) : Choice

    @Serializable
    @SerialName("yesNo")
    data class YesNo(
        val yes: Boolean,
    ) : Choice,
        SavedChoice

    @Serializable
    @SerialName("count")
    data class Count(
        val count: Int,
    ) : Choice,
        SavedChoice
}

// A Choice as the saved game keeps it, its cards by id.
@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("shape")
sealed interface SavedChoice {
    @Serializable
    @SerialName("catastrophe")
    data class OfCatastrophe(
        val id: String,
    ) : SavedChoice

    @Serializable
    @SerialName("trait")
    data class OfTrait(
        val id: String,
    ) : SavedChoice
}
