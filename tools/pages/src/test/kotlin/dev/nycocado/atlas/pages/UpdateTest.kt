package dev.nycocado.atlas.pages

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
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
private const val NIGHT = "_Dark_d19fbf1f_0.png"

/** What the commands leave in the folders of the pages, one run after another. */
class UpdateTest {
    private val pages = Files.createTempDirectory("pages").toFile()
    private val folder = pages.resolve("7-before-after")
    private val icon = Box(100, 500, 40, 40)

    @AfterTest
    fun clean() {
        pages.deleteRecursively()
    }

    private fun changed(
        name: String,
        color: Int = RED,
    ) = version("dir/$name", "dir/$name", screen(), screen().fill(icon, color))

    private fun compared(vararg versions: Version) =
        comparePage(folder, versions.toList(), emptyList(), Commits("1111111", "2222222", 7), "en")

    private fun data(folder: File): JsonObject =
        Json.parseToJsonElement(folder.resolve("page.json").readText()).jsonObject

    private fun start(
        kind: String,
        page: String,
    ) = startPage(kind, page, pages, "abc1234", "en")

    @Test
    fun anImageRedrawnInsideTheSameChangeIsToLookAtAgain() {
        val large = "AboutFontScale200Screenshot_7a166d08_0.png"
        compared(changed("AboutScreenshot$DAY"), changed("AboutScreenshot$NIGHT"), changed(large))
        val change = decodeComparison(folder.resolve(COMPARISON).readText()).changes.single()

        val fixed =
            version("dir/$large", "dir/$large", screen(), screen().fill(icon, RED).fill(Box(110, 510, 9, 9), BLUE))
        val said = compared(changed("AboutScreenshot$DAY"), changed("AboutScreenshot$NIGHT"), fixed)

        assertEquals(listOf(change.id), decodeComparison(folder.resolve(COMPARISON).readText()).changes.map { it.id })
        assertContains(said, "to look at: images/About-200.png\n")
    }

    @Test
    fun aTypoInTheDataLeavesTheLastComparisonAsItWas() {
        compared(changed("AboutScreenshot$DAY"))
        val before = folder.resolve(COMPARISON).readText()
        folder.resolve("page.json").writeText("""{"texts": {},}""")

        val problem = assertFailsWith<Problem> { compared(changed("NoticeScreenshot$DAY")) }

        assertContains(problem.message.orEmpty(), "page.json is not valid JSON")
        assertEquals(before, folder.resolve(COMPARISON).readText())
    }

    @Test
    fun whatNoLongerDiffersLeavesThePage() {
        compared(changed("AboutScreenshot$DAY"))
        val change = decodeComparison(folder.resolve(COMPARISON).readText()).changes.single()

        val said = compared()

        assertContains(said, "No saved image differs")
        assertContains(said, "${change.id}")
        assertEquals(emptyList(), decodeComparison(folder.resolve(COMPARISON).readText()).shots)
        assertFalse(folder.resolve("images").exists())
    }

    @Test
    fun aComparisonWithNoDifferenceStartsNoPage() {
        compared()

        assertFalse(folder.exists())
    }

    @Test
    fun theKindsOfPageOfATicketStandSideBySide() {
        start("mockup", "321")
        val mockup = pages.resolve("321-mockup/page.json").readText()

        start("report", "321")
        comparePage(
            pages.resolve("321-before-after"),
            listOf(changed("A$DAY")),
            emptyList(),
            Commits("1", "2", 321),
            "en",
        )

        assertEquals(setOf("321-mockup", "321-report", "321-before-after"), pages.list()!!.toSet())
        assertEquals(mockup, pages.resolve("321-mockup/page.json").readText())
    }

    @Test
    fun aPageThatIsThereIsLeftAloneAndSaysHowToStartAnother() {
        start("mockup", "321")

        val problem = assertFailsWith<Problem> { start("mockup", "321") }

        assertContains(problem.message.orEmpty(), "new mockup 321-2")
        start("mockup", "321-2")
        val second = assertFailsWith<Problem> { start("mockup", "321-2") }
        assertTrue(second.message.orEmpty().endsWith("new mockup 321-3"))
    }

    @Test
    fun aLaterMockupKeepsTheNumberOfItsTicket() {
        start("mockup", "321-2")

        val data = data(pages.resolve("321-2-mockup"))
        assertEquals("321", data.getValue("source").jsonObject.string("number"))
        assertEquals("#321 mockup 2", data.string("name"))
    }

    @Test
    fun aPageWithoutATicketAsksForItsSource() {
        start("report", "architecture-2026-12-25")

        assertFalse("source" in data(pages.resolve("architecture-2026-12-25-report")))
    }

    @Test
    fun aNameThatStartsWithADateIsNoTicket() {
        for (name in listOf("2026-12-25-audit", "2026-12-25", "20261225-audit")) {
            start("report", name)

            val data = data(pages.resolve("$name-report"))
            assertFalse("source" in data, name)
            assertFalse("name" in data, name)
        }
    }

    @Test
    fun aSecondPageOfAPullRequestHasATitleOfItsOwn() {
        fun nameIn(folder: String): String? {
            val versions = listOf(changed("AboutScreenshot$DAY"))
            comparePage(pages.resolve(folder), versions, emptyList(), Commits("1111111", "2222222", 350), "en")
            val data = data(pages.resolve(folder))
            assertEquals("350", data.getValue("source").jsonObject.string("number"))
            return data.string("name")
        }

        assertEquals(null, nameIn("350-before-after"))
        assertEquals("#350 before and after 2", nameIn("350-2-before-after"))
        assertEquals("#350 before and after icons", nameIn("icons"))
    }
}
