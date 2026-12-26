package dev.nycocado.atlas.compendium

import ca.solostudios.stringsimilarity.DamerauLevenshtein
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardFace
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.NamedCard
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.kind
import dev.nycocado.atlas.card.offeredKinds
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data class CompendiumFilter(
    val kind: CardKind = CardKind.Trait,
    val query: String = "",
    // Traits only. null stands for colorless; a trait must have every color here, and empty shows every color.
    val colors: Set<CardColor?> = emptySet(),
    // Set ids, for every kind; empty shows every set.
    val sets: Set<String> = emptySet(),
)

// Colorless is exclusive: no trait is colorless and colored, so marking one side unmarks the other.
fun CompendiumFilter.toggleColor(color: CardColor?): CompendiumFilter =
    copy(
        colors =
            when {
                color in colors -> colors - color
                color == null -> setOf(null)
                else -> colors - null + color
            },
    )

// Every query word must match somewhere in the card (name, effects, subspecies), all in the printed text or all in one
// translation. The list runs in the order of MatchRank, then by printed name, with the cards found only in a translation
// that isn't the card language's after all the others (ADR 0016). Gene Pools, which print no name, stay in data order
// and leave the list with any query.
fun List<Card>.filterCompendium(
    filter: CompendiumFilter,
    translations: CardTranslations = CardTranslations(),
    language: CardLanguage = CardLanguage.English,
): List<Card> {
    val query = normalize(filter.query.trim()).takeIf { it.isNotEmpty() }?.let(::SearchQuery)
    return inSetsOf(filter)
        .filter { card ->
            card.kind == filter.kind &&
                (
                    filter.colors.isEmpty() || card !is Trait ||
                        card.colorsOrColorless.containsAll(filter.colors)
                )
        }.mapNotNull { card ->
            val match = if (query == null) Match(MatchRank.Exact) else query.match(card, translations, language)
            match?.let { it to card }
        }.sortedWith(
            compareBy<Pair<Match, Card>>(
                { it.first.inAnotherLanguage },
                { it.first.rank },
                { (it.second as? NamedCard)?.name?.let(::normalize) },
            ),
        ).map { it.second }
}

fun List<Card>.inSetsOf(filter: CompendiumFilter): List<Card> =
    if (filter.sets.isEmpty()) this else filter { it.set in filter.sets }

// null while the cards load.
fun CardLibrary.offeredKinds(filter: CompendiumFilter): List<CardKind>? = cards?.inSetsOf(filter)?.offeredKinds()

// A kind can go away with the data or a set filter; Traits are always there.
fun CardLibrary.withAnOfferedKind(filter: CompendiumFilter): CompendiumFilter {
    val offered = offeredKinds(filter)
    return if (offered == null || filter.kind in offered) filter else filter.copy(kind = CardKind.Trait)
}

// Best first. The first four are for the whole query in the card's name; the others match words anywhere in the card.
private enum class MatchRank { WholeName, NameStart, NameWordStart, InsideName, Exact, Prefix, Typo }

private class Match(
    val rank: MatchRank,
    val inAnotherLanguage: Boolean = false,
)

private val wordRegex = Regex("[\\p{L}\\p{N}]+")

private val damerau = DamerauLevenshtein()

private fun words(text: String) = wordRegex.findAll(text).map { it.value }.toList()

// text is what was typed, normalized and not empty.
private class SearchQuery(
    text: String,
) {
    private val substring = substringRegex(text)
    private val words = words(text)

    // Handwing for Hand-Wing. It must start where a word of the name does, or "rojo" would find "El Tercer Ojo".
    private val joined = joined(text).takeIf { it.length >= 4 }?.let(::substringRegex)

    fun match(
        card: Card,
        translations: CardTranslations,
        language: CardLanguage,
    ): Match? {
        val (shown, others) = translations.languages(card).partition { it == CardLanguage.English || it == language }

        fun best(languages: List<CardLanguage>) = languages.mapNotNull { rank(translations.face(card, it)) }.minOrNull()
        return best(shown)?.let(::Match) ?: best(others)?.let { Match(it, inAnotherLanguage = true) }
    }

    private fun rank(face: CardFace): MatchRank? {
        val name = face.name?.let(::normalize)
        name?.let(::rankInName)?.let { return it }
        val texts = face.searchable.map(::normalize)
        if (texts.any { substring.containsMatchIn(it) }) return MatchRank.Exact
        if (words.isEmpty()) return null
        val nameWords = words(name.orEmpty()).toSet()
        val cardWords = texts.flatMap(::words)
        return when {
            words.all { q -> cardWords.any { startsWith(q, it) } } -> MatchRank.Prefix

            words.all { q ->
                cardWords.any { startsWith(q, it) || (!q.hasDigit() && withinTypos(q, it, it in nameWords)) }
            } -> MatchRank.Typo

            else -> null
        }
    }

    private fun rankInName(name: String): MatchRank? {
        val wordStarts by lazy { wordStarts(name) }
        val inside = MatchRank.InsideName.takeIf { substring.containsMatchIn(name) }
        val atAWord = inside?.let { rankAtAWord(substring, name, wordStarts) }
        val joinedAtAWord =
            joined?.let { query -> rankAtAWord(query, joined(name), wordStarts.map { joined(name.take(it)).length }) }
        return listOfNotNull(inside, atAWord, joinedAtAWord).minOrNull()
    }
}

// Where each word starts, and 0 for a name that starts with a symbol.
private fun wordStarts(name: String) = (listOf(0) + wordRegex.findAll(name).map { it.range.first }).distinct()

private fun rankAtAWord(
    query: Regex,
    name: String,
    wordStarts: List<Int>,
): MatchRank? =
    wordStarts
        .mapNotNull { query.matchAt(name, it)?.range }
        .minOfOrNull {
            when {
                it == name.indices -> MatchRank.WholeName
                it.first == 0 -> MatchRank.NameStart
                else -> MatchRank.NameWordStart
            }
        }

private val joiners = Regex("[\\s.-]+")

// "&" stays: it stands for a word.
private fun joined(text: String) = text.replace(joiners, "")

// A number at either end of the query doesn't match inside a longer number.
private fun substringRegex(query: String) =
    Regex(
        (if (query.first().isDigit()) "(?<!\\d)" else "") + Regex.escape(query) +
            (if (query.last().isDigit()) "(?!\\d)" else ""),
    )

private fun String.hasDigit() = any(Char::isDigit)

// Numbers are exact: "1" must not find "12".
private fun startsWith(
    queryWord: String,
    word: String,
) = if (queryWord.hasDigit()) queryWord == word else word.startsWith(queryWord)

private fun withinTypos(
    queryWord: String,
    word: String,
    inName: Boolean,
): Boolean {
    val allowed = typosAllowed(minOf(queryWord.length, word.length)).let { if (inName) it else minOf(it, 1) }
    return allowed > 0 && abs(queryWord.length - word.length) <= allowed &&
        damerau.distance(queryWord, word) <= allowed
}

private fun typosAllowed(length: Int) =
    when {
        length <= 3 -> 0
        length <= 7 -> 1
        else -> 2
    }

internal fun normalize(text: String): String = stripAccents(text.lowercase())

internal expect fun stripAccents(text: String): String
