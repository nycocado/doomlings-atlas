package dev.nycocado.atlas.card

// What a card shows, decided once for the card detail, the compendium's card thumb and its search.
data class CardFace(
    // null for a Gene Pool, which prints no name.
    val name: String?,
    val facts: List<CardFact>,
    // null for a compass star and for cards without one.
    val faceValue: Int?,
    // The card detail's blocks in order; none when the card has no story, text, flavor or Gene Pool.
    val blocks: List<CardBlock>,
    // The words of each effect in order, without tokens, ink or small marks.
    val effects: List<String>,
) {
    // What the compendium search matches.
    val searchable: List<String>
        get() = listOfNotNull(name) + effects + facts.filterIsInstance<CardFact.Subspecies>().map { it.name }

    // Empty for cards without color; null stands for colorless.
    val colors: List<CardColor?> get() = facts.filterIsInstance<CardFact.Color>().map { it.color }
}

// The card detail's pills, in their order.
sealed interface CardFact {
    // null stands for colorless.
    data class Color(
        val color: CardColor?,
    ) : CardFact

    data class Kind(
        val kind: CardKind,
    ) : CardFact

    data object Dominant : CardFact

    data class Icon(
        val icon: TraitIcon,
    ) : CardFact

    // Curious or Exotic and the coral, fish or shell it qualifies, which the card prints as one tag.
    data class Tagged(
        val qualifier: TagQualifier,
        val subject: TagSubject,
    ) : CardFact

    data class Subspecies(
        val name: String,
    ) : CardFact {
        // The token the effect text writes this subspecies with, null for a name without one.
        val token: Token?
            get() = subspeciesTokens.firstOrNull { it.code == name.lowercase() }
    }
}

enum class TagQualifier { Curious, Exotic }

enum class TagSubject { Coral, Fish, Shell }

private val TraitIcon.qualifier: TagQualifier?
    get() =
        when (this) {
            TraitIcon.Curious -> TagQualifier.Curious
            TraitIcon.Exotic -> TagQualifier.Exotic
            else -> null
        }

private val TraitIcon.subject: TagSubject?
    get() =
        when (this) {
            TraitIcon.Coral -> TagSubject.Coral
            TraitIcon.Fish -> TagSubject.Fish
            TraitIcon.Shell -> TagSubject.Shell
            else -> null
        }

// The tag takes the qualifier's place, and its subject leaves its own. Without both, the card data test's concern, each
// icon stays its own fact.
private fun Trait.iconFacts(): List<CardFact> {
    val qualifier = icons.firstNotNullOfOrNull { it.qualifier }
    val subject = icons.firstNotNullOfOrNull { it.subject }
    if (qualifier == null || subject == null) return icons.map(CardFact::Icon)
    return icons.mapNotNull {
        when {
            it.qualifier != null -> CardFact.Tagged(qualifier, subject)
            it.subject != null -> null
            else -> CardFact.Icon(it)
        }
    }
}

// One block of the card detail's text: a Treasure's story, the Gene Pool, an effect or a Trinket's Value, in that order.
// The app writes the numbers and the kind's name in the card language.
data class CardBlock(
    // null for the block of a card with only a flavor.
    val content: BlockContent?,
    // The last block's flavor.
    val flavor: String? = null,
    // The block the card detail hangs the card language selector on.
    val selector: Boolean = false,
)

sealed interface BlockContent {
    // A Treasure's story, one text per paragraph.
    data class Story(
        val paragraphs: List<String>,
    ) : BlockContent

    data class GenePool(
        val genePool: Int,
    ) : BlockContent

    // No kind is a plain effect.
    data class Effect(
        val kind: EffectKind?,
        val text: List<TextPart>,
        // The ink the whole effect is printed in, its heading too; null for the normal text color.
        val ink: Ink? = null,
    ) : BlockContent

    data class Value(
        val value: Int,
    ) : BlockContent
}

// small for the parts of a `[small]` span, printed in small type.
sealed interface TextPart {
    val small: Boolean

    // null for words without an ink.
    data class Words(
        val text: String,
        val ink: Ink? = null,
        override val small: Boolean = false,
    ) : TextPart

    data class Icon(
        val token: Token,
        override val small: Boolean = false,
    ) : TextPart
}

// The tokens of the card data, by the name in braces.
enum class Token(
    val code: String,
) {
    Action("action"),
    Attachment("attachment"),
    DropOfLife("drop-of-life"),
    WorldsEnd("worlds-end"),
    Compass("compass"),
    Coral("coral"),
    Fish("fish"),
    Shell("shell"),
    Mythling("mythling"),
    Dinoling("dinoling"),
    Techling("techling"),
    Deepling("deepling"),
    Moonling("moonling"),
    Glitterling("glitterling"),
}

private val subspeciesTokens =
    listOf(Token.Mythling, Token.Dinoling, Token.Techling, Token.Deepling, Token.Moonling, Token.Glitterling)

// The inks an effect's text is printed in: a span's, by the name in brackets (`[red]red[/red]`), or a whole effect's,
// from its kind.
enum class Ink(
    val code: String,
) {
    Red("red"),
    Blue("blue"),
    Green("green"),
    Purple("purple"),
    Colorless("colorless"),
    Rainbow("rainbow"),
    Yellow("yellow"),
    Wonder("wonder"),
}

// The closing brace is escaped too: Android's ICU regex rejects a lone "}", which the JVM's accepts.
private val braces = Regex("""\{([^}]*)\}""")

// A small span is read before the inks: it may hold ink spans, which then keep its small type. The card data test rules
// out a small span nested in itself or crossing an ink span.
private val smallSpan = Regex("""\[small\]([\s\S]*?)\[/small\]""")

// A span runs to the closing mark of its own ink; the card data test rules out nested and unclosed spans.
private val inkedSpan = Regex("""\[([^\]/]*)\]([\s\S]*?)\[/\1\]""")

private fun parts(
    text: String,
    effectInk: Ink?,
): List<TextPart> =
    buildList {
        var at = 0
        for (match in smallSpan.findAll(text)) {
            addAll(inkParts(text.substring(at, match.range.first), effectInk, small = false))
            addAll(inkParts(match.groupValues[1], effectInk, small = true))
            at = match.range.last + 1
        }
        addAll(inkParts(text.substring(at), effectInk, small = false))
    }

// An unknown ink or token stays as written; the card data test rules them out. Unmarked words are in the effect's ink,
// and a span's own ink wins over it.
private fun inkParts(
    text: String,
    effectInk: Ink?,
    small: Boolean,
): List<TextPart> =
    buildList {
        var at = 0
        for (match in inkedSpan.findAll(text)) {
            val ink = Ink.entries.find { it.code == match.groupValues[1] } ?: continue
            addAll(tokenParts(text.substring(at, match.range.first), effectInk, small))
            addAll(tokenParts(match.groupValues[2], ink, small))
            at = match.range.last + 1
        }
        addAll(tokenParts(text.substring(at), effectInk, small))
    }

private fun tokenParts(
    text: String,
    ink: Ink?,
    small: Boolean,
): List<TextPart> =
    buildList {
        var at = 0
        for (match in braces.findAll(text)) {
            val token = Token.entries.find { it.code == match.groupValues[1] } ?: continue
            if (match.range.first > at) add(TextPart.Words(text.substring(at, match.range.first), ink, small))
            add(TextPart.Icon(token, small))
            at = match.range.last + 1
        }
        if (at < text.length) add(TextPart.Words(text.substring(at), ink, small))
    }

private val token = Regex("""\s*\(\{[^}]*\}\)|\{[^}]*\}""")

private val inkMark = Regex("""\[/?[^\]/]*\]""")

// The words of an effect: a token is an icon, not a word to search for, and an ink or small mark only styles its words.
// A parenthesized token goes with its parentheses and the space before them.
fun plainText(text: String) = text.replace(token, "").replace(inkMark, "")

fun Card.face(): CardFace =
    when (this) {
        is NamedCard -> face(name, effects, flavor, genePool, (this as? Treasure)?.story.orEmpty())
        is GenePool -> CardFace(null, listOf(CardFact.Kind(kind)), null, emptyList(), emptyList())
    }

// Each translated text takes the kind of the card's effect at its place. zip drops effects past the shorter list: the
// translation data test keeps the counts equal.
internal fun NamedCard.face(text: CardText): CardFace =
    face(
        text.name,
        effects.zip(text.effects) { effect, translated -> effect.copy(text = translated) },
        text.flavor,
        genePool,
        text.story,
    )

private fun NamedCard.face(
    name: String,
    effects: List<Effect>,
    flavor: String?,
    genePool: Int?,
    story: List<String>,
): CardFace {
    val trait = this as? Trait
    val blocks = blocks(effects, flavor, genePool, story)
    return CardFace(
        name,
        buildList {
            trait?.colorsOrColorless?.forEach { add(CardFact.Color(it)) }
            add(CardFact.Kind(kind))
            if (trait?.dominant == true) add(CardFact.Dominant)
            trait?.iconFacts()?.let(::addAll)
            trait?.subspecies?.forEach { add(CardFact.Subspecies(it)) }
        },
        trait?.points,
        blocks,
        effects.map { plainText(it.text) },
    )
}

internal fun NamedCard.blocks(
    effects: List<Effect>,
    flavor: String?,
    genePool: Int?,
    story: List<String> = emptyList(),
): List<CardBlock> {
    val contents =
        listOfNotNull(story.takeIf { it.isNotEmpty() }?.let(BlockContent::Story)) +
            listOfNotNull(genePool?.let(BlockContent::GenePool)) +
            effects.map { effect ->
                val ink = effectInk(effect.kind)
                BlockContent.Effect(effect.kind, parts(effect.text, ink), ink)
            } +
            listOfNotNull((this as? Trinket)?.value?.let(BlockContent::Value))
    val shown: List<BlockContent?> = contents.ifEmpty { if (flavor != null) listOf(null) else emptyList() }
    return shown.mapIndexed { index, content ->
        CardBlock(content, flavor.takeIf { index == shown.lastIndex }, selector = index == 0)
    }
}

// Unlike a Catastrophe's, a trait's World's End is printed in the normal text color.
private fun NamedCard.effectInk(kind: EffectKind?): Ink? =
    Ink.Yellow.takeIf { kind == EffectKind.PocketObjective || (this is Catastrophe && kind == EffectKind.WorldsEnd) }
