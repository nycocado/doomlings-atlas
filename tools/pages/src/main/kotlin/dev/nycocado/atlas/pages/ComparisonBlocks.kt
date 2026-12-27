package dev.nycocado.atlas.pages

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlin.math.absoluteValue

/** The texts the agent wrote for a comparison, by the name of a screen or the id of a change, or of several. */
class Texts(
    private val texts: JsonObject,
) {
    private val used = mutableSetOf<String>()
    val missing = mutableListOf<String>()

    fun screen(name: String): JsonObject {
        used += name
        val text = texts[name] ?: JsonNull
        val screen =
            when (text) {
                is JsonObject -> text
                is JsonNull -> JsonObject(emptyMap())
                else -> JsonObject(mapOf("title" to text))
            }
        (screen.keys - setOf("title", "text", "points", "full")).firstOrNull()?.let {
            throw Problem("texts.$name: \"$it\" is not one of title, text, points, full")
        }
        if (screen.string("title").isNullOrBlank()) missing += "$name.title"
        if (screen.string("text")?.isBlank() == true) missing += "$name.text"
        screen["points"]?.let {
            checkPoints(it, "texts.$name.points")
            missing += blanks(it, "$name.points")
        }
        return screen
    }

    /** The changes [ids] in the groups the texts give them, each with its text, null where there is none yet. */
    fun changes(ids: List<String>): List<Pair<List<String>, JsonElement?>> {
        val left = ids.toMutableList()
        return ids.mapNotNull { id ->
            if (id !in left) return@mapNotNull null
            val key = texts.keys.firstOrNull { id in it.split(" ") }
            val group = key?.split(" ")?.filter(String::isNotEmpty) ?: listOf(id)
            group
                .firstOrNull {
                    it !in ids
                }?.let { throw Problem("texts: \"$key\" has $it, which is not a change of the same screen") }
            left -= group.toSet()
            key?.let(used::add)
            group to key?.let(texts::get)?.takeUnless { it is JsonPrimitive && it.content.isBlank() }
        }
    }

    /** The screens as the texts order them, the ones without a text last. */
    fun inOrder(screens: List<Screen>) =
        texts.keys.toList().let { names ->
            screens.sortedBy {
                names.indexOf(it.name).takeIf { at -> at >= 0 }
                    ?: names.size
            }
        }

    fun unused() = texts.keys - used

    /** The names of the texts with words in them, and not only the empty ones `compare` leaves. */
    fun written() = texts.filterValues(::hasWords).keys
}

private fun text(value: String) = JsonPrimitive(value)

private fun texts(vararg values: String) = JsonArray(values.map(::text))

private fun block(vararg pairs: Pair<String, JsonElement?>) =
    JsonObject(pairs.mapNotNull { (key, value) -> value?.let { key to it } }.toMap())

/** The blocks a comparison becomes: what changed, what is new, what is gone, and where each image went. */
fun comparisonBlocks(
    comparison: Comparison,
    texts: Texts,
    words: Words,
): List<JsonObject> {
    if (comparison.shots.isEmpty()) return listOf(block("type" to text("text"), "text" to text(words.nothing)))
    val shown = texts.inOrder(comparison.screens).associateWith { screen -> kindOf(screen, comparison) }
    val changed = shown.filterValues { it == Status.CHANGED }.keys.filter(comparison::isShown)
    val titles = mutableMapOf<String, String>()

    fun described(screen: Screen) =
        texts.screen(screen.name).also { titles[screen.name] = it.string("title")?.ifBlank { null } ?: screen.name }

    val items = changed.map { changedItem(it, described(it), comparison, texts, words) }
    val new = shown.filterValues { it == Status.NEW }.keys.associateWith(::described)
    val whole = new.filterValues { "points" in it || it.string("full") == "true" }
    val gone = shown.filterValues { it == Status.GONE }.keys.associateWith(::described)

    fun gallery(screens: Map<Screen, JsonObject>) =
        block(
            "type" to text("gallery"),
            "numbered" to JsonPrimitive(true),
            "images" to JsonArray(screens.map { (screen, text) -> galleryImage(screen, text, comparison, words) }),
        )

    fun section(
        title: String,
        hint: String?,
    ) = block("type" to text("section"), "title" to text(title), "text" to hint?.let(::text))
    return buildList {
        if (items.isNotEmpty()) add(section(words.changed, words.changedHint))
        addAll(items)
        val small = new - whole.keys
        if (whole.isNotEmpty()) add(section(words.new, null))
        whole.forEach { (screen, text) -> add(newItem(screen, text, comparison, words)) }
        if (small.isNotEmpty()) {
            add(section(if (whole.isEmpty()) words.new else words.otherNew, words.newHint))
            add(gallery(small))
        }
        if (gone.isNotEmpty()) {
            add(section(words.gone, words.goneHint))
            add(gallery(gone))
        }
        add(everyImage(shown.keys, comparison, titles, words))
    }
}

/** The index of a page with a comparison. It lists the whole page, so it goes above what comes before the comparison. */
fun comparisonIndex(words: Words) = block("type" to text("index"), "title" to text(words.screens))

/** What a screen is for the page: changed too when it only has some more images, or some fewer. */
private fun kindOf(
    screen: Screen,
    comparison: Comparison,
): Status {
    val statuses = screen.shots.map { comparison.shots[it].status }.toSet()
    return statuses.singleOrNull()?.takeIf { screen.unchanged.isEmpty() } ?: Status.CHANGED
}

private fun label(
    shot: Shot,
    words: Words,
) = words.variant(shot.variant)

private fun changedItem(
    screen: Screen,
    described: JsonObject,
    comparison: Comparison,
    texts: Texts,
    words: Words,
): JsonObject {
    val shots = screen.shots.map(comparison.shots::get)
    // Without a change of its own, what changed in it is drawn on another screen.
    val pairs =
        screen.shots.filter { screen.changes.isNotEmpty() && comparison.shots[it].status == Status.CHANGED }
    val points =
        texts.changes(screen.changes).map { (ids, text) ->
            changePoint(ids.map(comparison::change), text, pairs, comparison, texts, words)
        }
    val also = screen.changes.associateWith { id -> comparison.change(id).alsoIn(comparison).map { it.name } }
    // Said once for the screens that have every change of this one.
    val everywhere = also.values.reduceOrNull { all, names -> all.intersect(names.toSet()).toList() }.orEmpty()
    val elsewhere =
        comparison.changes
            .filter { change -> screen.changes.isEmpty() && change.places.any { it.shot in screen.shots } }
            .map { "[[${it.screen}]]" }
            .distinct()
    val pair =
        block(
            "type" to text("pair"),
            "images" to
                JsonArray(
                    pairs.map(comparison.shots::get).map {
                        block(
                            "label" to text(label(it, words)),
                            "before" to text(it.file(true)),
                            "after" to text(it.file(false)),
                        )
                    },
                ),
            "points" to
                JsonArray(
                    points.map { point ->
                        val names =
                            point
                                .string("id")!!
                                .split(" ")
                                .flatMap(also::getValue)
                                .distinct() - everywhere.toSet()
                        if (names.isEmpty()) return@map point
                        val said = point.getValue("text").let { it as? JsonArray ?: JsonArray(listOf(it)) }
                        JsonObject(
                            point + ("text" to JsonArray(said + text("${words.also}: ${names.joinToString()}."))),
                        )
                    },
                ),
        )
    // A variant the screen didn't have before, or has no more, has nothing to be compared with.
    val alone =
        comparison.alone(screen).associateWith { shot ->
            val state = if (shot.status == Status.NEW) words.chipNew else words.chipGone
            listOf(label(shot, words), state).filter(String::isNotEmpty).joinToString(" · ")
        }
    if ("points" in described && alone.isEmpty()) {
        throw Problem("texts.${screen.name}.points: only for an image that is new or gone; a change has its id")
    }
    val images =
        block(
            "type" to text("images"),
            "images" to
                JsonArray(
                    alone.map { (shot, label) ->
                        block("label" to text(label), "src" to text(shot.file(shot.status == Status.GONE)))
                    },
                ),
            "points" to points(described, alone.mapKeys { it.key.variant }),
        )
    val renamed = shots.firstNotNullOfOrNull { it.renamedFrom }
    val facts =
        listOfNotNull(
            everywhere.takeIf { it.isNotEmpty() }?.let { texts(words.also, it.joinToString()) },
            elsewhere.takeIf { it.isNotEmpty() }?.let { texts(words.sameAs, it.joinToString()) },
            renamed?.let { texts(words.renamed, it) },
        )
    return block(
        "type" to text("item"),
        "id" to text(screen.name),
        "title" to (described["title"]?.takeUnless { described.string("title").isNullOrBlank() } ?: text(screen.name)),
        "chip" to block("text" to text(words.chipChanged)),
        "source" to text(screen.name),
        "text" to described["text"],
        "facts" to facts.takeIf { it.isNotEmpty() }?.let(::JsonArray),
        "blocks" to JsonArray(listOfNotNull(pair.takeIf { pairs.isNotEmpty() }, images.takeIf { alone.isNotEmpty() })),
    )
}

private fun changePoint(
    changes: List<Change>,
    text: JsonElement?,
    shots: List<Int>,
    comparison: Comparison,
    texts: Texts,
    words: Words,
): JsonObject {
    val ids = changes.joinToString(" ") { it.id }
    val given = text as? JsonObject
    val written = (if (given != null) given["text"] else text)?.takeIf { blanks(it).isEmpty() }
    val said = written ?: moved(changes, words)?.let(::text)
    if (said == null) texts.missing += ids
    val places =
        shots.map { shot ->
            changes
                .flatMap { change ->
                    change.places.filter { it.shot == shot }.map { it.difference }
                }.takeIf { it.isNotEmpty() }
        }

    fun boxes(side: (Difference) -> Box?) = places.map { all -> all?.mapNotNull(side)?.reduceOrNull(Box::plus) }
    val after = boxes { it.after }
    val before = boxes { it.before }
    val only =
        when {
            before.all { it == null } -> "after"
            after.all { it == null } -> "before"
            else -> null
        }
    val sizes = shots.map { comparison.shots[it] }
    val isMove = changes.all { it.kind == Difference.Kind.MOVED }
    val crops =
        shots.indices.map { at ->
            val new =
                (after[at] ?: before[at])?.let {
                    cropAround(
                        it,
                        (if (only == "before") sizes[at].before else sizes[at].after)!!,
                    )
                }
            val old = (before[at] ?: after[at])?.let { cropAround(it, sizes[at].before!!) }
            (new to old).takeIf { !isMove && new != null && (old != null || only == "after") }
        }
    val present = places.withIndex().filter { it.value != null }.map { label(comparison.shots[shots[it.index]], words) }
    return block(
        "id" to text(ids),
        "text" to (said ?: text("")),
        "doubt" to given?.get("doubt"),
        "at" to JsonArray(after.map(::json)),
        "atBefore" to JsonArray(before.map(::json)).takeIf { before != after },
        "crop" to JsonArray(crops.map { json(it?.first) }),
        "cropBefore" to
            JsonArray(crops.map { json(it?.second) }).takeIf { crops.any { it != null && it.first != it.second } },
        "only" to only?.let(::text),
        "in" to text(present.joinToString()).takeIf { present.size < shots.size },
    )
}

/** What to say of a move that nobody wrote about. */
private fun moved(
    changes: List<Change>,
    words: Words,
): String? {
    if (changes.any { it.kind != Difference.Kind.MOVED }) return null
    val by = changes.flatMap { it.places }.flatMap { it.difference.by }
    val sizes =
        by
            .map { it.absoluteValue }
            .distinct()
            .sorted()
            .joinToString("/")
    return (if (by.first() > 0) words.movedDown else words.movedUp).format(sizes)
}

private fun newItem(
    screen: Screen,
    described: JsonObject,
    comparison: Comparison,
    words: Words,
) = block(
    "type" to text("item"),
    "id" to text(screen.name),
    "title" to text(described.string("title")?.ifBlank { null } ?: screen.name),
    "chip" to block("text" to text(words.chipNew), "tone" to text("on")),
    "source" to text(screen.name),
    "text" to described["text"],
    "blocks" to
        JsonArray(
            listOf(
                block(
                    "type" to text("images"),
                    "images" to JsonArray(versions(screen, comparison, words)),
                    "points" to
                        points(
                            described,
                            screen.shots.map(comparison.shots::get).associate { it.variant to label(it, words) },
                        ),
                ),
            ),
        ),
)

/** The points written for a screen. They name an image as compare does, and [labels] has what the page calls it. */
private fun points(
    described: JsonObject,
    labels: Map<String, String>,
) = described["points"]?.jsonArray?.let { points ->
    JsonArray(
        points.map { point ->
            val label = labels[(point as JsonObject).string("image")] ?: return@map point
            JsonObject(point + ("image" to text(label)))
        },
    )
}

private fun versions(
    screen: Screen,
    comparison: Comparison,
    words: Words,
) = screen.shots.map(comparison.shots::get).map { shot ->
    block("label" to text(label(shot, words)), "src" to text(shot.file(shot.status == Status.GONE)))
}

private fun galleryImage(
    screen: Screen,
    described: JsonObject,
    comparison: Comparison,
    words: Words,
): JsonObject {
    val versions = versions(screen, comparison, words)
    return buildJsonObject {
        put("id", text(screen.name))
        put("title", text(described.string("title")?.ifBlank { null } ?: screen.name))
        described["text"]?.let { put("text", it) }
        put("src", versions.first().getValue("src"))
        if (versions.size > 1) put("images", JsonArray(versions))
    }
}

/** One row for each screen, so every image the PR touched is somewhere on the page. */
private fun everyImage(
    screens: Collection<Screen>,
    comparison: Comparison,
    titles: Map<String, String>,
    words: Words,
): JsonObject {
    val all = listOf(Status.CHANGED, Status.NEW, Status.GONE, Status.SAME)
    val columns = all.filter { status -> comparison.shots.any { it.status == status } }

    fun counts(shots: List<Shot>) = columns.map { status -> shots.count { it.status == status }.toString() }
    val rows =
        screens.map { screen ->
            val homes =
                comparison.changes
                    .filter { change ->
                        change.places.any { it.shot in screen.shots }
                    }.map { it.screen }
            val where =
                (
                    listOf(
                        screen.name,
                    ).filter { it in titles } + homes
                ).distinct().joinToString(", ") { "[[$it]]" }
            val title = titles[screen.name] ?: screen.name
            texts(title, where, *counts(screen.shots.map(comparison.shots::get)).toTypedArray())
        }
    val total = texts("**Total**", "", *counts(comparison.shots).toTypedArray())
    return block(
        "type" to text("table"),
        "title" to text(words.all),
        "columns" to
            texts(
                words.columns[0],
                words.columns[1],
                *columns.map { words.columns[2 + all.indexOf(it)] }.toTypedArray(),
            ),
        "rows" to JsonArray(rows + listOf(total)),
    )
}

/**
 * The images of the comparison that [blocks] leave out. One that changed is drawn with its change, or its screen is named
 * there when another one shows it; one that came or went is drawn; and naming its screen is enough for equal pixels.
 */
fun unaccounted(
    comparison: Comparison,
    blocks: List<JsonElement>,
): List<String> {
    val (tables, others) = blocks.partition { (it as JsonObject).string("type") == "table" }
    val drawn = others.flatMap(::strings).toSet()
    val items = others.associateBy { (it as JsonObject).string("source") }

    fun List<JsonElement?>.name(screen: String): Boolean {
        val name = Regex("(?<![\\w.])${Regex.escape(screen)}(?!\\w)")
        return any { block -> block != null && strings(block).any(name::containsMatchIn) }
    }

    fun isNamed(
        screen: Screen,
        shot: Int,
    ) = when (comparison.shots[shot].status) {
        Status.CHANGED -> {
            screen.changes.isEmpty() &&
                comparison.changes
                    .filter { change -> change.places.any { it.shot == shot } }
                    .all { listOf(items[it.screen]).name(screen.name) }
        }

        Status.SAME -> {
            (tables + others).name(screen.name)
        }

        Status.NEW, Status.GONE -> {
            false
        }
    }
    return comparison.screens.flatMap { screen ->
        screen.shots.filterNot { isNamed(screen, it) }.map(comparison.shots::get).flatMap { shot ->
            val files =
                listOfNotNull(
                    shot.file(true).takeIf { shot.before != null },
                    shot.file(false).takeIf { shot.after != null },
                )
            files - drawn
        }
    }
}

private fun hasWords(json: JsonElement): Boolean =
    when (json) {
        is JsonObject -> json.values.any(::hasWords)
        is JsonArray -> json.any(::hasWords)
        is JsonPrimitive -> json.isString && json.content.isNotBlank()
    }

private fun strings(json: JsonElement): List<String> =
    when (json) {
        is JsonObject -> json.values.flatMap(::strings)
        is JsonArray -> json.flatMap(::strings)
        is JsonPrimitive -> listOf(json.content)
    }
