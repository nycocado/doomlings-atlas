package dev.nycocado.atlas.pages

import kotlin.test.Test
import kotlin.test.assertEquals

private const val DAY = "_Light_b29dc7a7_0.png"
private const val NIGHT = "_Dark_d19fbf1f_0.png"

class ComparisonTest {
    private val icon = Box(100, 500, 40, 40)

    private fun changed(
        name: String,
        at: Box = icon,
        color: Int = RED,
    ) = version("dir/$name", "dir/$name", screen(), screen().fill(at, color))

    private fun new(name: String) = version(null, "dir/$name", after = screen())

    private fun gone(name: String) = version("dir/$name", null, before = screen())

    @Test
    fun theSameChangeInBothThemesAndAt200IsOneChangeOfOneScreen() {
        val comparison =
            compare(
                listOf(
                    changed("AboutScreenshot$DAY"),
                    changed("AboutScreenshot$NIGHT", color = BLUE),
                    changed("AboutFontScale200Screenshot_7a166d08_0.png", at = Box(140, 560, 60, 60)),
                ),
            )

        val change = comparison.changes.single()
        assertEquals("About", change.screen)
        assertEquals(listOf("light", "dark", "200%"), change.places.map { comparison.shots[it.shot].variant })
        assertEquals(listOf("About"), comparison.screens.map { it.name })
    }

    @Test
    fun theSameChangeInManyScreensIsOneChangeOfOneOfThem() {
        val names = listOf("CompendiumUpdate", "Compendium", "CompendiumPortuguese")

        val comparison = compare(names.map { changed("${it}Screenshot$DAY") })

        assertEquals("Compendium", comparison.changes.single().screen)
        assertEquals(
            listOf("CompendiumPortuguese", "CompendiumUpdate"),
            comparison.changes
                .single()
                .alsoIn(comparison)
                .map { it.name },
        )
        assertEquals(listOf("Compendium"), comparison.screens.filter { it.changes.isNotEmpty() }.map { it.name })
        assertEquals(3, comparison.shots.size)
    }

    @Test
    fun theSameChangeDrawnHalfAPixelAsideIsStillTheSame() {
        fun soft(
            name: String,
            x: Int,
            edge: Int,
        ) = version(
            "dir/$name",
            "dir/$name",
            screen(),
            screen().fill(Box(x, 500, 40, 40), RED).fill(Box(x, 500, 1, 40), edge),
        )

        val comparison =
            compare(listOf(soft("AboutScreenshot$DAY", 100, GRAYS[8]), soft("NoticeScreenshot$DAY", 160, RED)))

        assertEquals(1, comparison.changes.size)
    }

    @Test
    fun differentWordsOfTheSameSizeAreNotJoined() {
        fun word(
            name: String,
            vararg letters: Int,
        ) = version(
            "dir/$name",
            "dir/$name",
            screen(),
            screen().also { picture -> letters.forEach { picture.fill(Box(100 + it, 500, 4, 30), RED) } },
        )

        val comparison =
            compare(listOf(word("AboutScreenshot$DAY", 0, 10, 30, 46), word("NoticeScreenshot$DAY", 0, 16, 36, 46)))

        assertEquals(2, comparison.changes.size)
    }

    @Test
    fun differentChangesAreNotJoined() {
        val comparison =
            compare(listOf(changed("AboutScreenshot$DAY"), changed("NoticeScreenshot$DAY", at = Box(10, 10, 80, 30))))

        assertEquals(listOf("About", "Notice"), comparison.changes.map { it.screen })
    }

    @Test
    fun aScreenWithItsOwnChangeListsOnlyThatOne() {
        val both =
            version(
                "dir/NoticeScreenshot$DAY",
                "dir/NoticeScreenshot$DAY",
                screen(),
                screen().fill(icon, RED).fill(Box(10, 10, 80, 30), BLUE),
            )

        val comparison = compare(listOf(changed("AboutScreenshot$DAY"), both))

        // The screen with the most changes shows them all, so the other one has nothing of its own.
        assertEquals(listOf("Notice", "Notice"), comparison.changes.map { it.screen })
        assertEquals(listOf("About"), comparison.changes.flatMap { it.alsoIn(comparison) }.map { it.name })
    }

    @Test
    fun newAndGoneScreensAreListedWithEveryImage() {
        val comparison =
            compare(listOf(new("ScoreScreenshot$DAY"), new("ScoreScreenshot$NIGHT"), gone("OldScreenshot$DAY")))

        assertEquals(
            mapOf("Old" to listOf(Status.GONE), "Score" to listOf(Status.NEW, Status.NEW)),
            comparison.screens.associate { screen -> screen.name to screen.shots.map { comparison.shots[it].status } },
        )
    }

    @Test
    fun equalPixelsAreNoChangeButStayAccountedFor() {
        val comparison = compare(listOf(version("dir/AScreenshot$DAY", "dir/AScreenshot$DAY", screen(), screen())))

        assertEquals(listOf(Status.SAME), comparison.shots.map { it.status })
        assertEquals(emptyList(), comparison.changes)
    }

    @Test
    fun anImageWithAnotherHashIsTheSamePreview() {
        val versions =
            pairs(
                before =
                    listOf(
                        "dir/AboutScreenshot_f5130058_0.png",
                        "dir/OldNameScreenshot$DAY",
                        "dir/GoneScreenshot$DAY",
                    ),
                after =
                    listOf(
                        "dir/AboutScreenshot_54eb4331_0.png",
                        "dir/NewNameScreenshot$DAY",
                        "dir/AddedScreenshot$DAY",
                    ),
                renames = mapOf("dir/OldNameScreenshot$DAY" to "dir/NewNameScreenshot$DAY"),
            )

        assertEquals(
            listOf(
                "dir/AboutScreenshot_f5130058_0.png" to "dir/AboutScreenshot_54eb4331_0.png",
                "dir/OldNameScreenshot$DAY" to "dir/NewNameScreenshot$DAY",
                "dir/GoneScreenshot$DAY" to null,
                null to "dir/AddedScreenshot$DAY",
            ),
            versions,
        )
    }

    @Test
    fun anIdStaysTheSameWhenOnlyAnotherChangeComesBeforeIt() {
        val alone = compare(listOf(changed("AboutScreenshot$DAY"))).changes.single()
        val second =
            compare(
                listOf(
                    version(
                        "dir/AboutScreenshot$DAY",
                        "dir/AboutScreenshot$DAY",
                        screen(),
                        screen().fill(icon, RED).fill(Box(10, 10, 80, 30), BLUE),
                    ),
                ),
            ).changes[1]

        assertEquals(alone.id, second.id)
    }

    @Test
    fun variantsThatDidNotChangeAreNamed() {
        val comparison =
            compare(listOf(changed("AboutScreenshot$DAY")), unchanged = listOf("dir/AboutScreenshot$NIGHT"))

        assertEquals(listOf("dark"), comparison.screens.single().unchanged)
    }

    @Test
    fun previewsWithTheSameNameInTwoFilesAreTwoScreens() {
        val comparison =
            compare(
                listOf(new("CardTestKt/AboutScreenshot$DAY"), new("GameTestKt/AboutScreenshot$DAY")),
                unchanged = listOf("dir/GameTestKt/AboutScreenshot$NIGHT"),
            )

        assertEquals(listOf("CardTestKt.About", "GameTestKt.About"), comparison.screens.map { it.name })
        assertEquals(listOf(emptyList(), listOf("dark")), comparison.screens.map { it.unchanged })
        assertEquals(2, comparison.shots.distinctBy { it.file(false) }.size)
    }

    @Test
    fun foldersWithTheSameNameAreToldApartByTheOnesAroundThem() {
        val comparison =
            compare(
                listOf(new("cards/ScreenTestKt/AboutScreenshot$DAY"), new("game/ScreenTestKt/AboutScreenshot$DAY")),
            )

        assertEquals(
            listOf("cards.ScreenTestKt.About", "game.ScreenTestKt.About"),
            comparison.screens.map { it.name },
        )
    }

    @Test
    fun variantsThatOnlyTheHashTellsApartHaveAFileEach() {
        val comparison =
            compare(listOf(new("AboutScreenshot$DAY"), new("AboutScreenshot_Light_ffffffff_0.png")))

        assertEquals(listOf("About"), comparison.screens.map { it.name })
        assertEquals(2, comparison.shots.distinctBy { it.file(false) }.size)
    }
}
