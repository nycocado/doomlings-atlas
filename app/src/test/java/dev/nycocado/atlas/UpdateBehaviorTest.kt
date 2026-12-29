package dev.nycocado.atlas

import android.app.Application
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.database.Cursor
import android.database.CursorWrapper
import android.database.sqlite.SQLiteFullException
import android.os.Environment
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowDownloadManager
import org.robolectric.shadows.ShadowStatFs
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.util.concurrent.CountDownLatch
import kotlin.time.Duration

// The SHA-256 of "abc", from FIPS 180-2's worked example.
internal const val ABC_SHA256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

internal val OUR_SIGNATURE = Signature("0a")
internal val OTHER_SIGNATURE = Signature("0b")

// The update from its button on, against a Release whose APK is the text "abc". Robolectric stands in for Download Manager.
@Config(shadows = [ExplainingDownloadManager::class])
abstract class UpdateBehaviorTest : AtlasBehaviorTest() {
    protected val app get() = shadowOf(context as Application)

    // Where the APK is kept once its download ends.
    protected val keptApk get() = File(context.cacheDir, "updates/doomlings-atlas-v1.2.0.apk")

    protected val downloadManager: DownloadManager get() = context.getSystemService(DownloadManager::class.java)
    private val downloads get() = shadowOf(downloadManager)

    @Before
    fun aNewerRelease() {
        FakeLatestRelease.reset()
        FakeLatestRelease.body = releaseJson("1.2.0", sha256 = ABC_SHA256)
        @Suppress("DEPRECATION")
        installedPackage.signatures = arrayOf(OUR_SIGNATURE)
        describeApk(context.packageName, OUR_SIGNATURE)
        // Both are static, so they outlive a test: the permission, and FileProvider's folders, which change with each.
        allowInstalls(false)
        ReflectionHelpers.getStaticField<HashMap<*, *>>(FileProvider::class.java, "sCache").clear()
        roomOnThePhone(blocks = 100_000)
    }

    @After
    fun clearRelease() {
        FakeLatestRelease.reset()
        ExplainingDownloadManager.restore()
    }

    // Free blocks of 4 KB where the app keeps its files.
    protected fun roomOnThePhone(blocks: Int) = ShadowStatFs.registerStats(context.cacheDir, 100_000, blocks, blocks)

    protected val installedPackage: PackageInfo
        get() = shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName)

    // What Android would read from the kept APK, which is only text here.
    protected fun describeApk(
        packageName: String,
        signature: Signature,
    ) = shadowOf(context.packageManager).setPackageArchiveInfo(
        keptApk.path,
        PackageInfo().apply {
            this.packageName = packageName
            @Suppress("DEPRECATION")
            signatures = arrayOf(signature)
        },
    )

    protected fun describeNoApk() = shadowOf(context.packageManager).setPackageArchiveInfo(keptApk.path, null)

    protected fun allowInstalls(allowed: Boolean = true) =
        shadowOf(context.packageManager).setCanRequestPackageInstalls(allowed)

    protected fun launchWithBanner() =
        launchWithSticker().also {
            compose.waitUntil(5_000) {
                compose.onAllNodes(installButton).fetchSemanticsNodes().isNotEmpty()
            }
        }

    // Whatever its button says.
    protected fun launchWithSticker() =
        launchPastNotice().also {
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText(string(R.string.release_notes)).fetchSemanticsNodes().isNotEmpty()
            }
            app.clearNextStartedActivities()
        }

    // With the size of the update after it, when the Release says it.
    protected val installButton: SemanticsMatcher
        get() = hasText(string(R.string.update_install), substring = true) and hasClickAction()

    protected fun tapInstall() {
        compose.onNode(installButton).performClick()
        compose.waitForIdle()
    }

    // The shadow numbers the downloads from 0, in the order they start.
    protected fun download(id: Long): ShadowDownloadManager.ShadowRequest? = downloads.getRequest(id)?.let(::shadowOf)

    protected fun awaitDownload(id: Long): ShadowDownloadManager.ShadowRequest {
        compose.waitUntil("download $id", 5_000) { download(id) != null }
        return download(id)!!
    }

    // Long enough for a download that a tap would start.
    protected fun assertNoDownload(id: Long) {
        Thread.sleep(1_000)
        compose.waitForIdle()
        assertTrue("Download $id started", download(id) == null)
    }

    // Download Manager's part: the file in its place, its status, and the broadcast.
    protected fun finishDownload(
        id: Long,
        content: String = "abc",
    ): File {
        val request = awaitDownload(id)
        val file = File(request.destination.path!!).apply { writeText(content) }
        request.status = DownloadManager.STATUS_SUCCESSFUL
        announceEnd(id)
        return file
    }

    protected fun failDownload(
        id: Long,
        reason: Int = 0,
    ) {
        ExplainingDownloadManager.reason = reason
        awaitDownload(id).status = DownloadManager.STATUS_FAILED
        announceEnd(id)
    }

    protected fun announceEnd(id: Long) =
        context.sendBroadcast(
            Intent(DownloadManager.ACTION_DOWNLOAD_COMPLETE).putExtra(DownloadManager.EXTRA_DOWNLOAD_ID, id),
        )

    // A download an earlier run of the app started.
    protected fun leftDownload(
        version: String,
        status: Int,
    ): File {
        val name = "doomlings-atlas-v$version.apk"
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name).apply { writeText("abc") }
        val request =
            DownloadManager
                .Request("https://example.com/$name".toUri())
                .setTitle(name)
                .setDestinationUri(file.toUri())
        download(downloadManager.enqueue(request))!!.status = status
        return file
    }

    protected open fun awaitText(text: String) {
        compose.waitUntil("\"$text\"", 6_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    protected fun awaitStartedActivity(): Intent {
        compose.waitUntil("another app's screen", 5_000) {
            compose.waitForIdle()
            app.peekNextStartedActivity() != null
        }
        return app.nextStartedActivity
    }
}

// Robolectric's Download Manager with what it lacks: why a download is paused or failed, when it last changed, and a slow or
// broken answer.
@Implements(DownloadManager::class)
open class ExplainingDownloadManager : ShadowDownloadManager() {
    @Implementation
    override fun query(query: DownloadManager.Query): Cursor {
        held?.await()
        if (broken) throw SQLiteFullException()
        return Explained(super.query(query))
    }

    @Implementation
    override fun remove(vararg ids: Long): Int {
        removalHeld?.await()
        if (broken) throw SQLiteFullException()
        return super.remove(*ids)
    }

    private class Explained(
        cursor: Cursor,
    ) : CursorWrapper(cursor) {
        override fun getColumnIndexOrThrow(columnName: String) =
            if (columnName == DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP) {
                LAST_CHANGE
            } else {
                super.getColumnIndexOrThrow(columnName)
            }

        override fun getInt(columnIndex: Int) =
            if (columnIndex ==
                getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
            ) {
                reason
            } else {
                super.getInt(columnIndex)
            }

        override fun getLong(columnIndex: Int) =
            if (columnIndex == LAST_CHANGE) {
                System.currentTimeMillis() - unchangedFor.inWholeMilliseconds
            } else {
                super.getLong(columnIndex)
            }
    }

    companion object {
        private const val LAST_CHANGE = 1_000

        @Volatile
        var reason = 0

        @Volatile
        var unchangedFor = Duration.ZERO

        // While set, Download Manager takes its time to answer, or to remove a download.
        @Volatile
        var held: CountDownLatch? = null

        @Volatile
        var removalHeld: CountDownLatch? = null

        // As on a phone so full that its database can't work.
        @Volatile
        var broken = false

        fun restore() {
            reason = 0
            unchangedFor = Duration.ZERO
            broken = false
            listOfNotNull(held, removalHeld).forEach(CountDownLatch::countDown)
            held = null
            removalHeld = null
        }
    }
}
