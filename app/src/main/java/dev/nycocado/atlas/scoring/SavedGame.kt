package dev.nycocado.atlas.scoring

import android.content.Context
import android.util.AtomicFile
import androidx.core.util.readText
import androidx.core.util.tryWrite
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import javax.inject.Singleton

// One file in the app's storage, so the game survives the app being killed. It is a few kilobytes at most, read and
// written on the spot.
class GameStore(
    file: File,
) {
    private val file = AtomicFile(file)

    // A file that can't be read counts as no game, like one that no longer decodes. Asking first whether the file is there
    // would miss its backup, which a save cut short leaves alone on disk up to Android 10 and reading brings back.
    fun load(): SavedGame? =
        try {
            SavedGame.decode(file.readText())
        } catch (_: IOException) {
            null
        }

    fun clear() {
        file.delete()
    }

    // Throws when the game didn't reach the file.
    fun save(game: SavedGame) {
        val bytes = game.encode().toByteArray()
        file.tryWrite {
            it.write(bytes)
            // Finishing the write syncs too, but only logs a failure.
            it.fd.sync()
        }
        // Nor does it say when the new file couldn't take the old one's place.
        if (!file.readFully().contentEquals(bytes)) throw IOException("The saved game wasn't replaced")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object GameStoreModule {
    @Provides
    @Singleton
    fun gameStore(
        @ApplicationContext context: Context,
    ) = GameStore(File(context.filesDir, "game.json"))
}
