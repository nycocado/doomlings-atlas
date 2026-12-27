package dev.nycocado.atlas.pages

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The keys something in the data may have, those in [needed] always; [parts] are the keys of the objects it holds, and
 * [lists] those of the objects in its lists, which may be plain text instead when they are [orText].
 */
private class Keys(
    vararg val needed: String,
    val optional: List<String> = emptyList(),
    val parts: Map<String, Keys> = emptyMap(),
    val lists: Map<String, Keys> = emptyMap(),
    val orText: Boolean = false,
) {
    val all get() = needed.toList() + optional
}

private val imageKeys = listOf("id", "label", "title", "text", "alt", "src", "before", "after", "size")
private val image = Keys(optional = imageKeys + "images", lists = mapOf("images" to Keys(optional = imageKeys)))
private val point =
    Keys(
        "text",
        optional = listOf("id", "at", "atBefore", "crop", "cropBefore", "image", "only", "doubt", "place", "in"),
    )

/** What page.js can draw, which `.claude/skills/pages/BLOCKS.md` explains. */
private val blocks =
    mapOf(
        "index" to Keys("title"),
        "section" to Keys("title", optional = listOf("text")),
        "text" to Keys(optional = listOf("title", "text", "list")),
        "note" to Keys(optional = listOf("title", "text", "list")),
        "item" to
            Keys(
                "title",
                optional = listOf("id", "chip", "source", "tone", "card", "text", "facts", "blocks", "beside"),
                parts = mapOf("chip" to Keys("text", optional = listOf("tone"))),
            ),
        "images" to Keys("images", optional = listOf("points"), lists = mapOf("images" to image)),
        "pair" to Keys("images", optional = listOf("points"), lists = mapOf("images" to image)),
        "gallery" to Keys("images", optional = listOf("numbered", "cell"), lists = mapOf("images" to image)),
        "code" to Keys(optional = listOf("path", "lines", "code", "from", "note")),
        "table" to Keys("columns", "rows", optional = listOf("title")),
        "bars" to Keys("bars", lists = mapOf("bars" to Keys("label", "value", optional = listOf("text", "tone")))),
        "steps" to
            Keys("steps", lists = mapOf("steps" to Keys("text", optional = listOf("tone"), orText = true))),
        "diagram" to
            Keys(
                "arrows",
                optional = listOf("title", "boxes"),
                lists =
                    mapOf(
                        "boxes" to Keys("id", optional = listOf("text", "note", "tone")),
                        "arrows" to Keys("from", "to", optional = listOf("text", "tone"), orText = true),
                    ),
            ),
        "comparison" to Keys(),
    )

private val page =
    Keys(
        "kind",
        "title",
        "summary",
        "blocks",
        optional = listOf("lang", "name", "description", "source", "commit", "date", "example", "decision", "texts"),
        parts =
            mapOf(
                "source" to Keys(optional = listOf("kind", "number")),
                "summary" to Keys("title", optional = listOf("text", "blocks")),
                "decision" to Keys(optional = listOf("title", "text", "answer")),
            ),
    )

private val tones = listOf("bad", "on", "off")

/** Stops at the first thing in the data of a page that the template wouldn't draw, or not as meant. */
fun check(data: JsonObject) {
    checkKeys(data, page, "")
    (data["source"] as? JsonObject)?.takeIf { it.size == 1 }?.let {
        throw Problem("source: a kind and a number, or {} when the page has none")
    }
    if ((data["texts"] ?: JsonObject(emptyMap())) !is JsonObject) throw Problem("texts: an object goes here")
    checkBlocks(data["blocks"], "blocks")
    checkBlocks((data["summary"] as? JsonObject)?.get("blocks"), "summary.blocks")
}

private fun checkBlocks(
    list: JsonElement?,
    at: String,
) {
    if (list == null) return
    if (list !is JsonArray) throw Problem("$at: a list of blocks goes here")
    list.forEachIndexed { index, block ->
        val place = "$at[$index]"
        val type = ((block as? JsonObject)?.get("type") as? JsonPrimitive)?.content
        if (type == "comparison" && at != "blocks") {
            throw Problem("$place: a comparison goes in the page's own blocks, not inside another one")
        }
        val keys =
            blocks[type] ?: throw Problem("$place: no block of type \"$type\", only ${blocks.keys.joinToString()}")
        block as JsonObject
        checkKeys(JsonObject(block - "type"), keys, place)
        checkBlocks(block["blocks"], "$place.blocks")
        checkBlocks(block["beside"], "$place.beside")
        if (type == "table") checkRows(block, place)
        if (type == "code") checkCode(block, place)
        block["facts"]?.let { checkFacts(it, "$place.facts") }
        block["points"]?.let { checkPoints(it, "$place.points") }
    }
}

fun checkPoints(
    points: JsonElement,
    at: String,
) {
    checkList(points, point, at)
    (points as JsonArray).forEachIndexed { index, point ->
        point as JsonObject
        if ((point.string("only") ?: "after") !in listOf("before", "after")) {
            throw Problem("$at[$index]: only is before or after")
        }
        if ("image" in point && point.string("image") == null) {
            throw Problem("$at[$index]: image is the label of an image, or its position from 0")
        }
    }
}

private fun checkList(
    list: JsonElement,
    keys: Keys,
    at: String,
) {
    if (list !is JsonArray) throw Problem("$at: a list goes here")
    list.forEachIndexed { index, it ->
        when {
            it is JsonObject -> checkKeys(it, keys, "$at[$index]")
            !keys.orText -> throw Problem("$at[$index]: an object goes here, not $it")
            it !is JsonPrimitive || !it.isString -> throw Problem("$at[$index]: text or an object goes here, not $it")
        }
    }
}

private fun checkKeys(
    data: JsonObject,
    keys: Keys,
    at: String,
) {
    val prefix = if (at.isEmpty()) "" else "$at: "
    (data.keys - keys.all.toSet()).firstOrNull()?.let {
        throw Problem("$prefix\"$it\" is not one of ${keys.all.joinToString()}")
    }
    keys.needed.firstOrNull { it !in data }?.let { throw Problem("$prefix\"$it\" is missing") }
    (data["tone"] as? JsonPrimitive)?.content?.let {
        if (it !in tones) throw Problem("$prefix\"$it\" is not a tone, only ${tones.joinToString()}")
    }
    for ((key, value) in data) {
        val place = if (at.isEmpty()) key else "$at.$key"
        keys.parts[key]?.let {
            checkKeys(
                value as? JsonObject ?: throw Problem("$place: an object goes here"),
                it,
                place,
            )
        }
        keys.lists[key]?.let { checkList(value, it, place) }
    }
}

private fun checkFacts(
    facts: JsonElement,
    at: String,
) {
    if (facts !is JsonArray) throw Problem("$at: a list goes here")

    fun isText(json: JsonElement?) = json is JsonPrimitive && json.isString
    facts.forEachIndexed { index, fact ->
        val text = (fact as? JsonArray)?.takeIf { it.size == 2 && isText(it[0]) }?.get(1)
        if (!isText(text) && (text as? JsonArray)?.takeIf { it.isNotEmpty() }?.all(::isText) != true) {
            throw Problem("$at[$index]: a fact is [\"Name\", \"text\"] or [\"Name\", [\"one\", \"two\"]], not $fact")
        }
    }
}

private fun checkCode(
    code: JsonObject,
    at: String,
) {
    val hasPath = !code.string("path").isNullOrBlank()
    val hasLines = !code.string("lines").isNullOrBlank()
    // Lines given with the path they are from need the number of the first one, for the link.
    val isGiven = (code["code"] as? JsonArray)?.isNotEmpty() == true && (!hasPath || "from" in code)
    if (if (hasLines) !hasPath || "code" in code else !isGiven) {
        throw Problem(
            "$at: write the path of the code and its lines, such as \"75-77\", or the lines themselves in code",
        )
    }
}

private fun checkRows(
    table: JsonObject,
    at: String,
) {
    val columns = (table["columns"] as? JsonArray)?.size ?: throw Problem("$at.columns: a list goes here")
    val rows = table["rows"] as? JsonArray ?: throw Problem("$at.rows: a list goes here")
    rows.forEachIndexed { index, row ->
        val cells = (row as? JsonArray)?.size
        if (cells != columns) throw Problem("$at.rows[$index]: ${cells ?: "no"} cells for $columns columns")
    }
}
