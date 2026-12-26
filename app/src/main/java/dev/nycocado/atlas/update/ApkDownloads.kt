package dev.nycocado.atlas.update

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.os.Environment
import androidx.core.net.toFile
import androidx.core.net.toUri
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.days

internal class ApkDownload(
    val id: Long,
    val name: String,
    private val status: Int,
    private val reason: Int,
    val file: File?,
    val downloaded: Long,
    // Null until the server says it.
    val total: Long?,
    private val lastChange: Long,
) {
    val succeeded get() = status == DownloadManager.STATUS_SUCCESSFUL
    val ended get() = succeeded || status == DownloadManager.STATUS_FAILED
    val pending get() = status == DownloadManager.STATUS_PENDING

    // Android can leave one that never moves again.
    val stuck get() = !ended && System.currentTimeMillis() - lastChange > 1.days.inWholeMilliseconds

    val waitingForNetwork
        get() =
            status == DownloadManager.STATUS_PAUSED &&
                (
                    reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK ||
                        reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI
                )

    val waitingToRetry
        get() = status == DownloadManager.STATUS_PAUSED && reason == DownloadManager.PAUSED_WAITING_TO_RETRY

    val outOfRoom
        get() = status == DownloadManager.STATUS_FAILED && reason == DownloadManager.ERROR_INSUFFICIENT_SPACE
}

// Download Manager, which goes on with a download after the app is closed. It holds only the update's: at most one.
// Where the player or a company disabled it, its provider isn't there: a query gives null, and the rest throws
// IllegalArgumentException. On a full phone its database can fail, with an exception of its own: here all but clearing throw
// IOException then.
internal class ApkDownloads(
    private val context: Context,
) {
    private val manager = context.getSystemService(DownloadManager::class.java)

    // Null on a phone with no external storage.
    private val folder get() = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)

    fun files(): List<File> = folder?.listFiles().orEmpty().toList()

    // Null where the phone can't download it.
    fun start(update: AppUpdate): Long? {
        clear()
        val folder = folder ?: return null
        val name = apkName(update.version)
        // A path of its own: Download Manager may still be closing a removed download's file, and deletes it once it does.
        val file = File(folder, "${System.currentTimeMillis()}-$name")
        val request =
            DownloadManager
                .Request(update.apkUrl.toUri())
                .addRequestHeader("User-Agent", USER_AGENT)
                .setTitle(name)
                .setMimeType(APK_TYPE)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(file.toUri())
        val id =
            try {
                manager.enqueue(request)
            } catch (_: IllegalArgumentException) {
                return null
            } catch (e: RuntimeException) {
                // Older versions trip over the missing id instead of giving -1.
                throw IOException(e)
            }
        if (id < 0) throw IOException("No download")
        return id
    }

    // Null when the download is gone, as when the player cancels it from its notification.
    fun find(id: Long): ApkDownload? = query(DownloadManager.Query().setFilterById(id)).firstOrNull()

    fun finished(version: String): File? = all(version).firstOrNull { it.succeeded && it.file?.isFile == true }?.file

    fun unfinished(version: String): ApkDownload? = all(version).firstOrNull { !it.ended && !it.stuck }

    private fun all(version: String) = query(DownloadManager.Query()).filter { it.name == apkName(version) }

    // Takes the downloads out of Download Manager, running or not, with their notifications and files.
    fun clear(which: (name: String) -> Boolean = { true }) {
        remove { which(it.name) }
        files().filter { which(it.name) }.forEach(File::delete)
    }

    fun clearStuck() = remove { it.stuck }

    private fun remove(which: (ApkDownload) -> Boolean) {
        try {
            val ids = query(DownloadManager.Query()).filter(which).map { it.id }
            if (ids.isNotEmpty()) manager.remove(*ids.toLongArray())
        } catch (_: Exception) {
            // They stay for the next time.
        }
    }

    private fun query(query: DownloadManager.Query): List<ApkDownload> =
        try {
            manager
                .query(query)
                ?.use { cursor ->
                    generateSequence { if (cursor.moveToNext()) cursor.download() else null }.toList()
                }.orEmpty()
        } catch (e: RuntimeException) {
            throw IOException(e)
        }

    private fun Cursor.download() =
        ApkDownload(
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_ID)),
            getString(getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)).orEmpty(),
            getInt(getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
            getInt(getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
            getString(getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))?.toUri()?.toFile(),
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 },
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)),
        )
}

internal const val APK_TYPE = "application/vnd.android.package-archive"
