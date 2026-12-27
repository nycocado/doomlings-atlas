package dev.nycocado.atlas.pages

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.util.HexFormat

/** What a page is built from, besides its own folder: the repository's files, its address and its files at a commit. */
class Source(
    val root: File,
    val url: String,
    val read: (commit: String, path: String) -> String,
)

/**
 * What a build did. [missing] is what still has no text, [toPublish] and [toRemove] are how the page differs from the one
 * last [published], and [numbers] says which number has each thing that has an id. [leavesComparisonOut] when the folder
 * has a comparison and the page no block for it.
 */
class Built(
    val missing: List<String>,
    val toPublish: List<String>,
    val toRemove: List<String>,
    val numbers: Map<String, String>,
    val leavesComparisonOut: Boolean,
)

const val DATA = "page.json"

/** What a mockup was drawn from, published with its page for whoever builds the screen. */
const val DRAWING = "drawing"
private const val PUBLISHED = "published.json"
private val REFERENCE = Regex("""\[\[([^\[\]]+)]]""")

/** Makes the folder `page` of [folder] from its `page.json`, its images and, if it has one, its comparison. */
fun build(
    folder: File,
    source: Source,
): Built {
    val data = readData(folder.resolve(DATA))
    check(data)
    val words = Words.of(data.string("lang") ?: "pt-BR")
    val comparison = folder.resolve(COMPARISON).takeIf(File::isFile)?.let { decodeComparison(it.readText()) }
    val texts = Texts(data["texts"]?.jsonObject ?: JsonObject(emptyMap()))
    val given = data.getValue("blocks").jsonArray
    val types = given.map { it.jsonObject.string("type") }
    val isCompared = "comparison" in types
    // A page may be written by hand beside a comparison, but nothing somebody wrote is left out in silence.
    if (!isCompared) {
        texts.written().firstOrNull()?.let {
            throw Problem(
                "there is no comparison block on the page for the text of \"$it\": " +
                    "add {\"type\": \"comparison\"} to its blocks, or remove the text",
            )
        }
    }
    val drawnBlocks =
        given.flatMap { block ->
            if (block.jsonObject.string("type") != "comparison") return@flatMap listOf(block)
            comparison ?: throw Problem("there is a comparison block, but no comparison: run compare first")
            comparisonBlocks(comparison, texts, words)
        }
    if (comparison != null && isCompared) {
        val left = unaccounted(comparison, drawnBlocks)
        if (left.isNotEmpty()) throw Problem("the page neither shows nor names ${left.joinToString()}")
        texts.unused().firstOrNull()?.let {
            throw Problem(
                "texts: nothing in the comparison is called \"$it\" any more; look at the change again and move its text",
            )
        }
    }
    val hasOwnIndex = hasIndex(given) || hasIndex((data["summary"] as JsonObject)["blocks"])
    val needsIndex = isCompared && comparison?.shots?.isNotEmpty() == true && !hasOwnIndex
    val blocks = if (needsIndex) listOf(comparisonIndex(words)) + drawnBlocks else drawnBlocks
    val commit = data.string("commit") ?: comparison?.head ?: throw Problem("\"commit\" is missing")
    val site = Site(folder, folder.resolve("page"))
    val preparation = Preparation(site, commit, source.read)
    val number = (data["source"] as? JsonObject)?.takeIf { it.isNotEmpty() }
    val kind = data.string("kind")!!.let { words.kinds[it] ?: it }
    val name =
        data.string("name")
            ?: if (number != null) "#${number.string("number")} ${kind.lowercase()}" else data.string("title")!!
    val drawn =
        data -
            setOf("texts", "name", "description") -
            (if (number == null) setOf("source") else emptySet()) +
            mapOf(
                "lang" to JsonPrimitive(data.string("lang") ?: "pt-BR"),
                "kind" to JsonPrimitive(kind),
                "repo" to JsonPrimitive(source.url),
                "commit" to JsonPrimitive(commit.take(7)),
                "date" to JsonPrimitive(data.string("date") ?: words.date(LocalDate.now())),
                "blocks" to preparation.blocks(blocks),
            ) +
            listOfNotNull(
                (data["summary"] as JsonObject).let { summary ->
                    "summary" to
                        JsonObject(
                            summary +
                                listOfNotNull(summary["blocks"]?.let { "blocks" to preparation.blocks(it.jsonArray) }),
                        )
                },
            )
    val text = "window.PAGE = " + resolved(JsonObject(drawn), preparation.numbers) + ";\n"
    val home = System.getProperty("user.home")
    if (home.length > 1 && home in text) throw Problem("a path of this machine is in the data: $home")

    site.write("data.js", text.toByteArray())
    val drawing =
        folder
            .resolve(DRAWING)
            .walk()
            .filter(File::isFile)
            .sorted()
            .toList()
    for (file in drawing) {
        val path = file.relativeTo(folder).invariantSeparatorsPath
        val bytes = file.readBytes()
        if (home.length > 1 && home in String(bytes)) throw Problem("a path of this machine is in $path: $home")
        site.write(path, bytes)
    }
    val isDrawn = data.string("kind") != "mockup" || drawing.any { it.extension == "html" }
    writeTemplate(
        site,
        source.root,
        JsonObject(drawn),
        name,
        data.string("description") ?: "$kind: ${data.string("title")}",
    )
    site.finish()
    val now = files(folder)
    val before =
        folder
            .resolve(
                PUBLISHED,
            ).takeIf(File::isFile)
            ?.let { Json.decodeFromString<Map<String, String>>(it.readText()) }
            ?: emptyMap()
    return Built(
        listOf("source (the ticket or PR, or {} for none)").filter { "source" !in data } +
            listOf("$DRAWING/ (the HTML of the mockup, with its fonts and art)").filterNot { isDrawn } +
            blanks(JsonObject(data - "texts")) + texts.missing,
        now.filter { (name, hash) -> before[name] != hash }.keys.toList(),
        (before.keys - now.keys).toList(),
        preparation.numbers,
        comparison != null && !isCompared,
    )
}

/** Whether [blocks], or the blocks inside them, have an index. */
private fun hasIndex(blocks: JsonElement?): Boolean =
    (blocks as? JsonArray).orEmpty().any { block ->
        block as JsonObject
        block.string("type") == "index" || hasIndex(block["blocks"]) || hasIndex(block["beside"])
    }

/** Notes that the page of [folder] was published as it is, which is what the next builds are compared with. */
fun published(folder: File) {
    val files = files(folder).ifEmpty { throw Problem("no page in $folder: run build first") }
    folder.resolve(PUBLISHED).writeText(Json.encodeToString(files))
}

/** The files of the page by their path in it, each with the hash of what it holds. */
private fun files(folder: File): Map<String, String> {
    val page = folder.resolve("page")
    return page.walk().filter(File::isFile).sorted().associate { file ->
        val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        file.relativeTo(page).invariantSeparatorsPath to HexFormat.of().formatHex(hash)
    }
}

fun readData(file: File): JsonObject {
    if (!file.isFile) throw Problem("no ${file.name} in ${file.parent}: run new or compare first")
    return try {
        Json.parseToJsonElement(file.readText()) as? JsonObject ?: throw Problem("${file.name}: an object goes here")
    } catch (e: SerializationException) {
        throw Problem("${file.name} is not valid JSON: ${e.message}")
    }
}

fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** The files of the page: the folder ends with only what this build made. */
private class Site(
    private val from: File,
    private val to: File,
) {
    private val made = mutableSetOf<String>()
    private val images = mutableMapOf<String, String>()

    fun write(
        name: String,
        bytes: ByteArray,
    ) {
        made += name
        val file = to.resolve(name)
        file.parentFile.mkdirs()
        file.writeBytes(bytes)
    }

    /** Copies an image given by its path from the folder of the page's data, and says what it is called on the page. */
    fun image(path: String): Pair<String, Raster> {
        if (path.isBlank()) throw Problem("an image has no file yet: write its path, from page.json, in src")
        if (File(path).isAbsolute || ".." in path.split('/')) throw Problem("$path: an image goes beside page.json")
        val file = from.resolve(path)
        if (!file.isFile) throw Problem("no image at $path")
        val bytes = file.readBytes()
        // Without the folder of the comparison's images, which only a file with the same name beside it could clash with.
        val own = File(path).normalize().invariantSeparatorsPath
        val name = "img/" + own.removePrefix("images/")
        images
            .put(
                name,
                own,
            )?.takeIf { it != own }
            ?.let { throw Problem("$it and $own have the same name: change one") }
        write(name, bytes)
        return name to Raster.read(bytes, path)
    }

    fun finish() {
        val files = to.walk().filter(File::isFile).toList()
        files.filter { it.relativeTo(to).invariantSeparatorsPath !in made }.forEach(File::delete)
    }
}

private fun writeTemplate(
    site: Site,
    root: File,
    page: JsonObject,
    name: String,
    description: String,
) {
    // Java and Kotlin have nothing that escapes HTML, and a library for three characters would be one more to update.
    fun escaped(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
    val template = root.resolve(".claude/skills/pages/template")
    val html =
        template
            .resolve("index.html")
            .readText()
            .replace("{{lang}}", escaped(page.string("lang")!!))
            .replace("{{title}}", escaped(name))
            .replace("{{description}}", escaped(description))
    site.write("index.html", html.toByteArray())
    for (file in listOf("page.js", "style.css")) site.write(file, template.resolve(file).readBytes())
    site.write("tokens.css", tokens(root.resolve("design/tokens.json").readText()).toByteArray())
    site.write("logo.svg", root.resolve("design/brand/logo/mark-dark.svg").readBytes())
    for (font in listOf("fredoka.ttf", "atkinson_hyperlegible_next.ttf")) {
        site.write("fonts/$font", root.resolve("app/src/main/res/font/$font").readBytes())
    }
}

/**
 * design/tokens.json as CSS variables. A color follows the theme by itself, and a style of text is one variable for
 * `font` and one each for its size and its line height, for text that has them with another weight.
 */
private fun tokens(json: String): String {
    val tokens = Json.parseToJsonElement(json).jsonObject

    fun JsonObject.list(key: String) = getValue(key).jsonArray.map { it.jsonObject }
    val values =
        listOf("color", "spacing", "radius", "stroke", "shadow").flatMap { group ->
            tokens.getValue(group).jsonObject.list("tokens").map { token ->
                val both = token["value"] as? JsonObject
                token.string("name") to
                    (both?.let { themed(it.string("light")!!, it.string("dark")!!) } ?: token.string("value"))
            }
        }
    val type = tokens.getValue("type").jsonObject
    val families =
        type.getValue("families").jsonObject.keys.map {
            "font-$it" to
                type.getValue("families").jsonObject.string(it)
        }
    val styles =
        type.list("groups").flatMap { group ->
            group.list("styles").flatMap { style ->
                val name = style.string("name")
                val (size, line) = style.string("fontSize") to style.string("lineHeight")
                listOf(
                    name to "${style.string("fontWeight")} $size/$line var(--font-${group.string("family")})",
                    "$name-size" to size,
                    "$name-line" to line,
                )
            }
        }
    return (values + families + styles).joinToString("", ":root {\n", "}\n") { (name, value) -> "  --$name: $value;\n" }
}

/** One value for both themes, which may only differ in the color they end with: the rest is a shadow's place. */
private fun themed(
    light: String,
    dark: String,
): String {
    val place = light.substringBeforeLast(' ', "")
    if (place !=
        dark.substringBeforeLast(' ', "")
    ) {
        throw Problem("design/tokens.json: $light and $dark differ in more than color")
    }
    return "$place light-dark(${light.substringAfterLast(' ')}, ${dark.substringAfterLast(' ')})".trim()
}

/** The places in the data with an empty text, which is how a page starts. A cell of a table or a line of code may be. */
fun blanks(
    json: JsonElement,
    at: String = "",
): List<String> =
    when (json) {
        is JsonObject -> {
            json.filterKeys { it != "rows" && it != "code" }.flatMap { (key, value) ->
                blanks(value, if (at.isEmpty()) key else "$at.$key")
            }
        }

        is JsonArray -> {
            json.flatMapIndexed { index, it -> blanks(it, "$at[$index]") }
        }

        is JsonPrimitive -> {
            if (json.isString && json.content.isBlank()) listOf(at) else emptyList()
        }
    }

/** Puts the number of what each `[[id]]` names in its place, but in lines of code, where brackets are code. */
private fun resolved(
    json: JsonElement,
    numbers: Map<String, String>,
): JsonElement =
    when (json) {
        is JsonObject -> {
            JsonObject(json.mapValues { (key, value) -> if (key == "code") value else resolved(value, numbers) })
        }

        is JsonArray -> {
            JsonArray(json.map { resolved(it, numbers) })
        }

        is JsonPrimitive -> {
            if (!json.isString) {
                json
            } else {
                JsonPrimitive(
                    REFERENCE.replace(json.content) { match ->
                        val id = match.groupValues[1]
                        "[[${numbers[id] ?: throw Problem(
                            "[[$id]] names nothing: no item, image or change has that id",
                        )}]]"
                    },
                )
            }
        }
    }

/** Turns the blocks of the data into what page.js draws: images, code, arrows and numbers in place. */
private class Preparation(
    private val site: Site,
    private val commit: String,
    private val read: (commit: String, path: String) -> String,
) {
    val numbers = mutableMapOf<String, String>()
    private var last = 0

    /** How many points each item has so far, whatever blocks they are in; null for the points outside every item. */
    private val lettered = mutableMapOf<Int?, Int>()

    fun blocks(list: List<JsonElement>) = JsonArray(list.map { block(it.jsonObject, null) })

    private fun block(
        block: JsonObject,
        item: Int?,
    ): JsonObject =
        when (block.string("type")) {
            "item" -> {
                val number = number(block)
                val inner =
                    listOf("blocks", "beside").filter { it in block }.map { key ->
                        key to JsonArray(block.getValue(key).jsonArray.map { block(it.jsonObject, number) })
                    }
                JsonObject(block - "id" + ("number" to JsonPrimitive(number)) + inner)
            }

            "images", "pair", "gallery" -> {
                pictures(block, item)
            }

            "code" -> {
                code(block)
            }

            "diagram" -> {
                diagram(block)
            }

            else -> {
                block
            }
        }

    private fun number(block: JsonObject): Int {
        last++
        name(block, "$last")
        return last
    }

    private fun name(
        block: JsonObject,
        number: String,
    ) {
        // A text over several changes is an id for each of them.
        for (id in block.string("id")?.split(" ") ?: return) {
            if (numbers.put(id, number) != null) throw Problem("two things have the id $id")
        }
    }

    private fun pictures(
        block: JsonObject,
        item: Int?,
    ): JsonObject {
        val isNumbered = (block["numbered"] as? JsonPrimitive)?.content == "true"
        val rasters = mutableListOf<Pair<Raster?, Raster?>>()
        val images =
            block.getValue("images").jsonArray.map { json ->
                val number = if (isNumbered) mapOf("number" to JsonPrimitive(number(json.jsonObject))) else emptyMap()
                val (image, before, after) = picture(json.jsonObject)
                rasters += before to after
                JsonObject(image - "id" + number)
            }
        val size = images.firstOrNull()?.get("size") ?: throw Problem("a block of images has no image")
        val points =
            block["points"]
                ?.jsonArray
                ?.map { point ->
                    val index = lettered.getOrDefault(item, 0)
                    lettered[item] = index + 1
                    val id = "${item ?: ""}${letters(index)}"
                    name(point.jsonObject, id)
                    JsonObject(marked(point.jsonObject, images, rasters) + ("id" to JsonPrimitive(id)))
                }?.let { numbered(it, rasters) }
        return JsonObject(
            block + mapOf("images" to JsonArray(images), "size" to size) +
                listOfNotNull(points?.let { "points" to JsonArray(it) }),
        )
    }

    private fun picture(json: JsonObject): Triple<JsonObject, Raster?, Raster?> {
        val files =
            listOf("src", "before", "after")
                .mapNotNull { key ->
                    json.string(key)?.let { key to site.image(it) }
                }.toMap()
        val shown = (files["src"] ?: files["after"] ?: files["before"])?.second ?: throw Problem("an image has no src")
        val before = files["before"]?.second
        val image =
            json +
                files.mapValues { JsonPrimitive(it.value.first) } +
                ("size" to size(shown)) +
                listOfNotNull(before?.takeIf { it.size != shown.size }?.let { "sizeBefore" to size(it) }) +
                listOfNotNull(
                    json["images"]?.let { all ->
                        "images" to
                            JsonArray(all.jsonArray.map { picture(it.jsonObject).first })
                    },
                )
        return Triple(JsonObject(image), before, shown)
    }

    private fun size(raster: Raster) = JsonArray(listOf(JsonPrimitive(raster.width), JsonPrimitive(raster.height)))

    /** The points with where each number goes on each image. */
    private fun numbered(
        points: List<JsonObject>,
        rasters: List<Pair<Raster?, Raster?>>,
    ): List<JsonObject> {
        val sides =
            rasters.mapIndexed { image, (before, after) ->
                val marks =
                    points.withIndex().mapNotNull { (index, point) ->
                        val isHere = point.string("image")?.let { it == "$image" } ?: true
                        val new = after?.let { raster -> place(point["at"], image, rasters.size)?.let { raster to it } }
                        val old =
                            before?.let { raster ->
                                place(point["atBefore"] ?: point["at"], image, rasters.size)?.let { raster to it }
                            }
                        listOfNotNull(new, old).takeIf { isHere && it.isNotEmpty() }?.let { index to Mark(it) }
                    }
                marks.map { it.first }.zip(numberPlaces(marks.map { it.second })).toMap()
            }
        return points.mapIndexed { index, point ->
            if ("at" !in point) return@mapIndexed point
            JsonObject(point + ("place" to JsonArray(sides.map { JsonPrimitive(it[index]) })))
        }
    }

    private fun place(
        json: JsonElement?,
        index: Int,
        count: Int,
    ): Box? {
        val isEach = json is JsonArray && json.firstOrNull().let { it is JsonArray || it is JsonNull }
        if (isEach && (json as JsonArray).size != count) {
            throw Problem("a point has ${json.size} places for $count images: write null for an image without it")
        }
        val value = if (isEach) (json as JsonArray)[index] else json
        return (value as? JsonArray)?.let {
            Box.parse(it.joinToString(","))
                ?: throw Problem("a place is [x, y, width, height] in pixels of the image, not $it")
        }
    }

    /** A point with its crop, which a mark on one image has and one repeated on every image asks for. */
    private fun marked(
        point: JsonObject,
        images: List<JsonObject>,
        rasters: List<Pair<Raster?, Raster?>>,
    ): JsonObject {
        val only = point["image"]?.let { imageIndex(it as JsonPrimitive, images) }
        val at = point["at"] ?: return JsonObject(point + listOfNotNull(only?.let { "image" to JsonPrimitive(it) }))
        val side = point.string("only")

        fun places(json: JsonElement?) = images.indices.map { place(json, it, images.size) }
        val new = if (side == "before") images.map { null } else places(at)
        val old = if (side == "after") images.map { null } else places(point["atBefore"] ?: at)
        val crops =
            images.indices.map { index ->
                val (before, after) = rasters[index]
                if (only != null && index != only) return@map null
                val now =
                    (new[index] ?: old[index])?.let { box ->
                        (
                            if (side ==
                                "before"
                            ) {
                                before
                            } else {
                                after
                            }
                        )?.crop(box)
                    }
                val then = (old[index] ?: new[index])?.let { box -> before?.crop(box) }
                // Enlarged on one side only, there would be nothing to compare it with.
                now?.to(then)?.takeIf { before == null || side != null || then != null }
            }
        val added = mutableMapOf<String, JsonElement>()
        if (only != null) added["image"] = JsonPrimitive(only)
        if (side != null && rasters.any { it.first != null }) {
            added["at"] = JsonArray(new.map(::json))
            added["atBefore"] = JsonArray(old.map(::json))
        }
        val asked = (point["crop"] as? JsonPrimitive)?.booleanOrNull
        if (asked ?: ("crop" !in point && only != null) && crops.any { it != null }) {
            added["crop"] = JsonArray(crops.map { json(it?.first) })
            if (side == null && crops.any { it?.second != null && it.second != it.first }) {
                added["cropBefore"] = JsonArray(crops.map { json(it?.second) })
            }
        }
        return JsonObject(point.filterKeys { it != "crop" || asked == null } + added)
    }

    private fun Raster.crop(box: Box) = cropAround(box, size)

    private fun imageIndex(
        image: JsonPrimitive,
        images: List<JsonObject>,
    ): Int {
        val index = images.indexOfFirst { it.string("label").equals(image.content, ignoreCase = true) }
        if (index >= 0) return index
        return image.content.toIntOrNull()?.takeIf { it in images.indices }
            ?: throw Problem("no image called ${image.content}")
    }

    private fun code(block: JsonObject): JsonObject {
        val path = block.string("path") ?: return block
        val range = block.string("lines") ?: return block
        val (first, end) = range.split("-").map { it.trim().toIntOrNull() }.let { it.first() to it.last() }
        val lines = read(commit, path).removeSuffix("\n").lines()
        if (first == null || end == null || first !in 1..end || end > lines.size) {
            throw Problem("$path has ${lines.size} lines, not $range")
        }
        val shown = lines.subList(first - 1, end)
        val indentation =
            shown.filter(String::isNotBlank).minOfOrNull { line -> line.indexOfFirst { !it.isWhitespace() } } ?: 0
        return JsonObject(
            block - "lines" +
                mapOf(
                    "from" to JsonPrimitive(first),
                    "code" to JsonArray(shown.map { JsonPrimitive(it.drop(indentation).trimEnd()) }),
                ),
        )
    }

    /** Arrows written as `from -> to: text`, and a box for each name they use. */
    private fun diagram(block: JsonObject): JsonObject {
        val arrows =
            block.getValue("arrows").jsonArray.map { arrow ->
                if (arrow is JsonObject) return@map arrow
                val text = (arrow as JsonPrimitive).content
                val (ends, label) = text.split(": ", limit = 2).let { it[0] to it.getOrNull(1) }
                val names = ends.split("->").map(String::trim)
                if (names.size != 2 || names.any(String::isEmpty)) {
                    throw Problem("an arrow is \"from -> to\" or \"from -> to: text\", not \"$text\"")
                }
                val parts = mapOf("from" to names[0], "to" to names[1], "text" to label)
                JsonObject(parts.filterValues { it != null }.mapValues { JsonPrimitive(it.value) })
            }
        arrows.firstOrNull { it.string("from") == it.string("to") }?.let {
            throw Problem("an arrow goes from ${it.string("from")} to itself: say that in the box's note")
        }
        val given = block["boxes"]?.jsonArray.orEmpty().map { it.jsonObject }
        val named =
            arrows.flatMap { listOf(it.string("from")!!, it.string("to")!!) }.distinct() -
                given.map { it.string("id")!! }.toSet()
        val boxes =
            given.map { JsonObject(mapOf("text" to it.getValue("id")) + it) } +
                named.map { name -> JsonObject(listOf("id", "text").associateWith { JsonPrimitive(name) }) }
        return JsonObject(block + mapOf("arrows" to JsonArray(arrows), "boxes" to JsonArray(boxes)))
    }
}

fun json(box: Box?): JsonElement =
    if (box == null) JsonNull else JsonArray(listOf(box.x, box.y, box.width, box.height).map(::JsonPrimitive))

/** a, b, ..., z, aa, ab, ... */
private fun letters(index: Int): String = (if (index >= 26) letters(index / 26 - 1) else "") + ('a' + index % 26)
