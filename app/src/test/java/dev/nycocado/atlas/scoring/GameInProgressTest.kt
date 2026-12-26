package dev.nycocado.atlas.scoring

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

// A new owner on the same file stands for the app after its process restarts.
@RunWith(RobolectricTestRunner::class)
class GameInProgressTest {
    private val folder = ApplicationProvider.getApplicationContext<Context>().filesDir
    private val file = File(folder, "game.json")

    // Saving writes this file first: a folder in its place makes every save fail.
    private val blocked = File(folder, "game.json.new")

    private fun owner() = GameInProgress(GameStore(file))

    private val GameInProgress.names get() = game.value?.players?.map { it.name }

    @Test
    fun aFailedSaveKeepsTheGameAndSaysSoUntilOneWorks() {
        val owner = owner().apply { start() }
        owner.change { it.withPlayer("Ana", "blue") }
        assertFalse(owner.saveFailed.value)

        blocked.mkdirs()
        owner.change { it.withPlayer("Bruno", "pink") }

        assertTrue(owner.saveFailed.value)
        assertEquals(listOf("Ana", "Bruno"), owner.names)
        assertEquals(listOf("Ana"), owner().names)

        blocked.delete()
        owner.change { it.withPlayer("Carla", "green") }

        assertFalse(owner.saveFailed.value)
        assertEquals(listOf("Ana", "Bruno", "Carla"), owner().names)
    }

    @Test
    fun aFailureIsToldOncePerGameAndAgainAfterASaveWorks() {
        blocked.mkdirs()
        val owner = owner().apply { start() }
        assertTrue(owner.failureUntold.value)
        owner.failureTold()
        owner.change { it.copy(step = GameStep.Piles) }
        assertFalse(owner.failureUntold.value)

        // A new game after one nobody touched is news again. Dropping it clears what blocked the save too.
        owner.dropIfUntouched()
        blocked.mkdirs()
        owner.start()
        assertTrue(owner.failureUntold.value)
        owner.failureTold()

        blocked.delete()
        owner.change { it.withPlayer("Ana", "blue") }
        assertFalse(owner.failureUntold.value)
        blocked.mkdirs()
        owner.change { it.withPlayer("Bruno", "pink") }
        assertTrue(owner.failureUntold.value)
    }

    // A game.json that can't be replaced: the new file is written, but never takes its place.
    @Test
    fun aSaveThatCantTakeTheOldFilesPlaceIsAFailedOne() {
        val owner = owner()
        File(file, "in the way").mkdirs()

        owner.start()

        assertTrue(owner.saveFailed.value)
    }

    @Test
    fun aChangeThatChangesNothingIsSavedOnlyAfterAFailedSave() {
        val owner = owner().apply { start() }
        file.delete()
        owner.change { it.copy(step = GameStep.Match) }
        assertFalse(file.exists())

        blocked.mkdirs()
        owner.change { it.withPlayer("Ana", "blue") }
        blocked.delete()
        owner.change { it }

        assertFalse(owner.saveFailed.value)
        assertEquals(listOf("Ana"), owner().names)
    }

    @Test
    fun aNewGameReplacesTheOneInProgressAndOpensOnMatch() {
        val owner = owner().apply { start() }
        owner.change { it.withPlayer("Ana", "blue").copy(step = GameStep.Result) }

        owner.start()

        assertEquals(emptyList<String>(), owner().names)
        assertEquals(GameStep.Match, owner().game.value?.step)
    }

    @Test
    fun onlyAnUntouchedGameIsDropped() {
        val owner = owner().apply { start() }
        owner.dropIfUntouched()
        assertNull(owner.game.value)
        assertNull(owner().game.value)

        owner.start()
        owner.change { it.withPlayer("Ana", "blue") }
        owner.dropIfUntouched()
        assertEquals(listOf("Ana"), owner().names)
    }

    @Test
    fun aChangeWithNoGameInProgressStartsNone() {
        val owner = owner()

        owner.change { it.withPlayer("Ana", "blue") }

        assertNull(owner.game.value)
        assertFalse(file.exists())
    }
}
