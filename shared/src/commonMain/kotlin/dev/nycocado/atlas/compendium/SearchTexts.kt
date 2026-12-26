package dev.nycocado.atlas.compendium

import dev.nycocado.atlas.card.Card
import dev.nycocado.atlas.card.CardFace
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.card.NamedCard
import kotlin.LazyThreadSafetyMode.PUBLICATION

// What the search reads of each card, kept so that each letter typed only compares. prepare() makes every text ahead; a
// search that comes first makes the ones it reads. Without locks: two threads may make the same text, and neither waits.
class SearchTexts(
    cards: List<Card>,
    translations: CardTranslations,
) {
    private val byId by lazy(PUBLICATION) { cards.associate { it.id to CardSearchTexts(it, translations) } }

    fun prepare() = byId.values.forEach(CardSearchTexts::prepare)

    internal fun of(card: Card): CardSearchTexts = byId.getValue(card.id)
}

internal class CardSearchTexts(
    card: Card,
    translations: CardTranslations,
) {
    private val printedName: String? by lazy(PUBLICATION) { (card as? NamedCard)?.name?.let(::normalize) }

    // English, the printed text, and each language the card has a translation in.
    val byLanguage: Map<CardLanguage, Lazy<SearchText>> by lazy(PUBLICATION) {
        translations.languages(card).associateWith { lazy(PUBLICATION) { SearchText(translations.face(card, it)) } }
    }

    // The list's order among equal matches: the printed name where the card has none in the language.
    fun nameIn(language: CardLanguage): String? =
        when (language) {
            CardLanguage.English -> printedName
            else -> byLanguage[language]?.value?.name?.text ?: printedName
        }

    fun prepare() {
        printedName
        byLanguage.values.forEach { it.value }
    }
}

// A card's text in one language, normalized.
internal class SearchText(
    face: CardFace,
) {
    // null for a Gene Pool, which prints no name.
    val name: SearchName? = face.name?.let { SearchName(normalize(it)) }
    val texts: List<String> = face.searchable.map(::normalize)
    val words: Set<String> = texts.flatMap(::words).toSet()
}

internal class SearchName(
    val text: String,
) {
    val words: Set<String> = words(text).toSet()

    // Where each word starts, and 0 for a name that starts with a symbol.
    val wordStarts: List<Int> = (listOf(0) + wordRegex.findAll(text).map { it.range.first }).distinct()

    // As if typed as one word, and where the words of the name start in it.
    val joined: String = joined(text)
    val joinedWordStarts: List<Int> = wordStarts.map { joined(text.take(it)).length }
}

private val wordRegex = Regex("[\\p{L}\\p{N}]+")

internal fun words(text: String): List<String> = wordRegex.findAll(text).map { it.value }.toList()

private val joiners = Regex("[\\s.-]+")

// "&" stays: it stands for a word.
internal fun joined(text: String): String = text.replace(joiners, "")
