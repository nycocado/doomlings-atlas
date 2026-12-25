package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

/** The two commits of a comparison, and the PR they are of, if any. */
class Commits(
    val base: String,
    val head: String,
    val pr: Int? = null,
)

fun pageFolder(
    pages: File,
    page: String,
): File {
    if (!Regex("[A-Za-z0-9][A-Za-z0-9._-]*").matches(page)) throw Problem("\"$page\" can't be the name of a page")
    return pages.resolve(page)
}

/** Starts a page of a [kind] in a folder of [pages], and says how to go on. */
fun startPage(
    kind: String,
    page: String,
    pages: File,
    commit: String,
    language: String,
): String {
    val folder = pageFolder(pages, page)
    val data = folder.resolve(DATA)
    if (data.exists()) throw Problem("$data is already there: go on with it")
    write(data, starter(kind, folder.name, commit, language))
    return "Write the page in $data, with its images beside it."
}

/** Puts a comparison in the page of [folder], new or not, keeping its texts, and says what there is to look at. */
fun comparePage(
    folder: File,
    versions: List<Version>,
    unchanged: List<String>,
    commits: Commits,
    language: String,
): String {
    val old = folder.resolve(COMPARISON).takeIf(File::isFile)?.let { decodeComparison(it.readText()) }
    if (versions.isEmpty()) {
        return "No saved image differs between ${commits.base.take(7)} and ${commits.head.take(7)}."
    }
    val stale = old?.let { staleImages(folder, it) }.orEmpty()
    val comparison =
        compare(versions, unchanged).copy(base = commits.base, head = commits.head, pr = commits.pr)
    save(comparison, versions, folder)
    val data = folder.resolve(DATA)
    val given =
        if (data.isFile) {
            Json.parseToJsonElement(data.readText()).jsonObject
        } else {
            starter("before-after", folder.name, null, language)
        }
    write(data, withTexts(given, comparison))
    return report(comparison, folder) + if (old != null) "\n\n" + since(old, comparison, stale, folder) else ""
}

/** The bytes of the images of the last comparison, which this one is about to replace, by screen. */
private fun staleImages(
    folder: File,
    old: Comparison,
) = old.shots.filter { it.status == Status.NEW }.associate { shot ->
    shot.path to
        folder
            .resolve(shot.file(false))
            .takeIf(File::isFile)
            ?.readBytes()
            .contentHashCode()
}

private fun since(
    old: Comparison,
    new: Comparison,
    images: Map<String, Int>,
    folder: File,
): String {
    val ids = old.changes.map { it.id }.toSet()
    val gone = ids - new.changes.map { it.id }.toSet()
    val redrawn =
        new.shots.filter {
            it.status == Status.NEW &&
                images[it.path] != folder.resolve(it.file(false)).readBytes().contentHashCode()
        }
    val look = new.changes.map { it.id }.filterNot(ids::contains) + redrawn.map { it.file(false) }
    return "Since the last comparison, at ${old.head.take(7)}:\n" +
        "  to look at: ${look.joinToString().ifEmpty { "nothing" }}\n" +
        "  gone, with their texts to move or remove: ${gone.joinToString().ifEmpty { "nothing" }}"
}

private val pretty =
    Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

private fun write(
    file: File,
    data: JsonObject,
) {
    file.parentFile.mkdirs()
    file.writeText(pretty.encodeToString(JsonElement.serializer(), data) + "\n")
}

/** The data with an empty text for each change and each screen that has none. */
private fun withTexts(
    data: JsonObject,
    comparison: Comparison,
): JsonObject {
    val texts = data["texts"]?.jsonObject ?: JsonObject(emptyMap())
    val known = texts.keys.flatMap { it.split(" ") }.toSet()
    val empty = JsonPrimitive("")
    val wanted =
        comparison.screens.flatMap { screen ->
            val statuses = screen.shots.map { comparison.shots[it].status }.toSet()
            val isShown = screen.changes.isNotEmpty() || statuses == setOf(Status.NEW) || statuses == setOf(Status.GONE)
            val own = if (isShown) listOf(screen.name to JsonObject(mapOf("title" to empty))) else emptyList()
            // A move has a text of its own already.
            own + screen.changes.filter { comparison.change(it).kind == Difference.Kind.CHANGED }.map { it to empty }
        }
    return JsonObject(data + ("texts" to JsonObject(texts + wanted.filterNot { it.first in known })))
}
