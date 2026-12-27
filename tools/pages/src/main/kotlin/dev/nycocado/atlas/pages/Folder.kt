package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import java.io.File
import javax.imageio.ImageIO

const val COMPARISON = "comparison.json"

private val format = Json { ignoreUnknownKeys = true }

fun decodeComparison(text: String) = format.decodeFromString<Comparison>(text)

/** Leaves in [folder] what the agent and the page need: the comparison, its images, and a sheet for each change. */
fun save(
    comparison: Comparison,
    versions: List<Version>,
    folder: File,
) {
    folder.resolve("images").deleteRecursively()
    folder.resolve("look").deleteRecursively()
    val byPath = versions.associateBy { it.afterPath ?: it.beforePath }
    for (shot in comparison.shots) {
        val version = byPath.getValue(shot.path)
        if (shot.before != null && shot.status != Status.SAME) write(folder.resolve(shot.file(true)), version.before())
        if (shot.after != null) write(folder.resolve(shot.file(false)), version.after())
    }
    for (change in comparison.changes) {
        val sheet = sheet(rows(change, comparison, folder))
        val file = folder.resolve("look/${change.id}.png")
        file.parentFile.mkdirs()
        ImageIO.write(sheet, "png", file)
    }
    folder.resolve(COMPARISON).writeText(format.encodeToString(Comparison.serializer(), comparison))
}

private fun write(
    file: File,
    bytes: ByteArray,
) {
    file.parentFile.mkdirs()
    file.writeBytes(bytes)
}

/** The images of a change's own screen that show it, before on the left and after on the right. */
fun lookedAt(
    change: Change,
    comparison: Comparison,
) = change.places.filter { comparison.shots[it.shot].screen == change.screen }

private fun rows(
    change: Change,
    comparison: Comparison,
    folder: File,
): List<List<Piece>> =
    lookedAt(change, comparison).map { place ->
        val shot = comparison.shots[place.shot]
        val (before, after) =
            listOf(shot.file(true), shot.file(false)).map { Raster.read(folder.resolve(it).readBytes(), it) }
        val (old, new) = place.difference.before to place.difference.after
        val crops = cropAround(old ?: new!!, before.size) to cropAround(new ?: old!!, after.size)
        if (change.kind == Difference.Kind.MOVED || crops.first == null || crops.second == null) {
            listOf(Piece(before, outlined = old), Piece(after, outlined = new))
        } else {
            listOf(Piece(before, crops.first!!), Piece(after, crops.second!!))
        }
    }
