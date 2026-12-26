package dev.nycocado.atlas.scoring

import android.content.Context
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

// Up to Android 10 the good file becomes a backup while the new one is written: the app can die in between.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
class GameBackupTest {
    private val folder = ApplicationProvider.getApplicationContext<Context>().filesDir
    private val file = File(folder, "game.json")
    private val game = SavedGame().withPlayer("Ana", "classic/gene-pools/blue")

    @Test
    fun aGameWithOnlyItsBackupOnDiskIsReadBack() {
        GameStore(file).save(game)
        AtomicFile(file).startWrite().close()
        file.delete()
        assertTrue(File(folder, "game.json.bak").exists())

        assertEquals(game, GameStore(file).load())
    }

    @Test
    fun aSaveCutInTheMiddleLeavesTheGameAsItWas() {
        GameStore(file).save(game)
        AtomicFile(file).startWrite().use { it.write("{\"play".toByteArray()) }

        assertEquals(game, GameStore(file).load())
    }
}
