package dev.nycocado.atlas.recognition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CardEmbeddingsTest {
    private val header = """{"dimensions": 2, "cards": ["classic/a", "classic/b", "classic/c"]}""" + "\n"

    // 1 is 00 00 80 3f and -1 is 00 00 80 bf, with the lowest byte first.
    private val zero = listOf(0, 0, 0, 0)
    private val one = listOf(0, 0, 0x80, 0x3f)
    private val minusOne = listOf(0, 0, 0x80, 0xbf)
    private val rows = one + zero + zero + one + zero + minusOne

    private fun file(
        header: String = this.header,
        rows: List<Int> = this.rows,
    ) = header.encodeToByteArray() + rows.map { it.toByte() }

    private fun assertRefused(file: ByteArray) {
        assertFailsWith<IllegalArgumentException> { CardEmbeddings.decode(file) }
    }

    @Test
    fun eachRowBelongsToTheCardTheFileGivesIt() {
        val images = CardEmbeddings.decode(file())
        assertEquals(listOf("classic/a", "classic/b", "classic/c"), images.cards)
        val similarities = images.similarities(floatArrayOf(0f, 3f)) { true }
        assertEquals(
            listOf(LikelyCard("classic/a", 0f), LikelyCard("classic/b", 1f), LikelyCard("classic/c", -1f)),
            similarities,
        )
    }

    @Test
    fun aFileCutShortIsRefused() {
        val whole = file()
        for (size in whole.indices) assertRefused(whole.copyOf(size))
    }

    @Test
    fun aFileOfAnotherSizeIsRefused() {
        assertRefused(file(rows = rows + zero))
        assertRefused(file(rows = rows + one + zero))
        assertRefused(file(header.replace("2", "3")))
        assertRefused(file(header.replace(""", "classic/c"""", "")))
        // Three rows of 1431655767 values would take as many bytes as these if their count overflowed.
        assertRefused(file(header.replace("2", "1431655767"), rows.take(20)))
    }

    @Test
    fun aCardNamedTwiceIsRefused() {
        assertRefused(file(header.replace("classic/c", "classic/a")))
    }

    @Test
    fun aFileOfNoCardsIsRefused() {
        assertRefused(file("""{"dimensions": 2, "cards": []}""" + "\n", emptyList()))
        assertRefused(file("""{"dimensions": 0, "cards": ["classic/a"]}""" + "\n", emptyList()))
    }

    @Test
    fun rowsThatAreNotEmbeddingsAreRefused() {
        // The highest byte first, as another writer could leave them, a value that is no number, and an empty row.
        assertRefused(file(rows = rows.chunked(4).flatMap { it.reversed() }))
        assertRefused(file(rows = listOf(0, 0, 0xc0, 0x7f) + rows.drop(4)))
        assertRefused(file(rows = zero + rows.drop(4)))
    }
}
