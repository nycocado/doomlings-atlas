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
import kotlin.test.assertFalse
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
        """{"kind": "report", "title": "A title", "commit": "abc1234", ${if ("\"summary\"" in more) "" else """"summary": {"title": "The end"},"""}
            ${if ("\"source\"" in more) "" else """"source": {},"""} $more "blocks": [$blocks]}""",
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

        assertEquals("img/shots/a-light.png", image.text("src"))
        assertEquals("[400,800]", image.at("size").toString())
        assertTrue(folder.resolve("page/img/shots/a-light.png").isFile)
    }

    @Test
    fun aWebpImageGoesWhereverAnImageDoes() {
        for ((name, bytes) in webps) folder.resolve(name).writeBytes(bytes)
        val point = """{"at": [10, 50, 10, 10], "crop": true, "text": "A."}"""
        for (name in webps.keys) {
            page(
                """{"type": "images", "images": [{"src": "$name"}], "points": [$point]},
                    {"type": "pair", "images": [{"before": "$name", "after": "$name"}], "points": [$point]},
                    {"type": "gallery", "images": [{"src": "$name", "images": [{"src": "$name"}]}]}""",
            )

            val blocks = built().at("blocks")

            assertEquals(List(3) { "[40,80]" }, List(3) { blocks.at(it, "images", 0, "size").toString() })
            assertEquals("img/$name", blocks.text(1, "images", 0, "before"))
            assertContains(folder.resolve("page/img/$name").readBytes().decodeToString(), "WEBP")
            assertEquals(Size(40, 80), Raster.read(webps.getValue(name), name).size)
        }
        assertEquals(RED, Raster.read(webps.getValue("lossless.webp"), "").at(15, 55))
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

    /** Compares images of 400x800 where [changed] have the same icon in another color, and builds the page. */
    private fun builtOf(
        changed: List<String> = emptyList(),
        new: List<String> = emptyList(),
        gone: List<String> = emptyList(),
        same: List<String> = emptyList(),
        unchanged: List<String> = emptyList(),
        texts: String = "",
    ): List<JsonElement> {
        val versions =
            changed.map { version("dir/$it", "dir/$it", screen(), screen().fill(Box(100, 500, 40, 40), RED)) } +
                new.map { version(null, "dir/$it", after = screen()) } +
                gone.map { version("dir/$it", null, before = screen()) } +
                same.map { version("dir/$it", "dir/$it", screen(), screen()) }
        val comparison = compare(versions, unchanged.map { "dir/$it" }).copy(base = "1111111", head = "2222222")
        save(comparison, versions, folder)
        page("""{"type": "comparison"}""", """"texts": {$texts},""")
        return built().at("blocks").jsonArray
    }

    private fun List<JsonElement>.item(id: String) = single { it.jsonObject.string("source") == id }

    private val large = "FontScale200Screenshot_7a166d08_0.png"

    @Test
    fun aNewVariantOfAScreenWhoseChangeIsShownElsewhereIsOnThePage() {
        val blocks =
            builtOf(
                changed = listOf("Dock$DAY", "DockLarge$DAY", "Dock_Dark_d19fbf1f_0.png"),
                new = listOf("DockLarge$large"),
            )

        val item = blocks.item("DockLarge")

        assertEquals("img/DockLarge-200.png", item.text("blocks", 0, "images", 0, "src"))
        assertContains(item.at("facts").toString(), "[[1]]")
    }

    @Test
    fun variantsThatCameAndWentAreOnThePage() {
        val blocks =
            builtOf(
                new = listOf("Renamed$DAY", "Extra$large"),
                gone = listOf("Renamed_Day_b29dc7a7_0.png"),
                same = listOf("Extra$DAY"),
            )

        assertEquals(
            listOf("img/Renamed-light.png", "img/Renamed-day-before.png"),
            blocks
                .item("Renamed")
                .at("blocks", 0, "images")
                .jsonArray
                .map { it.text("src") },
        )
        assertEquals("img/Extra-200.png", blocks.item("Extra").text("blocks", 0, "images", 0, "src"))
    }

    @Test
    fun aScreenThatOnlyGainsOrLosesAVariantIsNeitherNewNorGone() {
        val blocks =
            builtOf(
                new = listOf("About$large"),
                gone = listOf("Notice$large"),
                unchanged = listOf("About$DAY", "Notice$DAY"),
            )

        assertEquals(emptyList(), blocks.filter { it.text("type") == "gallery" })
        assertEquals("Mudou", blocks.item("About").text("chip", "text"))
        assertEquals("200% · Saiu", blocks.item("Notice").text("blocks", 0, "images", 0, "label"))
    }

    @Test
    fun aNewVariantOfAChangedScreenCanHavePoints() {
        val blocks =
            builtOf(
                changed = listOf("About$DAY"),
                new = listOf("About$large"),
                texts =
                    """"About": {"title": "A", "points": [{"text": "Cut", "image": "200%", "at": [9, 9, 50, 50]}]}""",
            )

        val item = blocks.item("About")
        val points = item.at("blocks", 1, "points").jsonArray
        assertEquals("0", points.single().text("image"))
        assertEquals(listOf("1a"), item.at("blocks", 0, "points").jsonArray.map { it.text("id") })
        assertEquals(listOf("1b"), points.map { it.text("id") })
    }

    @Test
    fun noTwoPointsOfAPageHaveTheSameLetter() {
        saveImage("a.png")
        val images = """{"type": "images", "images": [{"src": "a.png"}], "points": [{"text": "x"}, {"text": "y"}]}"""
        val item = """{"type": "item", "title": "t", "blocks": [$images, $images], "beside": [$images]}"""
        page("$images, $item, $images, $item")

        val blocks = built().at("blocks")

        fun JsonElement.ids() = at("points").jsonArray.map { it.text("id") }
        assertEquals(listOf("a", "b"), blocks.at(0).ids())
        assertEquals(listOf("c", "d"), blocks.at(2).ids())
        for ((at, number) in listOf(1 to "1", 3 to "2")) {
            val inside = blocks.at(at, "blocks").jsonArray + blocks.at(at, "beside").jsonArray
            assertEquals("abcdef".map { "$number$it" }, inside.flatMap { it.ids() })
        }
    }

    @Test
    fun whatIsNotOfTheRightKindIsNamedWithItsPlace() {
        saveImage("a.png")

        fun problemOf(
            blocks: String,
            more: String = "",
        ): String {
            page(blocks, more)
            return problem()
        }

        fun images(points: String) = """{"type": "images", "images": [{"src": "a.png"}], "points": $points}"""
        assertContains(problemOf(images("""["Cut"]""")), "blocks[0].points[0]: an object goes here")
        assertContains(problemOf(images(""""Cut"""")), "blocks[0].points: a list goes here")
        assertContains(problemOf(images("""{"text": "Cut"}""")), "blocks[0].points: a list goes here")
        assertContains(
            problemOf(images("""[{"text": "Cut", "image": [0]}]""")),
            "blocks[0].points[0]: image is the label",
        )
        assertContains(
            problemOf("""{"type": "gallery", "images": ["a.png"]}"""),
            "blocks[0].images[0]: an object goes here",
        )
        assertContains(
            problemOf("""{"type": "gallery", "images": [{"src": "a.png", "images": ["a.png"]}]}"""),
            "blocks[0].images[0].images[0]: an object goes here",
        )
        assertContains(
            problemOf("""{"type": "diagram", "arrows": ["a -> b"], "boxes": ["a"]}"""),
            "blocks[0].boxes[0]: an object goes here",
        )
        assertContains(problemOf("", """"texts": "Cut","""), "texts: an object goes here")
    }

    @Test
    fun aPointOfAScreenWrittenAsPlainTextIsNamedWithItsPlace() {
        for ((points, place) in listOf("""["Cut"]""" to "points[0]: an object", """"Cut"""" to "points: a list")) {
            val problem =
                assertFailsWith<Problem> {
                    builtOf(new = listOf("About$DAY"), texts = """"About": {"title": "A", "points": $points}""")
                }

            assertContains(problem.message.orEmpty(), "texts.About.$place goes here")
        }
    }

    @Test
    fun pointsThatHaveNoImageToBeOnAreAProblem() {
        val problem =
            assertFailsWith<Problem> {
                builtOf(
                    changed = listOf("About$DAY"),
                    texts = """"About": {"title": "A", "points": [{"text": "Cut"}]}""",
                )
            }

        assertContains(problem.message.orEmpty(), "texts.About.points")
    }

    @Test
    fun anImageOfTheComparisonThatIsNowhereOnThePageIsNamed() {
        val comparison = comparison()
        val blocks = comparisonBlocks(comparison, Texts(JsonObject(emptyMap())), Words.of("en"))
        assertEquals(emptyList(), unaccounted(comparison, blocks))

        val table = blocks.filter { it.text("type") == "table" }

        assertEquals(
            listOf(
                "images/About-light-before.png",
                "images/About-light.png",
                "images/AboutUpdate-light-before.png",
                "images/AboutUpdate-light.png",
                "images/Score-light.png",
                "images/Token-light.png",
            ),
            unaccounted(comparison, table).sorted(),
        )
    }

    @Test
    fun aPageWrittenByHandBuildsBesideAComparison() {
        comparison()
        page("""{"type": "gallery", "images": [{"src": "images/Score-light.png"}]}""")

        assertEquals("img/Score-light.png", built().text("blocks", 0, "images", 0, "src"))
    }

    @Test
    fun aPageWrittenByHandBuildsWithTheEmptyTextsThatCompareLeaves() {
        val versions =
            listOf(version("dir/About$DAY", "dir/About$DAY", screen(), screen().fill(Box(9, 9, 40, 40), RED)))
        page("""{"type": "text", "text": "By hand."}""")
        comparePage(folder, versions, emptyList(), Commits("1111111", "2222222"), "en")
        assertContains(folder.resolve("page.json").readText(), "\"texts\"")

        assertTrue(build(folder, source).leavesComparisonOut)
        assertEquals("By hand.", built().text("blocks", 0, "text"))

        page("""{"type": "comparison"}""")
        assertFalse(build(folder, source).leavesComparisonOut)
    }

    @Test
    fun aWrittenTextOfAComparisonThatThePageDoesntShowIsAProblem() {
        comparison()
        val texts = """"texts": {"Score": {"title": ""}, "About": {"title": "The About screen"}},"""
        page("""{"type": "text", "text": "Nothing."}""", texts)

        assertContains(problem(), "no comparison block on the page for the text of \"About\"")

        page("""{"type": "text", "text": "Nothing."}""", """"texts": {"Score": {"title": null, "full": true}},""")
        assertTrue(build(folder, source).leavesComparisonOut)
    }

    @Test
    fun theIndexOfAComparisonIsAtTheTopOfThePage() {
        comparison()
        val before = """{"type": "section", "title": "By hand"}, {"type": "item", "title": "One"}"""
        page("""$before, {"type": "comparison"}""")

        val blocks = built().at("blocks").jsonArray

        assertEquals(listOf("index", "section", "item", "section", "item"), blocks.take(5).map { it.text("type") })
        assertEquals(1, blocks.count { it.text("type") == "index" })
    }

    @Test
    fun aPageWithAnIndexOfItsOwnKeepsOnlyThatOne() {
        comparison()
        val before = """{"type": "text", "text": "First."}, {"type": "index", "title": "Mine"}"""
        page("""$before, {"type": "comparison"}""")

        val blocks = built().at("blocks").jsonArray

        assertEquals("Mine", blocks.single { it.text("type") == "index" }.text("title"))
        assertEquals("index", blocks[1].text("type"))
    }

    @Test
    fun anIndexInsideAnotherBlockIsThePagesOwnToo() {
        comparison()
        val index = """{"type": "index", "title": "Mine"}"""
        val item = """"type": "item", "title": "One""""
        val pages =
            listOf(
                """{$item, "blocks": [$index]}, {"type": "comparison"}""" to "",
                """{$item, "blocks": [{$item, "beside": [$index]}]}, {"type": "comparison"}""" to "",
                """{"type": "comparison"}""" to """"summary": {"title": "The end", "blocks": [$index]},""",
            )
        for ((blocks, more) in pages) {
            page(blocks, more)

            assertEquals(1, Regex(""""type":"index"""").findAll(built().toString()).count(), blocks)
        }
    }

    @Test
    fun aFactIsANameAndATextOrAListOfTexts() {
        fun facts(facts: String) = page("""{"type": "item", "title": "One", "facts": $facts}""")
        facts("""[["Where", "Score"], ["Steps", ["One", "Two"]]]""")
        assertEquals("Two", built().text("blocks", 0, "facts", 1, 1, 1))

        val wrong =
            listOf(
                """["Where","Score","Compendium"]""",
                """["Where"]""",
                """["Where",[]]""",
                """["Where",["One",["Two"]]]""",
                """["Where",{"text":"One"}]""",
                """[["Where"],"One"]""",
                """"Where"""",
            )
        for (fact in wrong) {
            facts("""[["Good", "One"], $fact]""")

            assertContains(problem(), "blocks[0].facts[1]: a fact is")
            assertContains(problem(), fact)
        }
        facts(""""Where"""")
        assertContains(problem(), "blocks[0].facts: a list goes here")
    }

    @Test
    fun aDamagedImageIsNamed() {
        val damaged =
            mapOf(
                "cut.png" to screen().png().copyOf(60),
                "cut.webp" to webps.getValue("lossless.webp").copyOf(30),
                "cut-lossy.webp" to webps.getValue("lossy.webp").copyOf(40),
                "text.png" to "not an image".toByteArray(),
                "half.jpg" to photo().let { it.copyOf(it.size - 40) },
            )
        for ((name, bytes) in damaged) {
            folder.resolve(name).writeBytes(bytes)
            page("""{"type": "gallery", "images": [{"src": "$name"}]}""")

            assertContains(problem(), name)
            assertFalse("null" in problem())
        }
    }

    @Test
    fun aPhotoThatIsTurnedOnlyWhenShownIsRefused() {
        page("""{"type": "gallery", "images": [{"src": "photo.jpg"}]}""")
        // 0 and 9 mean nothing, and the last one has the Exif of another image after its own end.
        for (shown in listOf(0, 1, 9).map(::photo) + listOf(photo(), photo() + photo(6))) {
            folder.resolve("photo.jpg").writeBytes(shown)
            built()
        }

        for (turned in 2..8) {
            folder.resolve("photo.jpg").writeBytes(photo(turned))
            assertContains(problem(), "photo.jpg")
            assertContains(problem(), "upright")
        }

        // Chrome shows a WebP as it is saved, whatever its Exif says.
        folder.resolve("photo.jpg").writeBytes(webps.getValue("lossless.webp") + exif(orientation = 6))
        built()
    }

    @Test
    fun aComparisonInsideAnItemIsAProblem() {
        comparison()
        page("""{"type": "comparison"}, {"type": "item", "title": "A", "blocks": [{"type": "comparison"}]}""")

        assertContains(problem(), "blocks[1].blocks[0]")
    }

    @Test
    fun aComparisonWithNothingLeftSaysSo() {
        save(compare(emptyList()).copy(base = "1111111", head = "2222222"), emptyList(), folder)
        page("""{"type": "comparison"}""")

        assertEquals(listOf("text"), built().at("blocks").jsonArray.map { it.text("type") })
    }

    @Test
    fun aDoubtWithoutWordsIsNamed() {
        val ids = comparison().changes.map { it.id }
        page(
            """{"type": "comparison"}""",
            """"texts": {"About": {"title": "About"}, "${ids[0]}": {"text": "", "doubt": true}, "${ids[1]}": "Second.",
                "Score": {"title": "Score", "points": [{"text": ""}]}, "Token": {"title": "Token"}},""",
        )

        assertEquals(listOf(ids[0], "Score.points[0].text"), build(folder, source).missing)
    }

    @Test
    fun bracketsInCodeAreCode() {
        val line = "if [[ -z \"\$TAG\" ]]; then"
        page("""{"type": "code", "path": "a.sh", "lines": "1"}""")

        build(folder, Source(source.root, source.url) { _, _ -> "$line\n" })

        assertContains(folder.resolve("page/data.js").readText(), "[[ -z ")
    }

    @Test
    fun codeWithoutItsLinesIsAProblem() {
        val wrong =
            listOf(""""path": "a/B.kt"""", """"lines": "1-2"""", """"note": "why"""", """"path": "", "lines": """"")
        for (keys in wrong) {
            page("""{"type": "code", $keys}""")

            assertContains(problem(), "blocks[0]")
        }
    }

    private fun pair(point: String): JsonElement {
        saveImage("old.png")
        saveImage("new.png")
        page(
            """{"type": "pair", "images": [{"label": "Light", "before": "old.png", "after": "new.png"}],
                "points": [{"text": "A.", $point}]}""",
        )
        return built().at("blocks", 0, "points", 0)
    }

    @Test
    fun aPointOnOneSideOfAPairIsNotMarkedOnTheOther() {
        val after = pair(""""at": [10, 10, 50, 50], "only": "after"""")
        assertEquals("[[10,10,50,50]] [null]", "${after.at("at")} ${after.at("atBefore")}")

        val before = pair(""""at": [10, 10, 50, 50], "only": "before"""")
        assertEquals("[null] [[10,10,50,50]]", "${before.at("at")} ${before.at("atBefore")}")
    }

    @Test
    fun aPlaceThatMovedIsEnlargedWhereItWas() {
        val point = pair(""""at": [20, 700, 100, 40], "atBefore": [20, 100, 100, 40], "image": "Light"""")

        assertEquals(cropAround(Box(20, 700, 100, 40), Size(400, 800)).let(::json), point.at("crop", 0))
        assertEquals(cropAround(Box(20, 100, 100, 40), Size(400, 800)).let(::json), point.at("cropBefore", 0))
    }

    @Test
    fun aPointWithFewerPlacesThanImagesIsAProblem() {
        saveImage("a.png")
        val images = """{"label": "A", "src": "a.png"}, {"label": "B", "src": "a.png"}"""
        page("""{"type": "images", "images": [$images], "points": [{"text": "A.", "at": [[1, 1, 9, 9]]}]}""")

        assertContains(problem(), "1 places for 2 images")
    }

    @Test
    fun imagesWithSimilarPathsStayApart() {
        saveImage("light/score.png")
        saveImage("light-score.png", screen().fill(Box(0, 0, 9, 9), RED))
        page("""{"type": "gallery", "images": [{"src": "light/score.png"}, {"src": "light-score.png"}]}""")
        val shown = built().at("blocks", 0, "images").jsonArray.map { it.text("src") }
        assertEquals(2, shown.distinct().size)

        saveImage("a.png")
        saveImage("images/a.png", screen().fill(Box(0, 0, 9, 9), RED))
        page("""{"type": "gallery", "images": [{"src": "a.png"}, {"src": "images/a.png"}]}""")
        assertContains(problem(), "images/a.png")
    }

    @Test
    fun aPageSaysWhatItIsAboutOrThatItIsAboutNothing() {
        folder.resolve("page.json").writeText(
            """{"kind": "report", "title": "A", "commit": "abc1234", "summary": {"title": "B"}, "blocks": []}""",
        )
        assertContains(build(folder, source).missing.single(), "source")

        page("", """"source": {},""")
        assertEquals(emptyList(), build(folder, source).missing)
        assertTrue("source" !in built())
    }

    @Test
    fun aMockupIsPublishedWithWhatItWasDrawnFrom() {
        fun mockup() =
            page("").also {
                folder.resolve("page.json").apply { writeText(readText().replace("\"report\"", "\"mockup\"")) }
            }
        mockup()
        assertContains(build(folder, source).missing.single(), "drawing")

        folder.resolve("drawing/fonts").mkdirs()
        folder.resolve("drawing/mockup.html").writeText("<p>16px</p>")
        folder.resolve("drawing/fonts/a.ttf").writeText("font")
        val built = build(folder, source)

        assertEquals(emptyList(), built.missing)
        assertEquals("<p>16px</p>", folder.resolve("page/drawing/mockup.html").readText())
        assertContains(built.toPublish, "drawing/fonts/a.ttf")
    }

    @Test
    fun aPathOfThisMachineInTheDrawingIsRefused() {
        page("")
        folder.resolve("drawing").mkdirs()
        folder.resolve("drawing/mockup.html").writeText("<img src='${System.getProperty("user.home")}/a.png'>")

        assertContains(problem(), "drawing/mockup.html")
    }

    @Test
    fun typeAndSpacingComeFromTheTokens() {
        page("")
        build(folder, source)

        val css = folder.resolve("page/tokens.css").readText()

        assertContains(css, "--space-4: 16px;")
        assertContains(css, "--title-lg: 600 22px/28px var(--font-display);")
        assertContains(css, "--shadow-sticker: 3px 3px 0 light-dark(#23173b, #d9cfee);")
    }
}
