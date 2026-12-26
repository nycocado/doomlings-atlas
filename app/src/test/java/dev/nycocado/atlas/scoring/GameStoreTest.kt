package dev.nycocado.atlas.scoring

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

// A new store on the same file stands for the app after its process restarts.
@RunWith(RobolectricTestRunner::class)
class GameStoreTest {
    private val file = File(ApplicationProvider.getApplicationContext<Context>().filesDir, "game.json")

    @Test
    fun aSavedGameIsReadBackAfterARestart() {
        val game =
            SavedGame()
                .withPlayer("Ana", "classic/gene-pools/blue")
                .withPlayer("Bruno", "classic/gene-pools/pink")
                .pickCatastrophe(0, "classic/catastrophes/ice-age")
                .pickCatastrophe(2, "classic/catastrophes/the-big-one")
        GameStore(file).save(game)

        assertEquals(game, GameStore(file).load())
    }

    @Test
    fun noFileIsNoGame() {
        assertNull(GameStore(file).load())
    }

    @Test
    fun aFileThatCantBeReadIsNoGame() {
        // A folder where the file should be: reading it fails.
        file.mkdirs()

        assertNull(GameStore(file).load())
    }

    @Test
    fun aFileThatNoLongerReadsIsNoGame() {
        file.writeText("{\"players\": 3}")

        assertNull(GameStore(file).load())
    }
}
