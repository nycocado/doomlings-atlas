package dev.nycocado.atlas

import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.os.Environment
import android.provider.Settings
import androidx.core.net.toUri
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import java.io.File

// The update from the tap on its button to what opens the installer.
@HiltAndroidTest
class UpdateInstallTest : UpdateBehaviorTest() {
    @Test
    fun aDownloadThatMatchesTheReleaseIsReadyToInstall() {
        launchWithBanner()

        tapInstall()
        finishDownload(0)

        // The app may not install others yet, so the setting that lets it comes before the installer.
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, awaitStartedActivity().action)
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    fun aDamagedDownloadIsDeletedAndTheButtonDownloadsAgain() {
        launchWithBanner()

        tapInstall()
        val file = finishDownload(0, content = "abd")

        compose.waitUntil(5_000) {
            compose.waitForIdle()
            ShadowToast.getTextOfLatestToast() == string(R.string.update_corrupt)
        }
        assertFalse(file.exists())
        assertNull(app.nextStartedActivity)
        tapInstall()
        awaitDownload(1)
    }

    @Test
    fun aFailedDownloadFreesTheButton() {
        launchWithBanner()

        tapInstall()
        failDownload(0)

        tapUntilDownload(1)
        assertNull(app.nextStartedActivity)
    }

    @Test
    fun aSecondTapWhileDownloadingStartsNothing() {
        launchWithBanner()

        tapInstall()
        awaitDownload(0)
        tapInstall()

        assertNoDownload(1)
    }

    @Test
    fun anIntactApkOpensTheInstallerWithNoDownload() {
        allowInstalls()
        keep("abc")
        launchWithBanner()

        tapInstall()

        assertInstallerOpened()
        assertNoDownload(0)
    }

    @Test
    fun afterTheInstallerIsCancelledATapOpensItAgainWithNoDownload() {
        allowInstalls()
        launchWithBanner()
        tapInstall()
        val file = finishDownload(0)
        assertInstallerOpened()
        assertFalse(file.exists())

        tapInstall()

        assertInstallerOpened()
        assertNoDownload(1)
    }

    @Test
    fun aKeptApkThatNoLongerMatchesTheReleaseIsDownloadedAgain() {
        allowInstalls()
        keep("abd")
        launchWithBanner()

        tapInstall()

        awaitDownload(0)
        assertFalse(keptApk.exists())
        assertNull(app.nextStartedActivity)
    }

    @Test
    fun allowingInstallsInTheSettingOpensTheInstallerOnTheWayBack() {
        val scenario = launchWithBanner()
        tapInstall()
        finishDownload(0)
        val setting = awaitStartedActivity()

        allowInstalls()
        scenario.onActivity { shadowOf(it).receiveResult(setting, Activity.RESULT_CANCELED, null) }

        assertInstallerOpened()
        assertNoDownload(1)
    }

    @Test
    fun theApkIsCheckedAgainOnTheWayBackFromTheSetting() {
        val scenario = launchWithBanner()
        tapInstall()
        finishDownload(0)
        val setting = awaitStartedActivity()

        allowInstalls()
        keptApk.writeText("abd")
        scenario.onActivity { shadowOf(it).receiveResult(setting, Activity.RESULT_CANCELED, null) }

        awaitDownload(1)
        assertNull(app.nextStartedActivity)
    }

    @Test
    fun leavingTheSettingWithoutAllowingInstallsKeepsTheApk() {
        val scenario = launchWithBanner()
        tapInstall()
        finishDownload(0)
        val setting = awaitStartedActivity()

        scenario.onActivity { shadowOf(it).receiveResult(setting, Activity.RESULT_CANCELED, null) }
        compose.waitForIdle()
        assertNull(app.nextStartedActivity)
        tapInstall()

        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, awaitStartedActivity().action)
        assertNoDownload(1)
    }

    @Test
    fun anUnfinishedDownloadIsRemovedBeforeAnotherStarts() {
        val left = leftDownload("1.2.0", DownloadManager.STATUS_RUNNING)
        launchWithBanner()

        tapInstall()

        val started = awaitDownload(1)
        assertNull(download(0))
        // Download Manager may still be closing the first one's file, and deletes it once it does.
        assertNotEquals(left.path, started.destination.path)
    }

    @Test
    fun aDownloadThatFinishedWithTheAppClosedIsUsed() {
        allowInstalls()
        leftDownload("1.2.0", DownloadManager.STATUS_SUCCESSFUL)
        launchWithBanner()

        tapInstall()

        assertInstallerOpened()
        assertNoDownload(1)
    }

    @Test
    fun aDownloadGoneAfterItsEndWasAnnouncedFreesTheButton() {
        launchWithBanner()
        tapInstall()
        awaitDownload(0).status = DownloadManager.STATUS_RUNNING

        // As Android does when the player cancels it from its notification.
        announceEnd(0)
        compose.waitForIdle()
        downloadManager.remove(0)

        tapUntilDownload(1)
        assertNull(app.nextStartedActivity)
        assertNull(ShadowToast.getLatestToast())
    }

    @Test
    fun atTheNextStartOnlyAnApkNewerThanTheAppStays() {
        installedPackage.versionName = "1.1.0"
        val kept = listOf("1.0.0", "1.1.0", "1.2.0").associateWith { keep("abc", it) }
        val left = listOf("1.1.0", "1.2.0").associateWith { leftDownload(it, DownloadManager.STATUS_SUCCESSFUL) }

        launchWithBanner()

        compose.waitUntil(5_000) { !kept.getValue("1.1.0").exists() && !left.getValue("1.1.0").exists() }
        assertFalse(kept.getValue("1.0.0").exists())
        assertNull(download(0))
        assertTrue(kept.getValue("1.2.0").exists())
        assertTrue(left.getValue("1.2.0").exists())
    }

    @Test
    fun anApkOfAnotherAppDoesNotReachTheInstaller() {
        describeApk("com.example.other", OUR_SIGNATURE)

        assertNotHandedOver()
    }

    @Test
    fun anApkSignedByAnotherKeyDoesNotReachTheInstaller() {
        describeApk(context.packageName, OTHER_SIGNATURE)

        assertNotHandedOver()
    }

    private fun assertNotHandedOver() {
        allowInstalls()
        launchWithBanner()

        tapInstall()
        finishDownload(0)

        compose.waitUntil(5_000) {
            compose.waitForIdle()
            ShadowToast.getTextOfLatestToast() == string(R.string.update_corrupt)
        }
        assertFalse(keptApk.exists())
        assertNull(app.nextStartedActivity)
    }

    private fun assertInstallerOpened() {
        val opened = awaitStartedActivity()
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("application/vnd.android.package-archive", opened.type)
        assertEquals("${context.packageName}.updates", opened.data?.authority)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, opened.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals("abc", context.contentResolver.openInputStream(opened.data!!)!!.use { it.reader().readText() })
    }

    private fun keep(
        content: String,
        version: String = "1.2.0",
    ) = keptApk.resolveSibling("doomlings-atlas-v$version.apk").apply {
        parentFile!!.mkdirs()
        writeText(content)
    }

    // A download an earlier run of the app started.
    private fun leftDownload(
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

    // The app learns of the end a moment later, and until then the button takes no taps.
    private fun tapUntilDownload(id: Long) =
        compose.waitUntil("download $id", 5_000) {
            tapInstall()
            download(id) != null
        }
}
