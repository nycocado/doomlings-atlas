package dev.nycocado.atlas.compendium

import ca.solostudios.stringsimilarity.DamerauLevenshtein
import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardColor
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.CardsInLanguage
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
// translation. The list runs in the order of MatchRank, then by name in namesIn, with the cards found only in a translation
// that isn't the card language's after all the others (ADR 0016). Gene Pools, which print no name, stay in data order
// and leave the list with any query.
internal fun List<Card>.filterCompendium(
    filter: CompendiumFilter,
    translations: CardTranslations = CardTranslations(),
    language: CardLanguage = CardLanguage.English,
    texts: SearchTexts = SearchTexts(this, translations),
    namesIn: CardLanguage = CardLanguage.English,
    beforeEachCard: () -> Unit = {},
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
            beforeEachCard()
            val match = if (query == null) Match(MatchRank.Exact) else query.match(texts.of(card), language)
            match?.let { it to card }
        }.sortedWith(
            compareBy<Pair<Match, Card>>(
                { it.first.inAnotherLanguage },
                { it.first.rank },
                { texts.of(it.second).nameIn(namesIn) },
            ),
        ).map { it.second }
}

// null while the cards load. beforeEachCard can stop the filter by throwing.
internal fun CardsInLanguage.filterCompendium(
    filter: CompendiumFilter,
    namesIn: CardLanguage,
    beforeEachCard: () -> Unit,
): List<Card>? = library.cards?.filterCompendium(filter, translations, language, searchTexts, namesIn, beforeEachCard)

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

private val damerau = DamerauLevenshtein()

// text is what was typed, normalized and not empty.
private class SearchQuery(
    text: String,
) {
    private val substring = substringRegex(text)
    private val words = words(text)

    // Handwing for Hand-Wing. It must start where a word of the name does, or "rojo" would find "El Tercer Ojo".
    private val joined = joined(text).takeIf { it.length >= 4 }?.let(::substringRegex)

    fun match(
        card: CardSearchTexts,
        language: CardLanguage,
    ): Match? {
        val (shown, others) = card.byLanguage.entries.partition { it.key == CardLanguage.English || it.key == language }

        fun best(texts: List<Map.Entry<CardLanguage, Lazy<SearchText>>>) =
            texts.mapNotNull { rank(it.value.value) }.minOrNull()
        return best(shown)?.let(::Match) ?: best(others)?.let { Match(it, inAnotherLanguage = true) }
    }

    private fun rank(card: SearchText): MatchRank? {
        card.name?.let(::rankInName)?.let { return it }
        if (card.texts.any { substring.containsMatchIn(it) }) return MatchRank.Exact
        if (words.isEmpty()) return null
        val nameWords = card.name?.words.orEmpty()
        return when {
            words.all { q -> card.words.any { startsWith(q, it) } } -> MatchRank.Prefix

            words.all { q ->
                card.words.any { startsWith(q, it) || (!q.hasDigit() && withinTypos(q, it, it in nameWords)) }
            } -> MatchRank.Typo

            else -> null
        }
    }

    private fun rankInName(name: SearchName): MatchRank? {
        val inside = MatchRank.InsideName.takeIf { substring.containsMatchIn(name.text) }
        val atAWord = inside?.let { rankAtAWord(substring, name.text, name.wordStarts) }
        val joinedAtAWord = joined?.let { rankAtAWord(it, name.joined, name.joinedWordStarts) }
        return listOfNotNull(inside, atAWord, joinedAtAWord).minOrNull()
    }
}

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

private val whitespace = Regex("\\s+")

// Whitespace counts as one space: a phrase is typed with spaces where a card's text may break the line.
internal fun normalize(text: String): String = stripAccents(text.lowercase()).replace(whitespace, " ")

internal expect fun stripAccents(text: String): String
