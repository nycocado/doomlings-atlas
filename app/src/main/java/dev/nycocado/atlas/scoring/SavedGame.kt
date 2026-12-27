package dev.nycocado.atlas.scoring

import android.content.Context
import android.util.AtomicFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import javax.inject.Singleton

// One file in the app's storage, so the game survives the app being killed. It is a few hundred bytes, read and
// written on the spot.
class GameStore(
    file: File,
) {
    private val file = AtomicFile(file)

    // A file that can't be read counts as no game, like one that no longer decodes.
    fun load(): SavedGame? =
        try {
            file.baseFile.takeIf { it.exists() }?.let { SavedGame.decode(String(file.readFully())) }
        } catch (_: IOException) {
            null
        }

    fun clear() {
        file.delete()
    }

    // Throws when the game didn't reach the file.
    fun save(game: SavedGame) {
        val bytes = game.encode().toByteArray()
        val out = file.startWrite()
        try {
            out.write(bytes)
            // finishWrite syncs too, but only logs a failure.
            out.fd.sync()
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        file.finishWrite(out)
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
