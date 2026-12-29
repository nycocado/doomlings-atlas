package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardLookup
import dev.nycocado.atlas.card.CardsInLanguage
import dev.nycocado.atlas.card.NamedCard

// The cards of the previews of the Piles step, for each score there to be the rules' own.

internal val SampleCards by lazy { CardsInLanguage(CardLanguage.English, CardLibrary.decode(SAMPLE_CARDS)) }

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

// Verbatim from assets/doomlings/classic/cards.json, without the flavor.
private const val SAMPLE_CARDS = """[
    {"id": "classic/traits/adorable", "type": "trait", "set": "classic", "name": "Adorable", "flavor": null,
     "effects": [], "genePool": null, "points": 4, "colors": ["purple"], "dominant": false, "subspecies": [],
     "icons": [], "image": "classic/traits/adorable.webp"},
    {"id": "classic/traits/antlers", "type": "trait", "set": "classic", "name": "Antlers", "flavor": null,
     "effects": [], "genePool": null, "points": 3, "colors": ["red"], "dominant": false, "subspecies": [],
     "icons": [], "image": "classic/traits/antlers.webp"},
    {"id": "classic/traits/heat-vision", "type": "trait", "set": "classic", "name": "Heat Vision",
     "flavor": null,
     "effects": [{"text": "+1 for each [red]red[/red] trait in your trait pile.\n(Including this one.)"}],
     "genePool": null, "points": -1, "colors": ["red"], "dominant": false, "subspecies": [],
     "icons": ["drop-of-life"], "image": "classic/traits/heat-vision.webp", "scoring": {"fn": "traitsOfColor",
     "color": "red"}},
    {"id": "classic/traits/scutes", "type": "trait", "set": "classic", "name": "Scutes", "flavor": null,
     "effects": [{"kind": "action", "text": "Give an opponent 1 trait from your trait pile."}],
     "genePool": null, "points": 3, "colors": ["blue"], "dominant": false, "subspecies": [],
     "icons": ["action"], "image": "classic/traits/scutes.webp"},
    {"id": "classic/traits/flight", "type": "trait", "set": "classic", "name": "Flight", "flavor": null,
     "effects": [{"kind": "action", "text": "Swap hands with an opponent."}], "genePool": null, "points": 2,
     "colors": ["blue"], "dominant": false, "subspecies": [], "icons": ["action"],
     "image": "classic/traits/flight.webp"},
    {"id": "classic/traits/appealing", "type": "trait", "set": "classic", "name": "Appealing",
     "flavor": null, "effects": [], "genePool": null, "points": 3, "colors": ["green"], "dominant": false,
     "subspecies": [], "icons": [], "image": "classic/traits/appealing.webp"},
    {"id": "classic/traits/immunity", "type": "trait", "set": "classic", "name": "Immunity", "flavor": null,
     "effects": [{"text": "+2 for each trait with a negative face value in your trait pile."}],
     "genePool": null, "points": 4, "colors": ["blue"], "dominant": true, "subspecies": [],
     "icons": ["drop-of-life"], "image": "classic/traits/immunity.webp",
     "scoring": {"fn": "negativeFaceValues", "each": 2}},
    {"id": "classic/traits/sentience", "type": "trait", "set": "classic", "name": "Sentience",
     "flavor": null, "effects": [{"kind": "worlds-end",
     "text": "[rainbow]Choose a color.[/rainbow]\n+1 for all traits of that color in your trait pile."}],
     "genePool": null, "points": 2, "colors": ["red"], "dominant": true, "subspecies": [],
     "icons": ["drop-of-life", "worlds-end"], "image": "classic/traits/sentience.webp",
     "scoring": {"fn": "chosenColor"}},
    {"id": "classic/traits/altruistic", "type": "trait", "set": "classic", "name": "Altruistic",
     "flavor": null, "effects": [{"text": "Value is equal to the size of your Gene Pool."}], "genePool": null,
     "points": null, "colors": [], "dominant": false, "subspecies": [], "icons": ["drop-of-life"],
     "image": "classic/traits/altruistic.webp", "scoring": {"fn": "genePoolSize"}},
    {"id": "classic/traits/prepper", "type": "trait", "set": "classic", "name": "Prepper", "flavor": null,
     "effects": [{"kind": "worlds-end",
     "text": "Choose a World's End effect from the 3 catastrophes played for players to end on."}],
     "genePool": null, "points": 2, "colors": [], "dominant": false, "subspecies": [],
     "icons": ["worlds-end"], "image": "classic/traits/prepper.webp", "scoring": {"fn": "chooseCatastrophe"}},
    {"id": "classic/traits/fortunate", "type": "trait", "set": "classic", "name": "Fortunate",
     "flavor": null, "effects": [{"text": "Value is equal to the number of cards in your hand."}],
     "genePool": null, "points": null, "colors": ["green"], "dominant": false, "subspecies": [],
     "icons": ["drop-of-life"], "image": "classic/traits/fortunate.webp", "scoring": {"fn": "handSize"}},
    {"id": "classic/traits/mindful", "type": "trait", "set": "classic", "name": "Mindful", "flavor": null,
     "effects": [{"text": "+1 for each [colorless]colorless[/colorless] trait in your trait pile.\n(Including this one.)"}],
     "genePool": null, "points": 0, "colors": [], "dominant": false, "subspecies": [],
     "icons": ["drop-of-life"], "image": "classic/traits/mindful.webp", "scoring": {"fn": "traitsOfColor",
     "color": null}},
    {"id": "classic/traits/faith", "type": "trait", "set": "classic", "name": "Faith", "flavor": null,
     "effects": [{"kind": "worlds-end",
     "text": "You may change all of your traits of 1 [rainbow]color[/rainbow] to 1 alternative [rainbow]color[/rainbow]."}],
     "genePool": null, "points": 4, "colors": [], "dominant": true, "subspecies": [], "icons": ["worlds-end"],
     "image": "classic/traits/faith.webp", "scoring": {"fn": "changeColor"}},
    {"id": "classic/traits/denial", "type": "trait", "set": "classic", "name": "Denial", "flavor": null,
     "effects": [{"text": "Ignore the next catastrophe. Warning: You cannot ignore The Four Horsemen."}],
     "genePool": null, "points": 4, "colors": [], "dominant": true, "subspecies": [], "icons": [],
     "image": "classic/traits/denial.webp", "scoring": {"fn": "ignoreCatastrophe"}},
    {"id": "classic/traits/viral", "type": "trait", "set": "classic", "name": "Viral", "flavor": null,
     "effects": [{"kind": "worlds-end",
     "text": "[rainbow]Choose a color.[/rainbow]\nOpponents receive -1 for each trait of that color in their trait pile."}],
     "genePool": null, "points": 2, "colors": ["purple"], "dominant": true, "subspecies": [],
     "icons": ["drop-of-life", "worlds-end"], "image": "classic/traits/viral.webp",
     "scoring": {"fn": "opponentsChosenColor", "each": -1}},
    {"id": "classic/traits/teeth", "type": "trait", "set": "classic", "name": "Teeth", "flavor": null,
     "effects": [], "genePool": 1, "points": 1, "colors": ["purple"], "dominant": false, "subspecies": [],
     "icons": [], "image": "classic/traits/teeth.webp"},
    {"id": "classic/traits/gills", "type": "trait", "set": "classic", "name": "Gills", "flavor": null,
     "effects": [], "genePool": null, "points": 1, "colors": ["blue"], "dominant": false, "subspecies": [],
     "icons": [], "image": "classic/traits/gills.webp"},
    {"id": "classic/traits/bark", "type": "trait", "set": "classic", "name": "Bark", "flavor": null,
     "effects": [], "genePool": null, "points": 2, "colors": ["green"], "dominant": false, "subspecies": [],
     "icons": [], "image": "classic/traits/bark.webp"},
    {"id": "classic/traits/regenerative-tissue", "type": "trait", "set": "classic",
     "name": "Regenerative Tissue", "flavor": null,
     "effects": [{"text": "Anytime you discard a trait from your trait pile,\n[small](including this one),[/small]\ndraw 1. Play it immediately.\n[small](Unless restricted.)[/small]\n[small]Ignore actions ({action}).[/small]"}],
     "genePool": null, "points": 0, "colors": ["blue"], "dominant": false, "subspecies": [], "icons": [],
     "image": "classic/traits/regenerative-tissue.webp"},
    {"id": "classic/traits/brute-strength", "type": "trait", "set": "classic", "name": "Brute Strength",
     "flavor": null, "effects": [], "genePool": -1, "points": 4, "colors": ["red"], "dominant": false,
     "subspecies": [], "icons": [], "image": "classic/traits/brute-strength.webp"},
    {"id": "classic/traits/quick", "type": "trait", "set": "classic", "name": "Quick", "flavor": null,
     "effects": [], "genePool": null, "points": 2, "colors": ["red"], "dominant": false, "subspecies": [],
     "icons": [], "image": "classic/traits/quick.webp"},
    {"id": "classic/catastrophes/ice-age", "type": "catastrophe", "set": "classic", "name": "Ice Age",
     "effects": [{"text": "Discard 1 card from your hand for every red trait in your trait pile."}, {"kind": "worlds-end",
     "text": "-1 for every red trait in your trait pile."}], "genePool": -1,
     "image": "classic/catastrophes/ice-age.webp", "scoring": {"fn": "traitsOfColor", "color": "red",
     "each": -1}},
    {"id": "classic/catastrophes/grey-goo", "type": "catastrophe", "set": "classic", "name": "Grey Goo",
     "effects": [{"text": "Discard your hand and stabilize."}, {"kind": "worlds-end",
     "text": "-5 points to the player(s) with the most traits in their trait pile."}], "genePool": 0,
     "image": "classic/catastrophes/grey-goo.webp", "scoring": {"fn": "mostTraits", "points": -5}},
    {"id": "classic/catastrophes/the-big-one", "type": "catastrophe", "set": "classic",
     "name": "The Big One",
     "effects": [{"text": "Give 1 card from your hand to the opponent(s) on your left and right."}, {"kind": "worlds-end",
     "text": "-2 to your score for each color missing from your trait pile."}], "genePool": -1,
     "image": "classic/catastrophes/the-big-one.webp", "scoring": {"fn": "missingColors", "each": -2}},
    {"id": "classic/catastrophes/deus-ex-machina", "type": "catastrophe", "set": "classic",
     "name": "Deus Ex Machina", "effects": [{"text": "Stabilize.\nCrisis averted."}, {"kind": "worlds-end",
     "text": "Draw a card. Add its face value to your final score (+5 max). Then discard it."}],
     "genePool": 0, "image": "classic/catastrophes/deus-ex-machina.webp", "scoring": {"fn": "drawnTrait",
     "max": 5}},
    {"id": "classic/catastrophes/ai-takeover", "type": "catastrophe", "set": "classic",
     "name": "AI Takeover",
     "effects": [{"text": "Discard all but 1 card from your hand."}, {"kind": "worlds-end",
     "text": "Each colorless trait is now worth 2. Ignore all colorless trait effects.\n(Excluding dominants.)"}],
     "genePool": -1, "image": "classic/catastrophes/ai-takeover.webp", "scoring": {"fn": "colorlessWorth",
     "worth": 2}}
]"""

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
