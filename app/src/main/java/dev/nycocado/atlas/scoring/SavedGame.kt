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

    fun save(game: SavedGame) {
        val out = file.startWrite()
        try {
            out.write(game.encode().toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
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
