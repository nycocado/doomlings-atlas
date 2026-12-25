package dev.nycocado.atlas.pages

import java.io.File

/** Everything a comparison found, for the agent that is about to look at it. Nothing is left out, however long. */
fun report(
    comparison: Comparison,
    folder: File,
): String =
    buildString {
        val shots = comparison.shots
        val counts = shots.groupingBy { it.status }.eachCount()
        appendLine("${comparison.head.take(7)} against ${comparison.base.take(7)}, in $folder")
        appendLine(
            "${shots.size} images: ${Status.entries.filter {
                it in counts
            }.joinToString { "${counts[it]} ${it.said}" }}",
        )

        val shown = comparison.screens.filter { it.changes.isNotEmpty() }
        if (shown.isNotEmpty()) {
            appendLine(
                "\nCHANGED: open look/<id>.png of each change, before on the left and after on the right",
            )
        }
        for (screen in shown) {
            append("${screen.name}: ${variants(screen, comparison)}")
            shots[screen.shots.first()].renamedFrom?.let { append(", was called $it") }
            if (screen.unchanged.isNotEmpty()) {
                append(
                    "; not changed: ${screen.unchanged.joinToString { it.ifEmpty { "the plain one" } }}",
                )
            }
            appendLine()
            var last = ""
            for (id in screen.changes) {
                val change = comparison.change(id)
                appendLine("  $id  ${places(change, comparison)}")
                val also =
                    change
                        .alsoIn(
                            comparison,
                        ).joinToString { "${it.name} (${variantsWith(change, it, comparison)})" }
                if (also.isNotEmpty()) appendLine("    also in ${if (also == last) "the same ones" else also}")
                last = also
            }
        }
        val covered =
            (comparison.screens - shown.toSet())
                .flatMap { it.shots }
                .map(shots::get)
                .filter { it.status == Status.CHANGED }
        if (covered.isNotEmpty()) {
            appendLine("\nNOTHING OF THEIR OWN: the page only names them, under the change they share")
            appendLine("Each file has the one before beside it, ending in -before.png")
            for ((screen, own) in covered.groupBy { it.screen }) {
                appendLine("$screen: ${own.joinToString { it.file(false) }}")
            }
        }
        for (status in listOf(Status.NEW, Status.GONE)) {
            val own = comparison.screens.filter { screen -> screen.shots.any { shots[it].status == status } }
            if (own.isEmpty()) continue
            appendLine(if (status == Status.NEW) "\nNEW: open each image" else "\nGONE")
            for (screen in own) {
                val files =
                    screen.shots.map(shots::get).filter { it.status == status }.map {
                        it.file(status == Status.GONE)
                    }
                appendLine("${screen.name}: ${files.joinToString()}")
            }
        }
        val same = shots.filter { it.status == Status.SAME }
        if (same.isNotEmpty()) {
            appendLine("\nSAME PIXELS, only the file differs: ${same.joinToString { it.file(false) }}")
        }
    }.trimEnd()

private val Status.said
    get() =
        when (this) {
            Status.CHANGED -> "changed"
            Status.NEW -> "new"
            Status.GONE -> "gone"
            Status.SAME -> "with the same pixels"
        }

private fun variants(
    screen: Screen,
    comparison: Comparison,
) = screen.shots
    .map(comparison.shots::get)
    .filter {
        it.status == Status.CHANGED
    }.joinToString { it.variant.ifEmpty { "one image" } }

private fun variantsWith(
    change: Change,
    screen: Screen,
    comparison: Comparison,
) = change.places
    .filter {
        it.shot in screen.shots
    }.joinToString { comparison.shots[it.shot].variant.ifEmpty { "one image" } }

/** The place of a change, said once for the images that have it at the same one. */
private fun places(
    change: Change,
    comparison: Comparison,
): String =
    lookedAt(change, comparison)
        .groupBy({ place(it.difference) }, { comparison.shots[it.shot].variant })
        .entries
        .joinToString("; ") { (place, variants) ->
            if (variants.any(String::isEmpty)) place else "$place in ${variants.joinToString()}"
        }

private fun place(difference: Difference): String {
    fun said(box: Box) = "${box.width}x${box.height} at ${box.x},${box.y}"
    val (before, after) = difference.before to difference.after
    if (difference.kind == Difference.Kind.MOVED) {
        val end =
            difference.edge
                ?.let { ", with ${it.height} px of content coming in or going out at its end" }
                .orEmpty()
        return "moved ${difference.by.joinToString(
            "/",
        ) { if (it < 0) "${-it} px up" else "$it px down" }}, ${said(after!!)}$end"
    }
    return when {
        before == null -> "added ${said(after!!)}"
        after == null -> "removed ${said(before)}"
        before == after -> "changed ${said(after)}"
        else -> "changed from ${said(before)} to ${said(after)}"
    }
}
