package dev.nycocado.atlas.pages

import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

private const val USAGE = """tools/pages/pages <command>

  new <kind> <ticket> [--lang en]      starts a page of a kind, mockup or report, called <ticket>-<kind>
  compare <PR> [--lang en]             compares the saved images of a PR, open or merged, and starts its page,
                                       <PR>-before-after, or goes on with it
  compare <base>..<head> --page <page> the same for two commits; --page also puts a PR's comparison in another page
  look <page> <image> [x,y,w,h]        enlarges part of an image of the page, or shows it whole
  build <page>                         makes the page from its data
  published <page>                     notes that the page was published, for build to say what differs from it

<page> is a name such as 321-mockup, so a ticket has one page of each kind. A second one of the same kind takes
something after the number: new mockup 321-2 starts 321-2-mockup. A page about no ticket has a name in its place,
which may start with a date: 2026-12-25-audit is not of ticket 2026.
The folder of a page is ${'$'}ATLAS_PAGES/<page>, by default ~/.cache/atlas-pages/<page>, outside every worktree."""

fun main(arguments: Array<String>) {
    // By hand: Java and Kotlin have no parser of arguments, and two options with a value don't earn a library.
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
        arguments.lastOrNull()?.takeIf { it.startsWith("--") }?.let { throw Problem("$it needs a value") }
        when {
            plain.size == 3 && plain[0] == "new" -> new(plain[1], plain[2], repo, language)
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

private val pages: File by lazy {
    val caches = System.getenv("XDG_CACHE_HOME")?.ifEmpty { null } ?: "${System.getProperty("user.home")}/.cache"
    File(System.getenv("ATLAS_PAGES")?.ifEmpty { null } ?: "$caches/atlas-pages")
}

private fun folder(page: String) = pageFolder(pages, page)

private fun new(
    kind: String,
    page: String,
    repo: Repo,
    language: String,
) {
    println(startPage(kind, page, pages, repo.commit("HEAD"), language))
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
    val name = page ?: pr?.let { pageName("before-after", "$it") }
    val folder = folder(name ?: throw Problem("say which page this is for with --page"))
    val (versions, unchanged) = repo.savedImages(base, head)
    println(comparePage(folder, versions, unchanged, Commits(base, head, pr), language))
}

private fun look(
    folder: File,
    image: String,
    place: String?,
) {
    val file = folder.resolve(image)
    if (!file.isFile) throw Problem("no image at $file")
    val raster = Raster.read(file.readBytes(), image)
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
    if (built.leavesComparisonOut) {
        println(
            "Not on the page: the comparison of its folder, which {\"type\": \"comparison\"} in its blocks would show",
        )
    }
    if (built.missing.isNotEmpty()) throw Problem("Not written yet: ${built.missing.joinToString()}")
}
