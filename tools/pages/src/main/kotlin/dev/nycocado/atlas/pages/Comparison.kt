package dev.nycocado.atlas.pages

import kotlinx.serialization.Serializable

/** A saved image at the base and at the head of a PR. It has no path where it doesn't exist. */
class Version(
    val beforePath: String?,
    val afterPath: String?,
    val before: () -> ByteArray,
    val after: () -> ByteArray,
)

enum class Status { CHANGED, NEW, GONE, SAME }

/** One saved image that the PR touched, [variant] being its theme or font scale. */
@Serializable
data class Shot(
    val screen: String,
    val variant: String,
    val status: Status,
    val path: String,
    val renamedFrom: String? = null,
    val before: Size? = null,
    val after: Size? = null,
) {
    fun file(isBefore: Boolean): String {
        val parts =
            listOf(
                screen,
                variant.replace("%", "").replace(Regex("[^A-Za-z0-9]+"), "-"),
                if (isBefore) "before" else "",
            )
        return "images/" + parts.map { it.trim('-') }.filter(String::isNotEmpty).joinToString("-") + ".png"
    }
}

/** Where a change is in one of the images it shows in, by the position of that image in [Comparison.shots]. */
@Serializable
data class Place(
    val shot: Int,
    val difference: Difference,
)

/** One change, however many images show it. It is shown on [screen]; its [places] are in every image that has it. */
@Serializable
data class Change(
    val id: String,
    val screen: String,
    val places: List<Place>,
) {
    val kind get() = places.first().difference.kind

    fun alsoIn(comparison: Comparison): List<Screen> {
        val names = places.map { comparison.shots[it.shot].screen }.toSet() - screen
        return comparison.screens.filter { it.name in names }
    }
}

/** The light, dark and 200% images of a preview, with the [changes] shown on it, by id. */
@Serializable
data class Screen(
    val name: String,
    val shots: List<Int>,
    val changes: List<String>,
    val unchanged: List<String>,
)

@Serializable
data class Comparison(
    val shots: List<Shot>,
    val changes: List<Change>,
    val screens: List<Screen>,
    val base: String = "",
    val head: String = "",
    val pr: Int? = null,
) {
    fun change(id: String) = changes.first { it.id == id }

    /** The images of [screen] that exist only before or only after, which no change shows. */
    fun alone(screen: Screen) =
        screen.shots.map(shots::get).filter { it.status == Status.NEW || it.status == Status.GONE }

    /** Whether the page has a place for [screen] itself. The others are named where their changes are shown. */
    fun isShown(screen: Screen) = screen.changes.isNotEmpty() || alone(screen).isNotEmpty()
}

/** What the file name of a saved image says: `<Preview>Screenshot[_<name of the preview>]_<hash>_<index>.png`. */
data class ShotName(
    val screen: String,
    val variant: String,
) {
    companion object {
        private val NAME = Regex("""(.+?)(?:Screenshot)?(?:_([^_]+))?_[0-9a-f]+_(\d+)\.png""")
        private const val LARGE = "FontScale200"
        private val ORDER = listOf("", "light", "dark", "200%")

        fun of(path: String): ShotName {
            val file = path.substringAfterLast('/')
            val match = NAME.matchEntire(file) ?: return ShotName(file.removeSuffix(".png"), "")
            val (preview, name, index) = match.destructured
            val variant =
                listOf(
                    if (LARGE in preview) "200%" else "",
                    name.lowercase(),
                    if (index == "0") "" else "#$index",
                )
            return ShotName(preview.replace(LARGE, ""), variant.filter(String::isNotEmpty).joinToString(" "))
        }

        val byVariant = compareBy<String>({ ORDER.indexOf(it).let { at -> if (at < 0) ORDER.size else at } }, { it })
    }
}

/**
 * Which image before is which one after. The hash of a file name changes with the parameters of the preview, so the
 * rest of the name decides first, and then what git takes for a rename.
 */
fun pairs(
    before: List<String>,
    after: List<String>,
    renames: Map<String, String>,
): List<Pair<String?, String?>> {
    fun key(path: String) = path.substringBeforeLast('/') to ShotName.of(path)

    val left = after.toMutableList()
    val paired =
        before.associateWith { old ->
            (left.find { it == old } ?: left.find { key(it) == key(old) })?.also(left::remove)
        }
    return before.map { old -> old to (paired[old] ?: renames[old]?.takeIf(left::remove)) } + left.map { null to it }
}

/** Compares every image and joins what is the same change. [unchanged] are the paths the PR didn't touch. */
fun compare(
    versions: List<Version>,
    unchanged: List<String> = emptyList(),
): Comparison {
    val names = Names(versions.map { it.afterPath ?: it.beforePath!! } + unchanged)
    val found =
        withOwnFiles(
            versions
                .map { look(it, names) }
                .sortedWith(compareBy(Looked::screen).thenBy(ShotName.byVariant) { it.shot.variant }),
        )
    val shots = found.map { it.shot }
    val groups = Groups(found).all()
    val homes = homes(groups, shots)
    val taken = mutableSetOf<String>()
    val changes =
        groups
            .mapIndexed { index, seen ->
                val screen = homes.getValue(index)
                val places = seen.sortedBy { if (shots[it.shot].screen == screen) it.shot else shots.size + it.shot }
                Change(id(screen, places.first(), taken), screen, places.map { Place(it.shot, it.difference) })
            }.sortedWith(
                compareBy({ it.screen }, { it.kind }, {
                    it.places[0]
                        .difference.place.y
                }),
            )
    val screens =
        shots.indices.groupBy { shots[it].screen }.map { (name, own) ->
            Screen(
                name,
                own,
                changes.filter { it.screen == name }.map { it.id },
                unchanged
                    .map(names::of)
                    .filter { it.screen == name }
                    .map { it.variant }
                    .sortedWith(ShotName.byVariant),
            )
        }
    return Comparison(shots, changes, screens)
}

/** The names of saved images, with as much of their folders as tells apart the previews with the same name. */
private class Names(
    paths: List<String>,
) {
    /** How many folders, from the last one up, go in the name of each preview: none when only one has it. */
    private val depths =
        paths.groupBy({ ShotName.of(it).screen }, { it.substringBeforeLast('/') }).mapValues { (_, all) ->
            val folders = all.distinct()
            val deepest = folders.maxOf { it.split('/').size }
            (0..deepest).first { depth ->
                depth == deepest ||
                    folders.distinctBy { last(it, depth) }.size == folders.size
            }
        }

    fun of(path: String): ShotName {
        val name = ShotName.of(path)
        val folders = last(path.substringBeforeLast('/'), depths.getValue(name.screen))
        return name.copy(screen = (folders + name.screen).joinToString("."))
    }

    private fun last(
        folder: String,
        depth: Int,
    ) = folder.split('/').takeLast(depth)
}

/** Numbers the variants that only the hash in the name of their files tells apart, or one would replace the other. */
private fun withOwnFiles(found: List<Looked>): List<Looked> {
    val taken = mutableSetOf<String>()
    return found.map { looked ->
        val shot = looked.shot
        val own =
            generateSequence(1) { it + 1 }
                .map { if (it == 1) shot else shot.copy(variant = "${shot.variant} ($it)".trim()) }
                .first { listOf(it.file(true), it.file(false)).none(taken::contains) }
        taken += listOf(own.file(true), own.file(false))
        Looked(own, looked.differences)
    }
}

/** A difference of one image, with what its pixels look like, which tells the same change in two screens. */
private class Seen(
    val shot: Int,
    val difference: Difference,
    val look: Look,
)

private class Looked(
    val shot: Shot,
    val differences: List<Pair<Difference, Look>>,
) {
    val screen get() = shot.screen
}

private fun look(
    version: Version,
    names: Names,
): Looked {
    val path = version.afterPath ?: version.beforePath!!
    val name = names.of(path)
    val before = version.beforePath?.let { Raster.read(version.before(), it) }
    val after = version.afterPath?.let { Raster.read(version.after(), it) }
    val same = before != null && after != null && before.size == after.size && before.pixels.contentEquals(after.pixels)
    val found = if (before != null && after != null && !same) differences(before, after) else emptyList()
    val status =
        when {
            before == null -> Status.NEW
            after == null -> Status.GONE
            same -> Status.SAME
            else -> Status.CHANGED
        }
    val renamed = version.beforePath?.takeIf { version.afterPath != null && ShotName.of(it) != ShotName.of(path) }
    return Looked(
        Shot(
            name.screen,
            name.variant,
            status,
            path,
            renamed?.let { ShotName.of(it).screen },
            before?.size,
            after?.size,
        ),
        found.map { it to Look.of(it, before!!, after!!) },
    )
}

/** The pixels a difference changed, and how: near enough for the same icon drawn half a pixel aside. */
private class Look(
    private val difference: Difference,
    private val before: FloatArray,
    private val after: FloatArray,
    val exact: Int,
) {
    fun isLike(other: Look): Boolean {
        val one = difference
        val two = other.difference
        if (one.kind != two.kind) return false
        if (one.kind == Difference.Kind.MOVED) return one.by == two.by && one.place.y - two.place.y in -4..4
        return isSameSize(one.before, two.before) &&
            isSameSize(one.after, two.after) &&
            isNear(before, other.before) &&
            isNear(after, other.after)
    }

    private fun isSameSize(
        a: Box?,
        b: Box?,
    ) = if (a == null || b == null) a == b else a.width - b.width in -2..2 && a.height - b.height in -2..2

    private fun isNear(
        a: FloatArray,
        b: FloatArray,
    ) = a.indices.all { kotlin.math.abs(a[it] - b[it]) <= NEAR }

    companion object {
        private const val GRID = 12
        private const val NEAR = 40f

        fun of(
            difference: Difference,
            before: Raster,
            after: Raster,
        ): Look {
            val old = Print(difference.before, before, after, difference.after)
            val new = Print(difference.after, after, before, difference.before)
            return Look(difference, old.cells, new.cells, old.exact * 31 + new.exact)
        }
    }

    /** The mean color of each cell of [box], counting only what differs: around it there may be another screen. */
    private class Print(
        box: Box?,
        image: Raster,
        other: Raster,
        otherBox: Box?,
    ) {
        val cells = FloatArray(GRID * GRID * 3)
        var exact = 0
            private set

        init {
            if (box != null) {
                val counts = IntArray(GRID * GRID)
                for (y in 0 until box.height) {
                    for (x in 0 until box.width) {
                        val cell = y * GRID / box.height * GRID + x * GRID / box.width
                        counts[cell]++
                        val pixel = image.at(box.x + x, box.y + y)
                        if (pixel == null || pixel == otherBox?.let { other.at(it.x + x, it.y + y) }) continue
                        exact = ((exact * 31 + x) * 31 + y) * 31 + pixel
                        // From 1, so black that differs isn't taken for nothing that does.
                        repeat(3) { cells[cell * 3 + it] += 1f + (pixel shr (it * 8) and 0xFF) }
                    }
                }
                cells.indices.forEach { cells[it] /= maxOf(1, counts[it / 3]).toFloat() }
            }
        }
    }
}

private class Groups(
    private val looked: List<Looked>,
) {
    private val seen = looked.flatMapIndexed { shot, it -> it.differences.map { (one, look) -> Seen(shot, one, look) } }
    private val parent = IntArray(seen.size) { it }

    // The images each group is in: one image has a change only once.
    private val shots = seen.indices.associateWith { setOf(seen[it].shot) }.toMutableMap()

    fun all(): List<List<Seen>> {
        val byShot = seen.indices.groupBy { seen[it].shot }
        // The same screen in another theme or font scale.
        for (own in looked.indices.groupBy { looked[it].screen }.values) {
            val lists = own.mapNotNull(byShot::get)
            lists.forEachIndexed { at, first -> lists.drop(at + 1).forEach { joinVariants(first, it) } }
        }
        // The same pixels in another screen.
        val alike = pairs().filter { (one, other) -> seen[one].look.isLike(seen[other].look) }
        // Where they are decides first, for a screen may have the same change twice.
        val (near, apart) = alike.partition { (a, b) -> seen[a].difference.place.near(seen[b].difference.place, 4) }
        (near + apart).forEach { (one, other) -> join(one, other) }
        return seen.indices
            .groupBy(::root)
            .values
            .map { group -> group.map(seen::get) }
    }

    private fun pairs() = seen.indices.flatMap { one -> (one + 1 until seen.size).map { one to it } }

    private fun joinVariants(
        first: List<Int>,
        second: List<Int>,
    ) {
        val left = second.toMutableList()
        val alone =
            first.filter { one ->
                val same =
                    left.find {
                        isSamePlace(seen[one].difference, seen[it].difference) ||
                            seen[one].look.isLike(seen[it].look)
                    }
                if (same != null) join(one, same.also(left::remove))
                same == null
            }
        // Larger text puts the same changes elsewhere, in the same order.
        val inOrder = alone.zip(left)
        if (alone.size == left.size && inOrder.all { (a, b) -> isSameKind(seen[a].difference, seen[b].difference) }) {
            inOrder.forEach { (a, b) -> join(a, b) }
        }
    }

    private fun isSamePlace(
        a: Difference,
        b: Difference,
    ) = a.kind == b.kind &&
        (a.place.near(b.place, 4) || a.place.overlap(b.place) * 2 > (a.place + b.place).area)

    private fun isSameKind(
        a: Difference,
        b: Difference,
    ): Boolean {
        fun alike(
            one: Int,
            other: Int,
        ) = maxOf(one, other) <= minOf(one, other) * 3
        return a.kind == b.kind && alike(a.place.width, b.place.width) && alike(a.place.height, b.place.height)
    }

    private fun root(of: Int): Int = if (parent[of] == of) of else root(parent[of]).also { parent[of] = it }

    private fun join(
        a: Int,
        b: Int,
    ) {
        val (first, second) = listOf(root(a), root(b)).sorted()
        if (first == second || shots.getValue(first).any(shots.getValue(second)::contains)) return
        parent[second] = first
        shots[first] = shots.getValue(first) + shots.getValue(second)
    }
}

/** The screen each group is shown on: first the one whose changes are seen in the most screens, so they stay together. */
private fun homes(
    groups: List<List<Seen>>,
    shots: List<Shot>,
): Map<Int, String> {
    val screens = groups.map { group -> group.map { shots[it.shot].screen }.toSet() }
    val images = shots.groupingBy { it.screen }.eachCount()
    val homes = mutableMapOf<Int, String>()
    while (homes.size < groups.size) {
        val left = screens.withIndex().filter { it.index !in homes }
        val best =
            left
                .flatMap { it.value }
                .distinct()
                .sortedWith(
                    compareBy({ name ->
                        -left.sumOf {
                            if (name in
                                it.value
                            ) {
                                it.value.size
                            } else {
                                0
                            }
                        }
                    }, { -images.getValue(it) }, { it.length }, { it }),
                ).first()
        left.filter { best in it.value }.forEach { homes[it.index] = best }
    }
    return homes
}

/** Made of what changed and where, so a later comparison gives the same change the same id, and another one another. */
private fun id(
    screen: String,
    seen: Seen,
    taken: MutableSet<String>,
): String {
    val at = listOf(seen.difference.before, seen.difference.after, seen.difference.by, seen.look.exact).joinToString()
    return generateSequence(0) { it + 1 }
        .map { "$screen-%04x".format((at.hashCode() * 31 + it) ushr 16) }
        .first(taken::add)
}
