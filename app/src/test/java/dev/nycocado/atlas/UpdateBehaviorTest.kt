package dev.nycocado.atlas

import android.app.Application
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.Signature
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDownloadManager
import org.robolectric.util.ReflectionHelpers
import java.io.File

// The SHA-256 of "abc", from FIPS 180-2's worked example.
internal const val ABC_SHA256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

internal val OUR_SIGNATURE = Signature("0a")
internal val OTHER_SIGNATURE = Signature("0b")

// The update from its button on, against a Release whose APK is the text "abc". Robolectric stands in for Download Manager.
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
        installedPackage.signatures = arrayOf(OUR_SIGNATURE)
        describeApk(context.packageName, OUR_SIGNATURE)
        // Both are static, so they outlive a test: the permission, and FileProvider's folders, which change with each.
        allowInstalls(false)
        ReflectionHelpers.getStaticField<HashMap<*, *>>(FileProvider::class.java, "sCache").clear()
    }

    @After
    fun clearRelease() = FakeLatestRelease.reset()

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
            signatures = arrayOf(signature)
        },
    )

    protected fun allowInstalls(allowed: Boolean = true) =
        shadowOf(context.packageManager).setCanRequestPackageInstalls(allowed)

    protected fun launchWithBanner() =
        launchPastNotice().also {
            compose.waitUntil(5_000) {
                compose.onAllNodes(installButton).fetchSemanticsNodes().isNotEmpty()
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

    protected fun failDownload(id: Long) {
        awaitDownload(id).status = DownloadManager.STATUS_FAILED
        announceEnd(id)
    }

    protected fun announceEnd(id: Long) =
        context.sendBroadcast(
            Intent(DownloadManager.ACTION_DOWNLOAD_COMPLETE).putExtra(DownloadManager.EXTRA_DOWNLOAD_ID, id),
        )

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
