package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.NamedCard

// The cards of the previews of the Piles step, for each score there to be the rules' own. Only the debug
// build has them.

internal val SampleCards by lazy { CardsInLanguage(CardLanguage.English, CardLibrary.decode(PreviewCards)) }

internal fun sampleCard(id: String) = (SampleCards.library.lookup(id) as CardLookup.Found).card as NamedCard

internal fun sampleTrait(key: String) = "classic/traits/$key"

internal fun sampleCatastrophe(key: String) = "classic/catastrophes/$key"

internal fun sampleDetails(id: String) = SampleCards.details(sampleCard(id))

// As that player's pile, and the ones given to the others in the order they sit.
internal fun samplePiles(
    players: List<PlayerEntry>,
    catastrophes: List<String?>,
    vararg piles: SavedPlayer.() -> SavedPlayer,
): List<PlayerPile> =
    SavedGame(
        players.mapIndexed { i, it -> piles.getOrNull(i)?.invoke(it.player) ?: it.player },
        catastrophes.map { it?.let(::sampleCatastrophe) },
        nextPlayerId = players.size,
    ).entered(SampleCards.library).piles(SampleCards).zip(players) { pile, entry -> pile.copy(entry = entry) }

internal fun traits(keys: String) = keys.split(' ').map(::sampleTrait)

internal val SampleGame = listOf("ice-age", "grey-goo", "the-big-one")

private val BrunosPile: SavedPlayer.() -> SavedPlayer =
    { copy(pile = traits("brute-strength quick mindful teeth gills")) }

private val CarlasPile: SavedPlayer.() -> SavedPlayer = { copy(pile = traits("bark")) }

internal val PlainSample =
    samplePiles(
        SamplePlayers.take(3),
        SampleGame,
        { copy(pile = traits("adorable antlers heat-vision scutes flight appealing immunity")) },
        BrunosPile,
        CarlasPile,
    )

// With an answer given, one missing and the hand asked for.
internal val MissingSample =
    samplePiles(
        SamplePlayers.take(3),
        SampleGame,
        {
            copy(
                pile = traits("adorable antlers heat-vision scutes flight appealing immunity sentience altruistic"),
                genePoolSize = 6,
            )
        },
        BrunosPile,
        CarlasPile,
    )

// As much as a pile asks, all of it answered but one.
internal val FullSample =
    samplePiles(
        SamplePlayers.take(3),
        SampleGame,
        {
            copy(
                pile =
                    traits(
                        "sentience adorable antlers heat-vision faith scutes altruistic flight prepper appealing " +
                            "viral fortunate denial regenerative-tissue",
                    ),
                hand = traits("teeth gills bark"),
                genePoolSize = 6,
                choices = mapOf(sampleTrait("prepper") to SavedChoice.OfCatastrophe(sampleCatastrophe("ice-age"))),
            )
        },
        { copy(pile = traits("brute-strength quick mindful")) },
    )

internal val SixPilesSample =
    samplePiles(
        LongNamedPlayers,
        SampleGame,
        { copy(pile = traits("adorable antlers")) },
        { copy(pile = traits("viral quick")) },
        { copy(pile = traits("brute-strength scutes appealing")) },
        { copy(pile = traits("mindful teeth gills")) },
        { copy(pile = traits("heat-vision immunity")) },
    )

internal val NoPilesActions =
    PilesActions({}, { _, _ -> }, { _, _, _ -> }, { _, _ -> }, { _, _ -> }, { SampleCards.details(it) })
