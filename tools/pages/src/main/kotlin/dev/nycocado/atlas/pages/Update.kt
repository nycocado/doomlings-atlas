package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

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

/** The folder of a page: each kind has its own, so the pages of one ticket stand side by side. */
fun pageName(
    kind: String,
    page: String,
) = "$page-$kind"

fun startPage(
    kind: String,
    page: String,
    pages: File,
    commit: String,
    language: String,
): String {
    val name = pageName(kind, page)
    val data = pageFolder(pages, name).resolve(DATA)
    if (data.exists()) {
        val first = page.replace(Regex("""^(\d+)-\d+$"""), "$1")
        val free = generateSequence(2) { it + 1 }.first { !pageFolder(pages, pageName(kind, "$first-$it")).exists() }
        throw Problem(
            "$data is already there. If it is what you were asked for, go on with it. If not, or if it is a mockup " +
                "already approved, leave it as it is and start another one: new $kind $first-$free",
        )
    }
    write(data, starter(kind, page, commit, language))
    if (kind == "mockup") data.resolveSibling(DRAWING).mkdirs()
    val drawing = if (kind == "mockup") " Draw it in ${data.resolveSibling(DRAWING)}, which is published too." else ""
    return "This page is $name. Write it in $data, with its images beside it.$drawing"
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
    val nothing = "No saved image differs between ${commits.base.take(7)} and ${commits.head.take(7)}."
    if (versions.isEmpty() && old == null) return nothing
    val comparison =
        compare(versions, unchanged).copy(base = commits.base, head = commits.head, pr = commits.pr)
    // All that can fail comes before the last comparison is replaced: what is new is found by comparing with it.
    val data = folder.resolve(DATA)
    val given =
        if (data.isFile) {
            readData(data)
        } else {
            starter("before-after", comparedPage(folder.name.removeSuffix("-before-after"), commits.pr), null, language)
        }
    val written = withTexts(given, comparison)
    val images = old?.let { images(folder, it) }
    save(comparison, versions, folder)
    write(data, written)
    val said = if (versions.isEmpty()) nothing else report(comparison, folder)
    return if (old == null) said else said + "\n\n" + since(old, comparison, images.orEmpty(), folder)
}

/** The [page] a comparison starts, as [starter] reads it: a page of its [pr], whatever the name of the folder. */
private fun comparedPage(
    page: String,
    pr: Int?,
) = if (pr == null || page == "$pr" || page.startsWith("$pr-")) page else "$pr-$page"

/** The images a comparison left in [folder], by file, each with the hash of its bytes. */
private fun images(
    folder: File,
    comparison: Comparison,
): Map<String, Int> =
    comparison.shots
        .flatMap { listOf(it.file(true), it.file(false)) }
        .filter { folder.resolve(it).isFile }
        .associateWith { folder.resolve(it).readBytes().contentHashCode() }

private fun since(
    old: Comparison,
    new: Comparison,
    images: Map<String, Int>,
    folder: File,
): String {
    fun Comparison.texts() = changes.map { it.id } + screens.filter(::isShown).map { it.name }
    // An id is made from one image, and the others of the same change may be redrawn without it changing.
    val redrawn = images(folder, new).filter { (file, hash) -> images[file] != hash }.keys
    val look = new.changes.map { it.id } - old.changes.map { it.id }.toSet() + redrawn
    val gone = old.texts() - new.texts().toSet()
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
    val texts = (data["texts"] ?: JsonObject(emptyMap())) as? JsonObject ?: throw Problem("texts: an object goes here")
    val known = texts.keys.flatMap { it.split(" ") }.toSet()
    val empty = JsonPrimitive("")
    val wanted =
        comparison.screens.flatMap { screen ->
            val own =
                if (comparison.isShown(
                        screen,
                    )
                ) {
                    listOf(screen.name to JsonObject(mapOf("title" to empty)))
                } else {
                    emptyList()
                }
            // A move has a text of its own already.
            own + screen.changes.filter { comparison.change(it).kind == Difference.Kind.CHANGED }.map { it to empty }
        }
    return JsonObject(data + ("texts" to JsonObject(texts + wanted.filterNot { it.first in known })))
}
