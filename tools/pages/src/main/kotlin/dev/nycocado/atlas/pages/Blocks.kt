package dev.nycocado.atlas.pages

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The keys something in the data may have, those in [needed] always; [parts] are the keys of what it holds. */
private class Keys(
    vararg val needed: String,
    val optional: List<String> = emptyList(),
    val parts: Map<String, Keys> = emptyMap(),
) {
    val all get() = needed.toList() + optional
}

private val image =
    Keys(optional = listOf("id", "label", "title", "text", "alt", "src", "before", "after", "size", "images"))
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
        "images" to Keys("images", optional = listOf("points"), parts = mapOf("images" to image, "points" to point)),
        "pair" to Keys("images", optional = listOf("points"), parts = mapOf("images" to image, "points" to point)),
        "gallery" to Keys("images", optional = listOf("numbered", "cell"), parts = mapOf("images" to image)),
        "code" to Keys(optional = listOf("path", "lines", "code", "from", "note")),
        "table" to Keys("columns", "rows", optional = listOf("title")),
        "bars" to Keys("bars", parts = mapOf("bars" to Keys("label", "value", optional = listOf("text", "tone")))),
        "steps" to Keys("steps", parts = mapOf("steps" to Keys("text", optional = listOf("tone")))),
        "diagram" to
            Keys(
                "arrows",
                optional = listOf("title", "boxes"),
                parts =
                    mapOf(
                        "boxes" to Keys("id", optional = listOf("text", "note", "tone")),
                        "arrows" to Keys("from", "to", optional = listOf("text", "tone")),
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
        (block["points"] as? JsonArray)?.forEachIndexed { i, point ->
            val only = (point as JsonObject).string("only") ?: return@forEachIndexed
            if (only !in listOf("before", "after")) throw Problem("$place.points[$i]: only is before or after")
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
    for ((key, inner) in keys.parts) {
        val place = if (at.isEmpty()) key else "$at.$key"
        when (val value = data[key]) {
            null, JsonNull -> Unit
            is JsonObject -> checkKeys(value, inner, place)
            is JsonArray -> value.forEachIndexed { i, it -> if (it is JsonObject) checkKeys(it, inner, "$place[$i]") }
            else -> throw Problem("$place: an object goes here")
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
