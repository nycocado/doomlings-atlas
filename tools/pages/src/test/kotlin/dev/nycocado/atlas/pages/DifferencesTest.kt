package dev.nycocado.atlas.pages

import kotlin.test.Test
import kotlin.test.assertEquals

class DifferencesTest {
    @Test
    fun equalImagesHaveNoDifference() {
        assertEquals(emptyList(), differences(screen(), screen()))
    }

    @Test
    fun aRecoloredIconIsOneChangeAtItsPlace() {
        val before = screen().fill(Box(100, 500, 40, 40), RED)
        val after = screen().fill(Box(100, 500, 40, 40), BLUE)

        assertEquals(listOf(Difference.changed(Box(100, 500, 40, 40))), differences(before, after))
    }

    @Test
    fun changesFarApartAreListedOneByOne() {
        val after = screen().fill(Box(20, 500, 40, 40), RED).fill(Box(300, 500, 40, 40), RED)

        assertEquals(
            listOf(Difference.changed(Box(20, 500, 40, 40)), Difference.changed(Box(300, 500, 40, 40))),
            differences(screen(), after),
        )
    }

    @Test
    fun aSinglePixelIsListed() {
        assertEquals(
            listOf(Difference.changed(Box(7, 9, 1, 1))),
            differences(screen(), screen().fill(Box(7, 9, 1, 1), RED)),
        )
    }

    @Test
    fun aBlockThatGrowsIsOneChangeAndAllItPushesDownIsOneMove() {
        val before = screen().fill(Box(20, 40, 360, 60), BLUE).rows(from = 140, count = 5)
        val after = screen().fill(Box(20, 40, 360, 90), BLUE).rows(from = 170, count = 5)

        val (grown, moved) = differences(before, after).also { assertEquals(2, it.size) }

        assertEquals(Difference.Kind.CHANGED, grown.kind)
        // Only the 30 new rows of the block differ.
        assertEquals(Box(20, 100, 360, 30), grown.after)
        assertEquals(Difference.moved(Box(20, 140, 360, 440), Box(20, 170, 360, 440), listOf(30)), moved)
    }

    @Test
    fun aChangeInsideWhatMovedKeepsItsPlaceInBothImages() {
        val before = screen().fill(Box(20, 40, 360, 60), BLUE).rows(from = 140, count = 5)
        val after =
            screen()
                .fill(Box(20, 40, 360, 90), BLUE)
                .rows(from = 170, count = 5)
                .fill(Box(300, 380, 40, 40), RED)

        val inside = differences(before, after).filter { it.kind == Difference.Kind.CHANGED }[1]

        assertEquals(Box(300, 380, 40, 40), inside.after)
        assertEquals(Box(300, 350, 40, 40), inside.before)
    }

    @Test
    fun whatStaysOverMovedContentIsNoChange() {
        fun list(from: Int) =
            screen().rows(from, count = 8).also { picture ->
                // Round at both ends, as the dock is, so no two of its rows are alike.
                repeat(60) { picture.fill(Box(110 - it, 700 + it, 180 + it, 1), BLUE) }
            }

        val found = differences(list(40).fill(Box(20, 4, 60, 10), RED), list(60).fill(Box(20, 4, 60, 30), RED))

        assertEquals(listOf(Difference.Kind.CHANGED, Difference.Kind.MOVED), found.map { it.kind }, "$found")
        assertEquals(listOf(20), found[1].by)
    }

    @Test
    fun aPaneThatMovesBesideOneThatStaysIsAMove() {
        fun panes(right: Int) =
            image(800, 800).rows(from = 40, count = 7).also { picture ->
                picture.fill(Box(420, right - 20, 360, 10), BLUE)
                repeat(200) { picture.fill(Box(420 + it, right + it, 100, 1), RED) }
            }

        val found = differences(panes(60).fill(Box(420, 4, 360, 10), RED), panes(100).fill(Box(420, 4, 360, 50), RED))

        assertEquals(listOf(40), found.single { it.kind == Difference.Kind.MOVED }.by)
        assertEquals(420, found.minOf { it.after!!.x })
    }

    @Test
    fun aBlockThatComesInIsOneChangeWhateverIsInIt() {
        val before = screen().rows(from = 40, count = 4)
        val after =
            screen()
                .rows(from = 40, count = 1)
                .fill(Box(20, 140, 60, 40), RED)
                .fill(Box(300, 200, 60, 40), RED)
                .also { picture -> screen().rows(from = 40, count = 4).copyTo(picture, from = 130, to = 290) }

        assertEquals(
            listOf(Box(20, 140, 340, 100)),
            differences(before, after).filter { it.kind == Difference.Kind.CHANGED }.map { it.after },
        )
    }

    @Test
    fun aTallerImageIsComparedToo() {
        val before = image(400, 100).fill(Box(20, 20, 360, 60), BLUE)
        val after = image(400, 200).fill(Box(20, 20, 360, 60), BLUE).fill(Box(20, 120, 360, 60), RED)

        assertEquals(Box(20, 120, 360, 60), differences(before, after).single().after)
    }

    @Test
    fun onlyMoreEmptySpaceIsListed() {
        val before = image(400, 100).fill(Box(20, 20, 360, 60), BLUE)
        val after = image(400, 130).fill(Box(20, 20, 360, 60), BLUE)

        assertEquals(1, differences(before, after).size)
    }
}
