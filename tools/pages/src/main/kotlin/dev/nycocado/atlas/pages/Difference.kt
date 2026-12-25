package dev.nycocado.atlas.pages

import kotlinx.serialization.Serializable

// Pixels apart at which two differences are still one change: less than the space between two icons of the dock, more
// than the space between two words or two lines of a text.
private const val TOGETHER = 24
private const val CELL = 8

// The least that has to match, in rows unlike each other, to say that a part of the screen moved: the rows between two
// lines of a text all look the same, and match anywhere.
private const val MOVED_ROWS = 12

/**
 * One difference between two versions of an image. [before] and [after] are its place in each; one of them is null when
 * the change is only in the other. For a move, [by] has how many pixels down each part went, and [edge] is what came
 * into view or went out of it at the end of what moved.
 */
@Serializable
data class Difference(
    val kind: Kind,
    val before: Box?,
    val after: Box?,
    val by: List<Int> = emptyList(),
    val edge: Box? = null,
) {
    enum class Kind { CHANGED, MOVED }

    val place get() = after ?: before!!

    companion object {
        fun changed(at: Box) = Difference(Kind.CHANGED, at, at)

        fun moved(
            before: Box,
            after: Box,
            by: List<Int>,
        ) = Difference(Kind.MOVED, before, after, by)
    }
}

/** Every difference between two versions of an image, from top to bottom, with the move last. */
fun differences(
    before: Raster,
    after: Raster,
): List<Difference> {
    val columns = differingColumns(before, after)
    if (columns.isEmpty()) return emptyList()
    val whole = Alignment(before, after, columns.first().first..columns.last().last)
    val bands = if (columns.size > 1) columns.map { Alignment(before, after, it) } else emptyList()
    // Side by side, a pane can move while the other stays: only then do its columns explain more by themselves.
    val apart = bands.any { it.moves } && bands.sumOf { it.unexplained } < whole.unexplained * 0.7
    val found = if (apart) bands.map { it.differences() } else listOf(whole.differences())
    val moves = found.flatten().filter { it.kind == Difference.Kind.MOVED }
    val changes = found.flatten().filter { it.kind == Difference.Kind.CHANGED }
    val move =
        moves.reduceOrNull { a, b ->
            Difference(
                Difference.Kind.MOVED,
                a.before!! + b.before!!,
                a.after!! + b.after!!,
                (a.by + b.by).distinct(),
                listOfNotNull(a.edge, b.edge).reduceOrNull(Box::plus),
            )
        }
    return (changes.sortedWith(compareBy({ it.place.y }, { it.place.x })) + listOfNotNull(move))
        .ifEmpty { listOf(Difference.changed(Box(whole.columns.first, 0, whole.width, after.height))) }
}

/** The runs of columns with a difference at the same place, split where at least [TOGETHER] columns are equal. */
private fun differingColumns(
    before: Raster,
    after: Raster,
): List<IntRange> {
    val width = maxOf(before.width, after.width)
    val height = maxOf(before.height, after.height)
    val differs = BooleanArray(width)
    for (y in 0 until height) {
        for (x in 0 until width) if (!differs[x] && before.at(x, y) != after.at(x, y)) differs[x] = true
    }
    val runs = mutableListOf<IntRange>()
    for (x in differs.indices.filter { differs[it] }) {
        val last = runs.lastOrNull()
        if (last != null && x - last.last <= TOGETHER) runs[runs.lastIndex] = last.first..x else runs += x..x
    }
    return runs
}

/** Rows equal in both images: [length] rows from [before] in one and from [after] in the other. */
private class Run(
    val before: Int,
    val after: Int,
    val length: Int,
) {
    val offset get() = after - before
}

/** The rows between two runs, which have no equal in the other image. */
private class Gap(
    val before: IntRange,
    val after: IntRange,
    val previous: Run?,
    val next: Run?,
)

/** The two images, [columns] only, with the rows of one matched to the rows of the other. */
private class Alignment(
    private val before: Raster,
    private val after: Raster,
    val columns: IntRange,
) {
    val width = columns.last - columns.first + 1
    private val runs = matchedRuns()
    private val gaps = gapsBetween(runs)

    // The rows of each image, from the first part that moved on, that didn't move with it: a bar over a list breaks
    // the rows of the list on both its sides, and where the list is plain they match as if it had stayed.
    private val loose = looseRows()
    private val changes = Clusters()
    private val edge = Bounds()

    val moves get() = runs.any { it.offset != 0 }
    var unexplained = 0
        private set

    init {
        // The gaps of the same length come last, so a gap closed as one box holds only its own pixels.
        gaps.sortedBy { it.before.count() == it.after.count() }.forEach(::explain)
    }

    fun differences(): List<Difference> {
        val found = changes.boxes().map { (old, new) -> Difference(Difference.Kind.CHANGED, old, new) }
        val moved = runs.filter { it.offset != 0 }.mapNotNull(::drawnPart)
        if (moved.isEmpty()) return found
        return found +
            Difference(
                Difference.Kind.MOVED,
                moved.map { it.first }.reduce(Box::plus),
                moved.map { it.second }.reduce(Box::plus),
                runs.map { it.offset }.filter { it != 0 }.distinct(),
                edge.box(),
            )
    }

    /** The place of a run in both images, without the empty rows at its ends. */
    private fun drawnPart(run: Run): Pair<Box, Box>? {
        val drawn = (0 until run.length).filter { isDrawn(run.after + it) }
        if (drawn.isEmpty()) return null
        val box = Box(columns.first, run.after + drawn.first(), width, drawn.last() - drawn.first() + 1)
        return box.down(-run.offset) to box
    }

    /** Finds what changed in the rows of [gap], which are all that isn't equal or moved as a whole. */
    private fun explain(gap: Gap) {
        // Rows of something that stays, over a part that moves, match where they are: what moved goes on after them.
        val above = runs.lastOrNull { it.offset != 0 && it.after < gap.after.first }
        val offset = (gap.previous?.takeIf { it.offset != 0 } ?: above ?: gap.previous ?: gap.next)?.offset ?: 0
        val sameLength = gap.before.count() == gap.after.count()
        if (offset == 0 && sameLength && (gap.next?.offset ?: 0) == 0) {
            for (y in gap.after) {
                for (x in columns) if (before.at(x, y) != after.at(x, y)) change(x, y, y, y)
            }
            return
        }
        // What stays over a part that moves, such as the dock over a list, breaks its rows: there each pixel is
        // looked up both where it was and where it moved to, among the rows that didn't move.
        val offsets = setOf(offset, gap.next?.offset ?: offset, 0)
        // At the end of what moved, what the edge of the screen or something that stays now hides or uncovers.
        val ends = gap.previous != null && offset != 0 && gap.next?.offset != offset
        var found = 0
        for (y in gap.after) {
            for (x in columns) {
                val pixel = after.at(x, y)
                if (offsets.any {
                        (y - it in gap.before || y - it in loose.first) && before.at(
                            x,
                            y - it,
                        ) == pixel
                    }
                ) {
                    continue
                }
                if (!sameLength && pixel == after.paper) continue
                if (ends && isOver(before, after, x, y - offset)) {
                    edge.add(x, y)
                } else {
                    found++
                    change(x, y, if (sameLength) y - offset else null, y)
                }
            }
        }
        for (y in gap.before) {
            for (x in columns) {
                val pixel = before.at(x, y)
                if (offsets.any {
                        (y + it in gap.after || y + it in loose.second) && after.at(
                            x,
                            y + it,
                        ) == pixel
                    }
                ) {
                    continue
                }
                if (!sameLength && pixel == before.paper) continue
                if (ends && isOver(after, before, x, y + offset)) {
                    edge.add(x, y)
                } else {
                    found++
                    change(x, y + offset, y, if (sameLength) y + offset else null)
                }
            }
        }
        if (found == 0 && !sameLength && isCause(gap)) addSpace(gap)
        // A block that grew, shrank, came or went is one change, whatever the pieces it is made of.
        if (!sameLength) changes.joinLast()
    }

    /** Whether a place of [image] is past its end, or under something that stayed where it is in [other]. */
    private fun isOver(
        image: Raster,
        other: Raster,
        x: Int,
        y: Int,
    ): Boolean {
        val pixel = image.at(x, y) ?: return true
        return y in loose.first && y in loose.second && pixel != image.paper && pixel == other.at(x, y)
    }

    /** Whether the space that grew or shrank in [gap] moved what follows, instead of making up for a move. */
    private fun isCause(gap: Gap): Boolean =
        if (gap.next != null) gap.next.offset != 0 else before.height != after.height

    private fun addSpace(gap: Gap) {
        fun box(rows: IntRange) = if (rows.isEmpty()) null else Box(columns.first, rows.first, width, rows.count())
        changes.addSpace(box(gap.before), box(gap.after))
    }

    /** A pixel that changed: its row in each image, null where it has none, and the [row] that says what is near it. */
    private fun change(
        x: Int,
        row: Int,
        old: Int?,
        new: Int?,
    ) {
        unexplained++
        changes.add(x, row, old, new)
    }

    private fun matchedRuns(): List<Run> {
        val old = rowKeys(before)
        val new = rowKeys(after)
        val matched = commonRows(old, new)
        val runs = mutableListOf<Run>()
        for ((b, a) in matched) {
            val last = runs.lastOrNull()
            if (last != null && last.before + last.length == b && last.after + last.length == a) {
                runs[runs.lastIndex] = Run(last.before, last.after, last.length + 1)
            } else {
                runs += Run(b, a, 1)
            }
        }
        // A few equal rows far from their place are a coincidence, such as the space between two lines of a text.
        return runs.filter { it.offset == 0 || drawnRows(it, new) >= MOVED_ROWS }
    }

    private fun drawnRows(
        run: Run,
        keys: LongArray,
    ) = (run.after until run.after + run.length).filter(::isDrawn).distinctBy(keys::get).size

    private fun isDrawn(row: Int) = columns.any { after.at(it, row) != after.paper }

    private fun looseRows(): Pair<Set<Int>, Set<Int>> {
        val moved = runs.filter { it.offset != 0 }
        val first = moved.firstOrNull() ?: return emptySet<Int>() to emptySet()
        return (first.before until before.height).toSet() - moved.flatMap { it.before until it.before + it.length } to
            (first.after until after.height).toSet() - moved.flatMap { it.after until it.after + it.length }
    }

    private fun rowKeys(raster: Raster) =
        LongArray(raster.height) { y ->
            columns.fold(
                1125899906842597L,
            ) { key, x -> key * 1_000_003 + (raster.at(x, y)?.toLong() ?: Long.MIN_VALUE) }
        }

    private fun gapsBetween(runs: List<Run>): List<Gap> {
        val ends = listOf(null) + runs + null
        return ends
            .zipWithNext { previous, next ->
                val fromBefore = previous?.let { it.before + it.length } ?: 0
                val fromAfter = previous?.let { it.after + it.length } ?: 0
                Gap(
                    fromBefore until (next?.before ?: before.height),
                    fromAfter until (next?.after ?: after.height),
                    previous,
                    next,
                )
            }.filterNot { it.before.isEmpty() && it.after.isEmpty() }
    }
}

// What jumping to other rows costs, in equal rows: without it, rows all alike match across half the screen.
private const val JUMP = 8

/**
 * The best list of rows that are in both images in the same order, as pairs of their positions. Handwritten because Java
 * and Kotlin have no diff, and the libraries that do look only for the most equal rows: they don't charge for a jump.
 */
private fun commonRows(
    old: LongArray,
    new: LongArray,
): List<Pair<Int, Int>> {
    var start = 0
    while (start < minOf(old.size, new.size) && old[start] == new[start]) start++
    var tail = 0
    while (tail < minOf(old.size, new.size) - start && old[old.size - 1 - tail] == new[new.size - 1 - tail]) tail++
    val rows = old.size - start - tail
    val columns = new.size - start - tail

    fun same(
        i: Int,
        j: Int,
    ) = i < rows && j < columns && old[start + i] == new[start + j]

    // The best score from row i of the old part and row j of the new one, right after a match and after a jump.
    val going = Array(rows + 1) { IntArray(columns + 1) }
    val jumping = Array(rows + 1) { IntArray(columns + 1) }
    for (i in rows downTo 0) {
        for (j in columns downTo 0) {
            val skip = maxOf(if (i < rows) jumping[i + 1][j] else 0, if (j < columns) jumping[i][j + 1] else 0)
            val match = if (same(i, j)) 1 + going[i + 1][j + 1] else 0
            jumping[i][j] = maxOf(skip, match - JUMP)
            going[i][j] = maxOf(jumping[i][j], match)
        }
    }
    val middle = mutableListOf<Pair<Int, Int>>()
    var i = 0
    var j = 0
    var after = true
    while (i < rows && j < columns) {
        val match = if (same(i, j)) 1 + going[i + 1][j + 1] else 0
        when {
            match > 0 && match - (if (after) 0 else JUMP) >= jumping[i][j] -> {
                middle += start + i++ to start + j++
                after = true
            }

            else -> {
                after = false
                if (jumping[i + 1][j] >= jumping[i][j + 1]) i++ else j++
            }
        }
    }
    return List(start) { it to it } + middle + List(tail) { old.size - tail + it to new.size - tail + it }
}

/** The smallest box around the pixels added to it. */
private class Bounds {
    private var left = Int.MAX_VALUE
    private var top = Int.MAX_VALUE
    private var right = -1
    private var bottom = -1

    fun add(
        x: Int,
        y: Int,
    ) {
        left = minOf(left, x)
        top = minOf(top, y)
        right = maxOf(right, x)
        bottom = maxOf(bottom, y)
    }

    fun add(other: Bounds) {
        left = minOf(left, other.left)
        top = minOf(top, other.top)
        right = maxOf(right, other.right)
        bottom = maxOf(bottom, other.bottom)
    }

    fun box() = if (right < 0) null else Box(left, top, right - left + 1, bottom - top + 1)
}

/** Pixels that differ, joined into boxes when they are [TOGETHER] or less apart. */
private class Clusters {
    private class Part(
        val before: Bounds = Bounds(),
        val after: Bounds = Bounds(),
    )

    private val cells = LinkedHashMap<Pair<Int, Int>, Part>()
    private val done = mutableListOf<Pair<Box?, Box?>>()

    fun add(
        x: Int,
        row: Int,
        before: Int?,
        after: Int?,
    ) {
        val part = cells.getOrPut(x / CELL to Math.floorDiv(row, CELL)) { Part() }
        if (before != null) part.before.add(x, before)
        if (after != null) part.after.add(x, after)
    }

    fun addSpace(
        before: Box?,
        after: Box?,
    ) {
        done += before to after
    }

    /** Closes what was added since the last time as one box, however far apart. */
    fun joinLast() {
        val whole = Part()
        cells.values.forEach {
            whole.before.add(it.before)
            whole.after.add(it.after)
        }
        if (cells.isNotEmpty()) done += whole.before.box() to whole.after.box()
        cells.clear()
    }

    fun boxes(): List<Pair<Box?, Box?>> {
        val left = LinkedHashMap(cells)
        val reach = -TOGETHER / CELL..TOGETHER / CELL
        val found = mutableListOf<Pair<Box?, Box?>>()
        while (left.isNotEmpty()) {
            val first = left.keys.first()
            val whole = left.remove(first)!!
            val waiting = ArrayDeque(listOf(first))
            while (waiting.isNotEmpty()) {
                val (x, y) = waiting.removeFirst()
                for (dx in reach) {
                    for (dy in reach) {
                        val cell = x + dx to y + dy
                        val part = left.remove(cell) ?: continue
                        whole.before.add(part.before)
                        whole.after.add(part.after)
                        waiting += cell
                    }
                }
            }
            found += whole.before.box() to whole.after.box()
        }
        return found + done
    }
}
