package dev.nycocado.atlas.pages

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

// Not 2026-12-25-audit nor 20261225-audit, which start with a date.
private val NUMBERED = Regex("""(?!\d{4}-\d{2}-\d{2})(\d{1,6})(?:-(.+))?""")

/**
 * The data a page starts from, every "" being a text to write. [page] is the number of its ticket or PR, alone or with
 * something after it that tells it from another page of the same one, or a name when there is no number.
 */
fun starter(
    kind: String,
    page: String,
    commit: String?,
    language: String,
): JsonObject {
    val words = Words.of(language)
    val blocks =
        blocks(kind, words)
            ?: throw Problem("no kind of page called $kind, only mockup and report; compare starts a before and after")
    return buildJsonObject {
        put("lang", language)
        put("kind", kind)
        put("title", "")
        NUMBERED.matchEntire(page)?.destructured?.let { (number, rest) ->
            putJsonObject("source") {
                put("kind", if (kind == "before-after") "PR" else "Ticket")
                put("number", number.toInt())
            }
            if (rest.isNotEmpty()) {
                put("name", "#$number ${words.kinds.getValue(kind).lowercase()} ${rest.replace('-', ' ')}")
            }
        }
        commit?.let { put("commit", it.take(7)) }
        putJsonObject("summary") {
            put("title", "")
            put("text", "")
        }
        putJsonObject("decision") {
            put("title", "")
            put("text", "")
        }
        put("blocks", blocks)
    }
}

private fun blocks(
    kind: String,
    words: Words,
): JsonElement? =
    when (kind) {
        "before-after" -> {
            buildJsonArray {
                addJsonObject { put("type", "comparison") }
                note(words.notShown)
            }
        }

        "mockup" -> {
            buildJsonArray {
                index(words.screens)
                addJsonObject {
                    put("type", "item")
                    put("title", "")
                    put("text", "")
                    putJsonArray("blocks") {
                        addJsonObject {
                            put("type", "images")
                            putJsonArray("images") {
                                for (theme in listOf(words.light, words.dark)) {
                                    addJsonObject {
                                        put("label", theme)
                                        put("src", "")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        "report" -> {
            buildJsonArray {
                index(words.findings)
                addJsonObject {
                    put("type", "section")
                    put("title", "")
                }
                addJsonObject {
                    put("type", "item")
                    put("card", true)
                    put("tone", "bad")
                    put("title", "")
                    put("text", "")
                    putJsonArray("beside") {
                        addJsonObject {
                            put("type", "code")
                            put("path", "")
                            put("lines", "")
                            put("note", "")
                        }
                    }
                }
                note(words.notChecked)
            }
        }

        else -> {
            null
        }
    }

private fun JsonArrayBuilder.index(title: String) =
    addJsonObject {
        put("type", "index")
        put("title", title)
    }

private fun JsonArrayBuilder.note(title: String) =
    addJsonObject {
        put("type", "note")
        put("title", title)
        putJsonArray("list") { add(JsonPrimitive("")) }
    }
