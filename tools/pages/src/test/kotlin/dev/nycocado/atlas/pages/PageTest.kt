package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val DAY = "_Light_b29dc7a7_0.png"

class PageTest {
    private val folder = Files.createTempDirectory("pages").toFile()
    private val source =
        Source(File(System.getProperty("repo.dir")), "https://github.com/a/b") { _, _ ->
            "one\n    two\n        three\n    four\nfive\n"
        }

    @AfterTest
    fun clean() {
        folder.deleteRecursively()
    }

    private fun page(
        blocks: String,
        more: String = "",
    ) = folder.resolve("page.json").writeText(
        """{"kind": "report", "title": "A title", "commit": "abc1234", "summary": {"title": "The end"}, $more "blocks": [$blocks]}""",
    )

    private fun built(): JsonObject {
        build(folder, source)
        val data = folder.resolve("page/data.js").readText()
        return Json.parseToJsonElement(data.removePrefix("window.PAGE = ").trimEnd(';', '\n')).jsonObject
    }

    private fun JsonElement.at(vararg path: Any): JsonElement =
        path.fold(
            this,
        ) { json, key -> if (key is Int) json.jsonArray[key] else json.jsonObject.getValue(key as String) }

    private fun JsonElement.text(vararg path: Any) = at(*path).jsonPrimitive.content

    private fun problem() = assertFailsWith<Problem> { build(folder, source) }.message.orEmpty()

    private fun saveImage(
        name: String,
        image: Raster = screen(),
    ) = folder.resolve(name).also { it.parentFile.mkdirs() }.writeBytes(image.png())

    /** A comparison of one changed screen, seen in another too, and two new ones. */
    private fun comparison(): Comparison {
        fun of(
            name: String,
            isNew: Boolean = false,
        ) = version(
            "dir/$name$DAY".takeIf { !isNew },
            "dir/$name$DAY",
            screen(),
            screen().fill(Box(100, 500, 40, 40), RED).fill(Box(100, 100, 40, 40), RED),
        )
        val versions = listOf(of("About"), of("AboutUpdate"), of("Score", true), of("Token", true))
        return compare(versions).copy(base = "1111111", head = "2222222", pr = 7).also { save(it, versions, folder) }
    }

    @Test
    fun aComparisonShowsEachChangeOnceAndCountsEveryImage() {
        val ids = comparison().changes.map { it.id }
        page(
            """{"type": "comparison"}""",
            """"texts": {"About": {"title": "The About screen"}, "${ids[0]}": "First.", "${ids[1]}": "Second.",
                "Score": {"title": "The score"}, "Token": {"title": "A token"}},""",
        )

        val blocks = built().at("blocks").jsonArray

        val item = blocks.single { it.text("type") == "item" }
        assertEquals("1", item.text("number"))
        assertEquals(listOf("1a", "1b"), item.at("blocks", 0, "points").jsonArray.map { it.text("id") })
        assertEquals("AboutUpdate", item.text("facts", 0, 1))
        val gallery = blocks.single { it.text("type") == "gallery" }
        assertEquals(listOf("2", "3"), gallery.at("images").jsonArray.map { it.text("number") })
        val table = blocks.single { it.text("type") == "table" }
        assertEquals(
            listOf("**Total**", "", "2", "2"),
            table.at("rows").jsonArray.last().jsonArray.map {
                it.jsonPrimitive.content
            },
        )
    }

    @Test
    fun aChangeWithoutTextIsNamed() {
        val ids = comparison().changes.map { it.id }
        page(
            """{"type": "comparison"}""",
            """"texts": {"About": {"title": "About"}, "${ids[0]}": "First.", "Score": {"title": ""}},""",
        )

        val missing = build(folder, source).missing

        assertEquals(listOf(ids[1], "Score.title", "Token.title"), missing)
    }

    @Test
    fun oneTextCanCoverSeveralChanges() {
        val ids = comparison().changes.map { it.id }
        page("""{"type": "comparison"}""", """"texts": {"${ids[0]} ${ids[1]}": "Both."},""")

        val point =
            built()
                .at("blocks")
                .jsonArray
                .single {
                    it.text("type") == "item"
                }.at("blocks", 0, "points")
                .jsonArray
                .single()

        assertEquals("Both.", point.text("text"))
        assertEquals("[100,100,40,440]", point.at("at", 0).toString())
    }

    @Test
    fun aTextForAChangeThatIsGoneIsAProblem() {
        comparison()
        page("""{"type": "comparison"}""", """"texts": {"About-0000": "Old."},""")

        assertContains(problem(), "About-0000")
    }

    @Test
    fun aNewScreenWithPointsIsShownWhole() {
        comparison()
        page(
            """{"type": "comparison"}""",
            """"texts": {"Score": {"title": "The score", "points": [{"text": "Cut off", "doubt": true, "at": [10, 700, 200, 50]}]}},""",
        )

        val items = built().at("blocks").jsonArray.filter { it.text("type") == "item" }

        assertEquals(listOf("1", "2"), items.map { it.text("number") })
        assertEquals("2a", items[1].text("blocks", 0, "points", 0, "id"))
    }

    @Test
    fun aTextRefersToANumberById() {
        page(
            """{"type": "item", "title": "One"}, {"type": "item", "id": "two", "title": "Two"}""",
            """"decision": {"title": "Is [[two]] worth it?"},""",
        )

        assertEquals("Is [[2]] worth it?", built().text("decision", "title"))
    }

    @Test
    fun aReferenceToNothingIsAProblem() {
        page("""{"type": "text", "text": "See [[nowhere]]"}""")

        assertContains(problem(), "nowhere")
    }

    @Test
    fun codeComesFromTheCommitWithoutItsIndentation() {
        page("""{"type": "code", "path": "a/B.kt", "lines": "2-4", "note": "why"}""")

        val code = built().at("blocks", 0)

        assertEquals(JsonArray(listOf("two", "    three", "four").map(::JsonPrimitive)), code.at("code"))
        assertEquals("2", code.text("from"))
    }

    @Test
    fun codePastTheEndOfTheFileIsAProblem() {
        page("""{"type": "code", "path": "a/B.kt", "lines": "4-9"}""")

        assertContains(problem(), "a/B.kt")
    }

    @Test
    fun arrowsNameTheirBoxes() {
        page(
            """{"type": "diagram", "boxes": [{"id": "vm", "text": "GameViewModel", "tone": "on"}],
                "arrows": ["Screen -> vm: reads", {"from": "vm", "to": "File", "tone": "bad"}]}""",
        )

        val diagram = built().at("blocks", 0)

        assertEquals(listOf("GameViewModel", "Screen", "File"), diagram.at("boxes").jsonArray.map { it.text("text") })
        assertEquals(
            listOf("Screen", "vm", "reads"),
            listOf("from", "to", "text").map { diagram.text("arrows", 0, it) },
        )
    }

    @Test
    fun aMistakeInTheDataIsNamedWithItsPlace() {
        page("""{"type": "item", "title": "One", "blocks": [{"type": "tabel"}]}""")
        assertContains(problem(), "blocks[0].blocks[0]")

        page("""{"type": "note", "title": "One", "lists": []}""")
        assertContains(problem(), "lists")

        page("""{"type": "table", "columns": ["A", "B"], "rows": [["1"]]}""")
        assertContains(problem(), "blocks[0].rows[0]")
    }

    @Test
    fun imagesAreCopiedWithTheirSize() {
        saveImage("shots/a-light.png")
        page("""{"type": "images", "images": [{"label": "Light", "src": "shots/a-light.png"}]}""")

        val image = built().at("blocks", 0, "images", 0)

        assertEquals("img/shots-a-light.png", image.text("src"))
        assertEquals("[400,800]", image.at("size").toString())
        assertTrue(folder.resolve("page/img/shots-a-light.png").isFile)
    }

    @Test
    fun aMarkIsEnlargedWhenItIsOnOneImageOrAsksForIt() {
        saveImage("light.png")
        saveImage("dark.png")
        val images = """[{"label": "Light", "src": "light.png"}, {"label": "Dark", "src": "dark.png"}]"""
        val points =
            listOf("", """"crop": true,""", """"image": "dark",""", """"image": "dark", "crop": false,""")
                .joinToString { """{$it "at": [100, 100, 40, 40], "text": "A."}""" }
        page(
            """{"type": "item", "title": "A", "blocks": [{"type": "images", "images": $images, "points": [$points]}]}""",
        )

        val shown = built().at("blocks", 0, "blocks", 0, "points").jsonArray

        assertEquals(listOf(false, true, true, false), shown.map { "crop" in it.jsonObject })
        assertEquals(listOf(true, true), shown[1].at("crop").jsonArray.map { it is JsonArray })
        assertEquals(listOf(false, true), shown[2].at("crop").jsonArray.map { it is JsonArray })
    }

    @Test
    fun aBuildSaysWhatIsNotPublishedYet() {
        fun gallery(vararg names: String) =
            page("""{"type": "gallery", "images": [${names.joinToString { """{"src": "$it.png"}""" }}]}""")
        listOf("a", "b", "c").forEach { saveImage("$it.png") }
        gallery("a", "b")
        assertContains(build(folder, source).toPublish, "img/a.png")
        published(folder)

        gallery("a", "c")
        build(folder, source)
        // Building again before publishing loses nothing.
        val built = build(folder, source)

        assertEquals(setOf("data.js", "img/c.png"), built.toPublish.toSet())
        assertEquals(listOf("img/b.png"), built.toRemove)
    }

    @Test
    fun anImageWithoutItsFileYetIsSaidSo() {
        page("""{"type": "gallery", "images": [{"src": ""}]}""")

        assertContains(problem(), "an image has no file yet")
    }

    @Test
    fun aPathOfThisMachineIsRefused() {
        page("""{"type": "text", "text": "See ${System.getProperty("user.home")}/notes"}""")

        assertContains(problem(), System.getProperty("user.home"))
    }

    @Test
    fun aNumberMovesAwayFromTheTextItWouldCover() {
        val mark = Box(100, 400, 40, 40)
        val busy = screen().fill(mark, BLUE)
        // Text above, to the right and below the mark: only its left is free.
        for (x in 100 until 400 step 4) {
            busy.fill(Box(x, 200, 2, 190), RED).fill(Box(x, 450, 2, 150), RED)
            if (x > 145) busy.fill(Box(x, 390, 2, 60), RED)
        }

        assertEquals(listOf("left"), numberPlaces(listOf(Mark(listOf(busy to mark)))))
    }

    @Test
    fun theNumbersOfTwoMarksSideBySideDontCoverEachOther() {
        val picture = screen()
        val marks = listOf(Box(100, 400, 20, 20), Box(130, 400, 20, 20)).map { Mark(listOf(picture to it)) }

        assertEquals(2, numberPlaces(marks).distinct().size)
    }

    @Test
    fun aNumberIsNotBetweenItsMarkAndTheOneBelow() {
        val picture = screen()
        // A line under the usual place of the second number, as thin as the edge of a card.
        picture.fill(Box(20, 275, 360, 3), RED)
        val marks = listOf(Box(30, 100, 340, 160), Box(30, 290, 340, 200), Box(50, 510, 300, 100))

        val places = numberPlaces(marks.map { Mark(listOf(picture to it)) })

        assertContains(listOf("nw", "ne", "above"), places[1])
    }

    @Test
    fun anImageOutsideTheFolderIsRefused() {
        saveImage("a.png")
        for (path in listOf(folder.resolve("a.png").path, "../${folder.name}/a.png")) {
            page("""{"type": "gallery", "images": [{"src": "$path"}]}""")

            assertContains(problem(), "beside page.json")
        }
    }

    @Test
    fun anArrowFromABoxToItselfIsAProblem() {
        page("""{"type": "diagram", "arrows": ["a -> a: again"]}""")

        assertContains(problem(), "itself")
    }
}
