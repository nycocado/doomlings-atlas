package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

private const val USAGE = """tools/pages/pages <command>

  new <kind> <page> [--lang en]        starts a page of a kind: mockup or report
  compare <PR> [--lang en]             compares the saved images of a PR, open or merged, and starts its page
  compare <base>..<head> --page <page> the same for two commits
  look <page> <image> [x,y,w,h]        enlarges part of an image of the page, or shows it whole
  build <page>                         makes the page from its data
  published <page>                     notes that the page was published, for build to say what differs from it

<page> is the number of the ticket or PR, or a name. Its folder is ${'$'}ATLAS_PAGES/<page>, by default
~/.cache/atlas-pages/<page>, outside every worktree."""

fun main(arguments: Array<String>) {
    val options =
        arguments
            .toList()
            .zipWithNext()
            .filter { it.first.startsWith("--") }
            .toMap()
    val plain =
        arguments.filterIndexed { at, it ->
            !it.startsWith("--") &&
                arguments.getOrNull(at - 1)?.startsWith("--") != true
        }
    val repo = Repo(File(System.getenv("PAGES_REPO") ?: "."))
    val language = options["--lang"] ?: "pt-BR"
    try {
        (options.keys - setOf("--lang", "--page")).firstOrNull()?.let { throw Problem("no option $it\n\n$USAGE") }
        when {
            plain.size == 3 && plain[0] == "new" -> new(plain[1], folder(plain[2]), repo, language)
            plain.size == 2 && plain[0] == "compare" -> compare(plain[1], options["--page"], repo, language)
            plain.size in 3..4 && plain[0] == "look" -> look(folder(plain[1]), plain[2], plain.getOrNull(3))
            plain.size == 2 && plain[0] == "build" -> build(folder(plain[1]), repo)
            plain.size == 2 && plain[0] == "published" -> published(folder(plain[1]))
            else -> throw Problem(USAGE)
        }
    } catch (problem: Problem) {
        System.err.println(problem.message)
        exitProcess(1)
    }
}

private fun folder(page: String): File {
    if (!Regex("[A-Za-z0-9][A-Za-z0-9._-]*").matches(page)) throw Problem("\"$page\" can't be the name of a page")
    val caches = System.getenv("XDG_CACHE_HOME")?.ifEmpty { null } ?: "${System.getProperty("user.home")}/.cache"
    return File(System.getenv("ATLAS_PAGES")?.ifEmpty { null } ?: "$caches/atlas-pages", page)
}

private fun new(
    kind: String,
    folder: File,
    repo: Repo,
    language: String,
) {
    val data = folder.resolve(DATA)
    if (data.exists()) throw Problem("$data is already there: go on with it")
    write(data, starter(kind, folder.name, repo.commit("HEAD"), language))
    println("Write the page in $data, with its images beside it.")
}

private fun compare(
    what: String,
    page: String?,
    repo: Repo,
    language: String,
) {
    val pr = what.toIntOrNull()
    val (base, head) =
        when {
            pr != null -> repo.commitsOf(pr)
            ".." in what -> what.split("..").let { (base, head) -> repo.commit(base) to repo.commit(head) }
            else -> throw Problem("$what is neither the number of a PR nor <base>..<head>")
        }
    val folder = folder(page ?: pr?.toString() ?: throw Problem("say which page this is for with --page"))
    val old = folder.resolve(COMPARISON).takeIf(File::isFile)?.let { decodeComparison(it.readText()) }
    val (versions, unchanged) = repo.savedImages(base, head)
    if (versions.isEmpty()) {
        println("No saved image differs between ${base.take(7)} and ${head.take(7)}.")
        return
    }
    val stale = old?.let { staleImages(folder, it) }.orEmpty()
    val comparison = compare(versions, unchanged).copy(base = base, head = head, pr = pr)
    save(comparison, versions, folder)
    val data = folder.resolve(DATA)
    val given =
        if (data.isFile) {
            Json
                .parseToJsonElement(
                    data.readText(),
                ).jsonObject
        } else {
            starter("before-after", folder.name, null, language)
        }
    write(data, withTexts(given, comparison))
    println(report(comparison, folder))
    if (old != null) println("\n" + since(old, comparison, stale, folder))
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

private fun look(
    folder: File,
    image: String,
    place: String?,
) {
    val file = folder.resolve(image)
    if (!file.isFile) throw Problem("no image at $file")
    val raster = Raster.read(file.readBytes())
    val box =
        if (place == null) {
            Box(0, 0, raster.width, raster.height)
        } else {
            val given = Box.parse(place) ?: throw Problem("a place is x,y,width,height, not $place")
            if (given.x >= raster.width ||
                given.y >= raster.height
            ) {
                throw Problem("the image is ${raster.width}x${raster.height}")
            }
            given.grown(0, 0, raster.size)
        }
    val name = file.nameWithoutExtension + (if (place == null) "" else "-$box".replace(',', '-')) + ".png"
    val to = folder.resolve("look/$name")
    to.parentFile.mkdirs()
    ImageIO.write(sheet(listOf(listOf(Piece(raster, box)))), "png", to)
    println(to)
}

private fun build(
    folder: File,
    repo: Repo,
) {
    val built = build(folder, Source(repo.dir, repo.url) { commit, path -> String(repo.file(commit, path)) })
    println("Page in ${folder.resolve("page")}")
    println(
        "Numbers: " +
            built.numbers.entries
                .joinToString { "${it.value} ${it.key}" }
                .ifEmpty { "none" },
    )
    println("To publish: " + built.toPublish.joinToString().ifEmpty { "nothing" })
    if (built.toRemove.isNotEmpty()) println("To remove: " + built.toRemove.joinToString())
    if (built.missing.isNotEmpty()) throw Problem("No text yet: ${built.missing.joinToString()}")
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
