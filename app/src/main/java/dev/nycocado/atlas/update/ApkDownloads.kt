package dev.nycocado.atlas.update

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.os.Environment
import androidx.core.net.toFile
import androidx.core.net.toUri
import java.io.File

internal class ApkDownload(
    val id: Long,
    val name: String,
    private val status: Int,
    val file: File?,
    val downloaded: Long,
    // Null until the server says it.
    val total: Long?,
) {
    val succeeded get() = status == DownloadManager.STATUS_SUCCESSFUL
    val ended get() = succeeded || status == DownloadManager.STATUS_FAILED
    val pending get() = status == DownloadManager.STATUS_PENDING

    // By Download Manager itself, always for the network: it is gone, or didn't answer and will be tried again.
    val paused get() = status == DownloadManager.STATUS_PAUSED
}

// Download Manager, which goes on with a download after the app is closed. It holds only the update's: at most one.
// Where the player or a company disabled it, its provider isn't there: a query gives null, and the rest throws
// IllegalArgumentException.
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
        return try {
            manager.enqueue(request)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // Null when the download is gone, as when the player cancels it from its notification.
    fun find(id: Long): ApkDownload? = query(DownloadManager.Query().setFilterById(id)).firstOrNull()

    fun finished(version: String): File? =
        query(DownloadManager.Query()).firstOrNull { it.succeeded && it.name == apkName(version) }?.file

    // Takes the downloads out of Download Manager, running or not, with their notifications and files.
    fun clear(which: (name: String) -> Boolean = { true }) {
        val ids = query(DownloadManager.Query()).filter { which(it.name) }.map { it.id }
        try {
            if (ids.isNotEmpty()) manager.remove(*ids.toLongArray())
        } catch (_: IllegalArgumentException) {
            // Disabled: only the files are left to delete.
        }
        files().filter { which(it.name) }.forEach(File::delete)
    }

    private fun query(query: DownloadManager.Query): List<ApkDownload> =
        manager
            .query(query)
            ?.use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor.download() else null }.toList()
            }.orEmpty()

    private fun Cursor.download() =
        ApkDownload(
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_ID)),
            getString(getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)).orEmpty(),
            getInt(getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
            getString(getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))?.toUri()?.toFile(),
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
            getLong(getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 },
        )
}

internal const val APK_TYPE = "application/vnd.android.package-archive"
