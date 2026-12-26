package dev.nycocado.atlas.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DownloadState {
    data object Idle : DownloadState

    data object Downloading : DownloadState

    // Checked against the Release's digest, waiting for the activity to hand it to the system installer.
    data class Ready(
        val apk: File,
    ) : DownloadState

    // Ready, while the player is in the system setting that lets the app install unknown apps.
    data class AwaitingPermission(
        val apk: File,
    ) : DownloadState

    // The file didn't match the digest and was deleted.
    data object Corrupt : DownloadState

    // The phone can't download the update, as when Download Manager is disabled.
    data object CantStart : DownloadState
}

// One per process, so a download started on one screen finishes on any other. Progress shows in the system
// notification. A download the process doesn't live to see is dropped: the next cold start checks again (#110).
@Singleton
class UpdateDownload
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val mutableState = MutableStateFlow<DownloadState>(DownloadState.Idle)
        val state: StateFlow<DownloadState> = mutableState.asStateFlow()

        private val downloads = context.getSystemService(DownloadManager::class.java)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun start(update: AppUpdate) {
            if (mutableState.value != DownloadState.Idle) return
            val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (folder == null) {
                mutableState.value = DownloadState.CantStart
                return
            }
            // The folder only ever holds the update being downloaded: earlier APKs go, installed or not, and
            // DownloadManager would rename rather than overwrite a file of the same name.
            folder.listFiles()?.forEach(File::delete)
            val apk = File(folder, "doomlings-atlas-v${update.version}.apk")
            val request =
                DownloadManager
                    .Request(update.apkUrl.toUri())
                    .addRequestHeader("User-Agent", USER_AGENT)
                    .setTitle(apk.name)
                    .setMimeType(APK_TYPE)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationUri(apk.toUri())
            val id =
                try {
                    downloads.enqueue(request)
                } catch (_: IllegalArgumentException) {
                    // Download Manager is disabled, by the player or by a company: its provider isn't there.
                    mutableState.value = DownloadState.CantStart
                    return
                }
            mutableState.value = DownloadState.Downloading
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        receiverContext: Context,
                        intent: Intent,
                    ) {
                        if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                        val status = status(id)
                        if (status in IN_PROGRESS) return
                        context.unregisterReceiver(this)
                        scope.launch { mutableState.value = finished(status, apk, update.sha256) }
                    }
                }
            // Exported: the broadcast comes from the download provider, another app. Anyone could send it, but it
            // only says which download to look at: whether it ended, and how, comes from DownloadManager itself.
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_EXPORTED,
            )
        }

        // Null when the download is gone, as when the player cancels it from its notification.
        private fun status(id: Long): Int? =
            downloads.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                } else {
                    null
                }
            }

        // A failed download says so in its notification, so the state just goes back to Idle.
        private fun finished(
            status: Int?,
            apk: File,
            sha256: String,
        ): DownloadState =
            when {
                status != DownloadManager.STATUS_SUCCESSFUL || !apk.isFile -> DownloadState.Idle.also { apk.delete() }
                keepIfIntact(apk, sha256) -> DownloadState.Ready(apk)
                else -> DownloadState.Corrupt
            }

        fun awaitPermission(apk: File) {
            mutableState.value = DownloadState.AwaitingPermission(apk)
        }

        // The installer opened, the player declined the permission, the corrupt download was reported, or the Release page
        // opened instead.
        fun reset() {
            mutableState.value = DownloadState.Idle
        }
    }

private val IN_PROGRESS =
    setOf(DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED)

internal const val APK_TYPE = "application/vnd.android.package-archive"
