package dev.nycocado.atlas.card

import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.filterCompendium
import dev.nycocado.atlas.compendium.inSetsOf
import dev.nycocado.atlas.scoring.ScoringRule
import dev.nycocado.atlas.scoring.WorldsEndRule
import dev.nycocado.atlas.scoring.scoredSets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

// Checks the real card data of every set in assets/doomlings. Decoding is strict, so it also checks required fields.
class CardDataIntegrityTest {
    private val dir = CardAssets.dir
    private val json = CardAssets.cardsJson
    private val cards = decodeCards(json)

    // Every string in the data, any field and set, as card id to text. The fields of an effect count too.
    private val texts =
        Json.parseToJsonElement(json).jsonArray.flatMap { card ->
            val fields = card.jsonObject
            val id = fields.getValue("id").jsonPrimitive.content
            fields.values
                .flatMap { it as? JsonArray ?: listOf(it) }
                .flatMap { if (it is JsonObject) it.values else listOf(it) }
                .filter { it is JsonPrimitive && it.isString }
                .map { id to (it as JsonPrimitive).content }
        }

    private val effects = cards.filterIsInstance<NamedCard>().flatMap { card -> card.effects.map { card to it } }

    // CardFact.Tagged pairs Curious or Exotic with the card's one coral, fish or shell.
    @Test
    fun everyCuriousOrExoticTraitHasOneCoralFishOrShell() {
        val aquatic = setOf(TraitIcon.Coral, TraitIcon.Fish, TraitIcon.Shell)
        assertEquals(
            emptyList(),
            cards
                .filterIsInstance<Trait>()
                .filter {
                    (TraitIcon.Curious in it.icons || TraitIcon.Exotic in it.icons) &&
                        it.icons.count(aquatic::contains) != 1
                }.map { it.id },
        )
    }

    // A subspecies without a token would lose its symbol silently.
    @Test
    fun everySubspeciesHasAToken() {
        assertEquals(
            emptyList(),
            cards
                .filterIsInstance<Trait>()
                .flatMap { trait -> trait.subspecies.map { trait.id to it } }
                .filter { (_, name) -> CardFact.Subspecies(name).token == null }
                .map { (id, name) -> "$id: $name" },
        )
    }

    @Test
    fun everyEffectKindIsAllowedOnItsCardType() {
        assertEquals(
            emptyList(),
            effects.filter { (card, effect) -> effect.kind?.allowedOn(card) == false }.map { (card, effect) ->
                "${card.id}: ${effect.kind}"
            },
        )
    }

    // Only this way around: Sneaky prints the World's End icon without an effect of that kind.
    @Test
    fun everyTraitHasTheIconOfEachOfItsEffectKinds() {
        val iconOf =
            mapOf(
                EffectKind.Action to TraitIcon.Action,
                EffectKind.PlayWhen to TraitIcon.PlayWhen,
                EffectKind.WorldsEnd to TraitIcon.WorldsEnd,
            )
        assertEquals(
            emptyList(),
            cards.filterIsInstance<Trait>().flatMap { trait ->
                trait.effects
                    .mapNotNull { iconOf[it.kind] }
                    .filter { it !in trait.icons }
                    .map { "${trait.id}: $it" }
            },
        )
    }

    @Test
    fun everyTokenIsAKnownIcon() {
        val known =
            setOf(
                "action",
                "attachment",
                "drop-of-life",
                "worlds-end",
                "compass",
                "coral",
                "fish",
                "shell",
                "mythling",
                "dinoling",
                "techling",
                "deepling",
                "moonling",
                "glitterling",
            )
        val token = Regex("""\{([^}]*)}""")
        assertEquals(
            emptyList(),
            (
                effects.map { (card, effect) ->
                    card.id to effect.text
                } + CardAssets.translatedTexts
            ).flatMap { (where, text) ->
                token
                    .findAll(text)
                    .map { it.groupValues[1] }
                    .filter { it !in known }
                    .map { "$where: {$it}" }
            },
        )
    }

    // Each case is proved on a broken sample in InkMarksTest.
    @Test
    fun everyInkMarkIsWellFormed() {
        val texts = effects.map { (card, effect) -> card.id to effect.text } + CardAssets.translatedTexts
        assertEquals(
            emptyList(),
            texts.flatMap { (where, text) -> inkMarkProblems(text).map { "$where: $it" } },
        )
    }

    @Test
    fun noEffectTextHasAGenePoolLineOrALabelItShouldHaveAsAKind() {
        // A line of its own, unless it follows "receive:": "All players receive:\n+1 Gene Pool." is rules text.
        val genePoolLine = Regex("""(^|(?<!receive:)\n)[+-]\d+ Gene Pool\.?(\n|$)""")
        val labels =
            Regex(
                """^(Awesome Power|Pocket Objective|Rush|Mutate|Echo|Cloak|Adapt|Exchange|Buy|Collect|Bargain|""" +
                    """At World's End):""",
            )

        // "At World's End:" stays in the text of a Play When section or a label whose condition it is (Sneaky).
        fun Effect.hasLabel() =
            labels.find(text)?.let {
                it.groupValues[1] != "At World's End" ||
                    (kind != EffectKind.PlayWhen && kind?.labelOf == null)
            } ==
                true
        assertEquals(
            emptyList(),
            effects
                .filter { (_, effect) -> genePoolLine.containsMatchIn(effect.text) || effect.hasLabel() }
                .map { (card, effect) -> "${card.id}: ${effect.text.take(40)}" },
        )
    }

    @Test
    fun noWorldsEndSectionIsMidEffect() {
        // Super Sneaky prints "At World's End:" mid-text as the condition of its Play When section.
        val printed = setOf("overlush/traits/super-sneaky")
        assertEquals(
            emptyList(),
            effects
                .filter { (card, effect) ->
                    effect.kind != EffectKind.WorldsEnd &&
                        effect.text.indexOf("At World's End:") > 0 &&
                        card.id !in printed
                }.map { (card, _) -> card.id },
        )
    }

    @Test
    fun noEffectTextIsEmpty() {
        assertEquals(emptyList(), effects.filter { (_, effect) -> effect.text.isBlank() }.map { (card, _) -> card.id })
    }

    @Test
    fun idsAreUnique() {
        assertEquals(
            emptyList(),
            cards
                .groupBy { it.id }
                .filterValues { it.size > 1 }
                .keys
                .toList(),
        )
    }

    @Test
    fun everyCardHasItsImage() {
        assertEquals(emptyList(), cards.map { it.image }.filterNot { dir.resolve(it).isFile })
    }

    // The app packages card images as WebP (assets/doomlings/NOTICE.md). The JVM has no WebP reader, so this checks
    // the file header.
    @Test
    fun everyCardImageIsWebP() {
        assertEquals(
            emptyList(),
            cards
                .map { it.image }
                .filterNot { image ->
                    val header = dir.resolve(image).inputStream().use { it.readNBytes(12) }
                    header.size == 12 &&
                        header.copyOfRange(0, 4).decodeToString() == "RIFF" &&
                        header.copyOfRange(8, 12).decodeToString() == "WEBP"
                },
        )
    }

    // Card images share one size (about 541×757, assets/doomlings/NOTICE.md), so the cards line up in the app. Reads
    // the width from the WebP header: the JVM has no WebP reader and no dependency is worth adding for one number.
    // Every card image is extended WebP (VP8X), whose canvas width is 24 bits at byte 24, stored minus one.
    @Test
    fun everyCardImageHasTheStandardWidth() {
        fun widthOf(file: File): Int {
            val b = file.inputStream().use { it.readNBytes(30) }.map { it.toInt() and 0xFF }
            check(b.subList(12, 16).map { it.toChar() }.joinToString("") == "VP8X") { "$file is not extended WebP" }
            return (b[24] or (b[25] shl 8) or (b[26] shl 16)) + 1
        }
        assertEquals(
            emptyList(),
            cards.map { it.image to widthOf(dir.resolve(it.image)) }.filter { (_, width) -> width !in 540..541 },
        )
    }

    // Counts from the official rulesheet (docs/rules/classic.md), an independent source for the data.
    @Test
    fun classicHasTheRulesheetAgesAndCatastrophes() {
        val classic = cards.filter { it.set == "classic" }
        assertEquals(25, classic.filterIsInstance<Age>().size, "ages")
        assertEquals(15, classic.filterIsInstance<Catastrophe>().size, "catastrophes")
        assertEquals(1, classic.filterIsInstance<BirthOfLife>().size, "Birth of Life")
    }

    @Test
    fun filteringToClassicHidesTheExpansionKinds() {
        assertEquals(
            listOf(CardKind.Trait, CardKind.Age, CardKind.Catastrophe, CardKind.GenePool),
            cards.inSetsOf(CompendiumFilter(sets = setOf("classic"))).offeredKinds(),
        )
    }

    @Test
    fun filteringToOverlushShowsItsAgesInAges() {
        val ages = cards.filterCompendium(CompendiumFilter(CardKind.Age, sets = setOf("overlush")))
        assertEquals(28, ages.size)
        assertEquals(setOf("overlush"), ages.map { it.set }.toSet())
    }

    // Counts from the official rulesheet's transcription (assets/doomlings/rules/imaginary-ends.md): per subspecies,
    // "16X TRAITS // 2X DOMINANTS" (Deeplings, Glitterlings, Moonlings) and "9X TRAITS // 1X DOMINANT" (Fuzelings),
    // each with "2X AGES // 1X CATASTROPHE". The dominants come on top of the traits.
    @Test
    fun imaginaryEndsHasTheRulesheetTraitsAgesAndCatastrophes() {
        val ends = cards.filter { it.set == "imaginary-ends" }
        val traits = ends.filterIsInstance<Trait>()
        assertEquals(3 * 16 + 9, traits.count { !it.dominant }, "traits")
        assertEquals(3 * 2 + 1, traits.count { it.dominant }, "dominants")
        assertEquals(4 * 2, ends.filterIsInstance<Age>().size, "ages")
        assertEquals(4, ends.filterIsInstance<Catastrophe>().size, "catastrophes")
    }

    // An enabled card must open with something to read: its name, and its text on the types that always print one. A
    // Gene Pool prints neither.
    @Test
    fun everyEnabledCardHasAFace() {
        val sets = System.getProperty("enabled.sets")!!.split(",")
        val types = System.getProperty("enabled.types")!!.split(",")
        val enabled =
            Json
                .parseToJsonElement(json)
                .jsonArray
                .map { it.jsonObject }
                .filter {
                    it.getValue("set").jsonPrimitive.content in sets &&
                        it.getValue("type").jsonPrimitive.content in types
                }.map { it.getValue("id").jsonPrimitive.content }
                .toSet()
        assertEquals(
            emptyList(),
            cards
                .filter { it.id in enabled }
                .filterNot { card ->
                    val face = card.face()
                    when (card) {
                        is GenePool -> face.name == null && face.blocks.isEmpty()
                        is Trait -> !face.name.isNullOrBlank()
                        else -> !face.name.isNullOrBlank() && face.blocks.isNotEmpty()
                    }
                }.map { it.id },
        )
    }

    @Test
    fun everyTreasureHasAStory() {
        assertEquals(emptyList(), cards.filterIsInstance<Treasure>().filter { it.story.isEmpty() }.map { it.id })
    }

    @Test
    fun noTextStartsOrEndsWithWhitespace() {
        assertEquals(emptyList(), texts.filter { (_, text) -> text != text.trim() })
    }

    @Test
    fun noTextIsEmpty() {
        assertEquals(emptyList(), texts.filter { (_, text) -> text.isEmpty() })
    }

    // The data uses plain ' " and -, which players type, so search matches them.
    @Test
    fun noTypographicQuotesMinusSignsOrDashes() {
        val typographic = "\u2018\u2019\u201C\u201D\u2212\u2013" // ‘ ’ “ ” − –
        assertEquals(
            emptyList(),
            texts.filter { (_, text) -> text.any { it in typographic } },
        )
    }

    @Test
    fun noTextOpensMoreParenthesesThanItCloses() {
        assertEquals(
            emptyList(),
            (texts + CardAssets.translatedTexts)
                .filter { (_, text) -> text.count { it == '(' } > text.count { it == ')' } }
                .map { (where, text) -> "$where: $text" },
        )
    }

    // A flavor printed inside one pair of quotes is stored without that pair (Stygian), so the quotes left are
    // balanced. A story is checked whole: a speech may open in its first paragraph and close in its last (The Maliforms).
    @Test
    fun noTextHasAnOddNumberOfQuotes() {
        val english =
            CardAssets.cardsByFolder.values.flatten().flatMap { card ->
                val id = card.getValue("id").jsonPrimitive.content
                card.flatMap { (field, value) ->
                    if (field == "story") {
                        listOf(id to value.jsonArray.joinToString("\n") { it.jsonPrimitive.content })
                    } else {
                        (value as? JsonArray ?: listOf(value))
                            .flatMap { if (it is JsonObject) it.values else listOf(it) }
                            .filter { it is JsonPrimitive && it.isString }
                            .map { id to (it as JsonPrimitive).content }
                    }
                }
            }
        val translated =
            CardAssets.translationFiles.flatMap { file ->
                CardAssets.translationsOf(file).flatMap { (id, fields) ->
                    fields.flatMap { (field, values) ->
                        val where = "${file.relativeTo(dir).path} $id"
                        if (field == "story") listOf(where to values.joinToString("\n")) else values.map { where to it }
                    }
                }
            }
        assertEquals(
            emptyList(),
            (english + translated)
                .filter { (_, text) -> text.count { it == '"' } % 2 != 0 }
                .map { (where, text) -> "$where: $text" },
        )
    }

    @Test
    fun noTextHasABlankLine() {
        val blankLine = Regex("""\n\s*\n""")
        assertEquals(
            emptyList(),
            (texts + CardAssets.translatedTexts)
                .filter { (_, text) -> blankLine.containsMatchIn(text) }
                .map { (where, text) -> "$where: $text" },
        )
    }

    @Test
    fun noTraitRepeatsAColor() {
        assertEquals(
            emptyList(),
            cards.filterIsInstance<Trait>().filter { it.colors.size != it.colors.toSet().size }.map { it.id },
        )
    }

    @Test
    fun everyCardIsInItsSetFolder() {
        assertEquals(
            emptyList(),
            CardAssets.cardsByFolder.flatMap { (folder, cards) ->
                cards
                    .map { it.getValue("set").jsonPrimitive.content to it.getValue("id").jsonPrimitive.content }
                    .filter { (set, id) -> set != folder || !id.startsWith("$folder/") }
                    .map { (_, id) -> "$folder: $id" }
            },
        )
    }

    // Each set keeps its images in its own folder (assets/doomlings/NOTICE.md).
    @Test
    fun everyImageIsInsideItsSetFolder() {
        assertEquals(
            emptyList(),
            cards.filterNot { dir.resolve(it.image).normalize().startsWith(dir.resolve(it.set)) }.map { it.id },
        )
    }

    @Test
    fun everySetFolderDescribesItselfInASetJson() {
        CardAssets.cardsByFolder.keys.forEach { folder ->
            val set = Json.decodeFromString<CardSet>(dir.resolve(folder).resolve("set.json").readText())
            assertEquals(folder, set.id)
        }
    }

    // Decoding the whole data fails too, but this names each card whose rule calls a missing function or gives it a
    // bad parameter.
    @Test
    fun everyScoringRuleCallsAKnownFunctionWithValidParameters() {
        assertEquals(
            emptyList(),
            CardAssets.cardsByFolder.values.flatten().mapNotNull { card ->
                val rule = card["scoring"] ?: return@mapNotNull null
                runCatching {
                    when (card.getValue("type").jsonPrimitive.content) {
                        "catastrophe" -> Json.decodeFromJsonElement<WorldsEndRule>(rule)
                        else -> Json.decodeFromJsonElement<ScoringRule>(rule)
                    }
                }.exceptionOrNull()
                    ?.let { "${card.getValue("id").jsonPrimitive.content}: ${it.message}" }
            },
        )
    }

    @Test
    fun everyCompassStarOfAScoredSetHasAScoringRule() {
        assertEquals(
            emptyList(),
            cards
                .filterIsInstance<Trait>()
                .filter { it.set in scoredSets && it.points == null && it.scoring == null }
                .map { it.id },
        )
    }

    // Without its rule, a card that changes the score does nothing to it, in silence. A new card either gets its rule or
    // is read and listed here.
    @Test
    fun everyCardOfAScoredSetThatCouldChangeTheScoreHasAScoringRuleOrScoresNothing() {
        assertEquals(scoresNothing, couldScoreWithoutARule(cards))
    }

    // One for each way in. The two found by their icon lose their effects too, which would find them as well.
    @Test
    fun aCardThatLostItsRuleIsFound() {
        val withoutARule =
            listOf(
                trait("classic/traits/tiny").copy(scoring = null, effects = emptyList()),
                trait("classic/traits/prepper").copy(scoring = null, effects = emptyList()),
                trait("classic/traits/denial").copy(scoring = null),
                cards.filterIsInstance<Catastrophe>().single { it.id == "classic/catastrophes/ice-age" }.copy(
                    scoring = null,
                ),
            )

        assertEquals(emptyList(), withoutARule.map { it.id } - couldScoreWithoutARule(withoutARule))
    }

    private fun trait(id: String) = cards.filterIsInstance<Trait>().single { it.id == id }

    private val scoresNothing =
        setOf(
            // Their World's End moves cards, which the table resolves before the game is entered.
            "classic/catastrophes/glacial-meltdown",
            "classic/catastrophes/mass-extinction",
            "classic/catastrophes/mega-tsunami",
            "classic/catastrophes/nuclear-winter",
            "classic/catastrophes/pulse-event",
            "classic/catastrophes/the-four-horsemen",
            "classic/traits/eloquence",
            "classic/traits/hyper-intelligence",
            "classic/traits/sneaky",
            // A requirement to play them.
            "classic/traits/delicious",
            "classic/traits/heroic",
            "classic/traits/morality",
            "classic/traits/retractable-claws",
            // What they do is done by the time the piles are entered, after World's End.
            "classic/traits/echolocation",
            "classic/traits/endurance",
            "classic/traits/optimistic-nihilism",
            "classic/traits/regenerative-tissue",
            "classic/traits/self-replicating",
            "classic/traits/super-spreader",
            "classic/traits/vampirism",
        )

    private fun couldScoreWithoutARule(cards: List<Card>): Set<String> =
        cards
            .filter { it.set in scoredSets }
            .filter {
                when (it) {
                    is Trait -> it.scoring == null && it.couldScore
                    is Catastrophe -> it.scoring == null
                    else -> false
                }
            }.map { it.id }
            .toSet()

    private val Trait.couldScore: Boolean
        get() =
            TraitIcon.DropOfLife in icons ||
                TraitIcon.WorldsEnd in icons ||
                effects.any { it.kind != EffectKind.Action && it.kind != EffectKind.PlayWhen }
}
