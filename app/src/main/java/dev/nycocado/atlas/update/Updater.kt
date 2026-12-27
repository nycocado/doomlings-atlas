package dev.nycocado.atlas.update

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.annotation.VisibleForTesting
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

sealed interface UpdateState {
    data object Idle : UpdateState

    // Looking for this version's APK on the phone, or checking it.
    data object Checking : UpdateState

    // Bytes. The total is null until someone says it, the Release or the download itself.
    data class Downloading(
        val downloaded: Long,
        val total: Long?,
        val waiting: Waiting? = null,
    ) : UpdateState

    enum class Waiting {
        Network,

        // The server doesn't answer, and Download Manager will ask again later.
        Retry,
    }

    // A failure stays until the player tries again. A download the player cancels goes back to Idle instead.
    sealed interface Failure : UpdateState

    data object Failed : Failure

    // The download wasn't the Release's APK and was deleted.
    data object Corrupt : Failure

    // A finished download stays on the phone for the next try. One that didn't fit starts again.
    data object NoRoom : Failure

    // The Release's APK, but Android can't read it, as when it needs a newer one.
    data object Unsupported : Failure

    // What only an activity can do, which InstallUpdate takes up once.
    sealed interface Step : UpdateState

    data class OpenInstaller(
        val apk: Uri,
    ) : Step

    // The player has to let the app install others first.
    data object AskPermission : Step

    // The phone can't download the update, as when Download Manager is disabled.
    data object OpenReleasePage : Step
}

// The update from the tap on its button to the system installer, one per process. Where it stopped is read from the
// phone, never remembered: Android 11 ends the app when the player lets it install others.
@Singleton
class Updater
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
        val state: StateFlow<UpdateState> = mutableState.asStateFlow()

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val downloads = ApkDownloads(context)

        // Matches res/xml/update_paths.xml. Android leaves cacheDir out of its backup.
        private val folder = File(context.cacheDir, "updates")

        private val cleaning = scope.launch { deleteInstalled() }

        // From a tap or a download being followed until its result. The state can't say it alone: a tap only shows once there
        // is something to show.
        private val busy = AtomicBoolean()

        // Looking for an APK that takes less than this isn't shown, as it would only flash. Tests set it.
        @VisibleForTesting
        internal var unseen = 150.milliseconds

        fun install(update: AppUpdate) {
            val resting = mutableState.value
            if (resting != UpdateState.Idle && resting !is UpdateState.Failure) return
            if (!busy.compareAndSet(false, true)) return
            val tapped = TimeSource.Monotonic.markNow()
            scope.launch {
                val slow =
                    launch {
                        delay(unseen)
                        mutableState.compareAndSet(resting, UpdateState.Checking)
                    }
                cleaning.join()
                val result =
                    try {
                        get(update)
                    } catch (_: IOException) {
                        failed(update)
                    }
                slow.cancelAndJoin()
                val left = CHECKING_SHOWN - tapped.elapsedNow()
                if (result is UpdateState.Failure && left.isPositive()) {
                    mutableState.value = UpdateState.Checking
                    delay(left)
                }
                mutableState.value = result
                busy.set(false)
            }
        }

        // Follows the download that an earlier run of the app left unfinished. Removes one that is stuck, and what is left of
        // other versions.
        fun resume(update: AppUpdate) {
            scope.launch {
                cleaning.join()
                val another = { name: String -> versionOf(name) != update.version }
                folder.listFiles { file -> another(file.name) }?.forEach(File::delete)
                downloads.clear(another)
                downloads.clearStuck()
                val download =
                    try {
                        downloads.unfinished(update.version)
                    } catch (_: IOException) {
                        null
                    } ?: return@launch
                if (!busy.compareAndSet(false, true)) return@launch
                if (mutableState.compareAndSet(UpdateState.Idle, download.progress(update))) {
                    mutableState.value = follow(download.id, update)
                }
                busy.set(false)
            }
        }

        // The setting gives no result: what the player chose is read again.
        fun backFromSetting(update: AppUpdate) {
            if (context.packageManager.canRequestPackageInstalls()) install(update)
        }

        fun taken() {
            mutableState.value = UpdateState.Idle
        }

        private suspend fun get(update: AppUpdate): UpdateState {
            if (apk(update).isFile) {
                mutableState.value = UpdateState.Checking
                handOver(update).let { if (it != null && it != UpdateState.Corrupt) return it }
            }
            // One that ended while the app was closed.
            downloads.finished(update.version)?.let { file ->
                mutableState.value = UpdateState.Checking
                (keep(file, update) ?: handOver(update)).let { if (it != null && it != UpdateState.Corrupt) return it }
            }
            downloads.unfinished(update.version)?.let { return follow(it.id, update) }
            mutableState.value = UpdateState.Downloading(0, update.size)
            val id = downloads.start(update) ?: return UpdateState.OpenReleasePage
            return follow(id, update)
        }

        private suspend fun follow(
            id: Long,
            update: AppUpdate,
        ): UpdateState {
            val download =
                try {
                    ended(id, update) ?: return UpdateState.Idle
                } catch (_: IOException) {
                    // The download may still go on: the next tap follows it.
                    return failed(update)
                }
            if (download.outOfRoom) return UpdateState.NoRoom
            if (!download.succeeded || download.file == null) return failed(update)
            mutableState.value = UpdateState.Checking
            return keep(download.file, update) ?: handOver(update) ?: failed(update)
        }

        // On a full phone Download Manager doesn't always say that it was for lack of room.
        private fun failed(update: AppUpdate) =
            if (freeBytes() < (update.size ?: 1)) UpdateState.NoRoom else UpdateState.Failed

        // Null when the player cancelled it. Download Manager is asked again and again: it says that a cancelled download
        // ended before the download is gone, and never says how far one is.
        private suspend fun ended(
            id: Long,
            update: AppUpdate,
        ): ApkDownload? {
            var pendingPolls = 0
            var retrying = false
            var downloaded = 0L
            while (true) {
                // Only with a screen to show it and to act on the end: Android doesn't let a backgrounded app open the
                // installer.
                mutableState.subscriptionCount.first { it > 0 }
                val download = downloads.find(id) ?: return null
                if (download.ended) return download
                pendingPolls = if (download.pending) pendingPolls + 1 else 0
                // Each attempt counts as running, also at a server that doesn't answer: only more bytes end the wait.
                retrying = download.waitingToRetry || (retrying && download.downloaded <= downloaded)
                downloaded = download.downloaded
                mutableState.value = download.progress(update, stuck = pendingPolls > PENDING_POLLS, retrying)
                delay(POLL_MILLIS)
            }
        }

        // Moves the APK to the app's own cache folder, and takes the download and its notification out of Download Manager.
        // Null when it did.
        private fun keep(
            download: File,
            update: AppUpdate,
        ): UpdateState.Failure? {
            folder.deleteRecursively()
            val kept = hasRoomFor(download) && copy(download, apk(update))
            // It stays in Download Manager, for the next try.
            if (!kept && !hasRoomFor(download)) return UpdateState.NoRoom
            downloads.clear()
            return if (kept) null else UpdateState.Failed
        }

        private fun hasRoomFor(file: File) = freeBytes() >= file.length()

        private fun freeBytes() = StatFs(context.cacheDir.path).availableBytes

        private fun copy(
            from: File,
            to: File,
        ): Boolean =
            try {
                from.copyTo(to)
                true
            } catch (_: IOException) {
                to.delete()
                false
            }

        private fun apk(update: AppUpdate) = File(folder, apkName(update.version))

        // Checks the APK kept on the phone; null when there is none.
        private fun handOver(update: AppUpdate): UpdateState? {
            val apk = apk(update)
            if (!apk.isFile) return null
            val intact = apk.hasDigest(update.sha256)
            val contents = if (intact) apk.readPackage(context) else null
            return when {
                // Kept, so that the next tap says so again with no download.
                intact && contents == null -> {
                    UpdateState.Unsupported
                }

                contents == null || !contents.isAtlas(context) -> {
                    apk.delete()
                    UpdateState.Corrupt
                }

                context.packageManager.canRequestPackageInstalls() -> {
                    UpdateState.OpenInstaller(
                        FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
                    )
                }

                else -> {
                    UpdateState.AskPermission
                }
            }
        }

        private fun deleteInstalled() {
            val installed =
                context.packageManager
                    .getPackageInfo(context.packageName, 0)
                    .versionName
                    .orEmpty()
            val old = { name: String -> !isNewerVersion(versionOf(name), installed) }
            folder.listFiles { file -> old(file.name) }?.forEach(File::delete)
            // At every start of the app, so Download Manager is only asked when it left something.
            if (downloads.files().any { old(it.name) }) downloads.clear(old)
        }
    }

private fun ApkDownload.progress(
    update: AppUpdate,
    stuck: Boolean = false,
    retrying: Boolean = waitingToRetry,
) = UpdateState.Downloading(
    downloaded,
    total ?: update.size,
    when {
        waitingForNetwork || stuck -> UpdateState.Waiting.Network
        retrying -> UpdateState.Waiting.Retry
        else -> null
    },
)

private const val POLL_MILLIS = 500L

// A tap that fails at once would otherwise change nothing the player can see.
private val CHECKING_SHOWN = 600.milliseconds

// With no network a download never starts, and Download Manager doesn't say why. With one it starts in a moment.
private const val PENDING_POLLS = 5

private const val APK_PREFIX = "doomlings-atlas-v"

internal fun apkName(version: String) = "$APK_PREFIX$version.apk"

private fun versionOf(fileName: String) = fileName.substringAfter(APK_PREFIX).removeSuffix(".apk")
