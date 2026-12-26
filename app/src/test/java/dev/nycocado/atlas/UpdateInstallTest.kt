package dev.nycocado.atlas

import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

// The update from the tap on its button to what opens the installer.
@HiltAndroidTest
class UpdateInstallTest : UpdateBehaviorTest() {
    @Inject
    lateinit var updater: Updater

    @Test
    fun aDownloadThatMatchesTheReleaseIsReadyToInstall() {
        launchWithBanner()

        tapInstall()
        finishDownload(0)

        // The app may not install others yet, so the setting that lets it comes before the installer.
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, awaitStartedActivity().action)
    }

    @Test
    fun aDamagedDownloadIsDeletedAndTheButtonDownloadsAgain() {
        launchWithBanner()

        tapInstall()
        val file = finishDownload(0, content = "abd")

        awaitText(string(R.string.update_corrupt))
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
        awaitText(string(R.string.update_failed))
        tapInstall()

        awaitDownload(1)
        assertNull(app.nextStartedActivity)
    }

    @Test
    fun aSecondTapWhileDownloadingStartsNothing() {
        launchWithBanner()

        tapInstall()
        awaitDownload(0)
        awaitText(string(R.string.update_downloading))
        text(R.string.update_downloading).performClick()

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
    fun anUnfinishedDownloadIsFollowedFromTheStartOfTheApp() {
        allowInstalls()
        leftDownload("1.2.0", DownloadManager.STATUS_RUNNING)
        launchWithSticker()

        awaitText(string(R.string.update_downloading))
        text(R.string.update_downloading).performClick()
        assertNoDownload(1)
        finishDownload(0)

        assertInstallerOpened()
    }

    @Test
    fun anUnfinishedDownloadOfAnotherVersionIsRemoved() {
        installedPackage.versionName = "1.0.0"
        val left = leftDownload("1.1.0", DownloadManager.STATUS_RUNNING)
        launchWithBanner()

        compose.waitUntil(5_000) { download(0) == null }
        assertFalse(left.exists())
        tapInstall()

        awaitDownload(1)
    }

    @Test
    fun aFirstTapGoesToTheDownloadWithNothingToCheck() {
        updater.unseen = Duration.INFINITE
        launchWithBanner()
        val states = CopyOnWriteArrayList<UpdateState>()
        val watching = CoroutineScope(Dispatchers.Unconfined).launch { updater.state.collect { states += it } }

        tapInstall()
        awaitDownload(0)
        awaitText(string(R.string.update_downloading))
        watching.cancel()

        assertFalse("$states", UpdateState.Checking in states)
    }

    // The button takes taps until there is something to show.
    @Test
    fun twoQuickTapsStartOneDownload() {
        updater.unseen = Duration.INFINITE
        launchWithBanner()
        ExplainingDownloadManager.held = CountDownLatch(1)

        repeat(2) { tapInstall() }
        ExplainingDownloadManager.held!!.countDown()

        awaitDownload(0)
        assertNoDownload(1)
    }

    // One that Android left stuck would keep the button from ever working again.
    @Test
    fun anUnfinishedDownloadWithNoChangeForADayIsRemovedAtTheStart() {
        ExplainingDownloadManager.unchangedFor = 25.hours
        leftDownload("1.2.0", DownloadManager.STATUS_RUNNING)
        launchWithBanner()

        compose.waitUntil(5_000) { download(0) == null }
        tapInstall()

        awaitDownload(1)
    }

    @Test
    fun anUnfinishedDownloadThatChangedWithinTheDayIsFollowed() {
        ExplainingDownloadManager.unchangedFor = 23.hours
        leftDownload("1.2.0", DownloadManager.STATUS_RUNNING)
        launchWithSticker()

        awaitText(string(R.string.update_downloading))
    }

    @Test
    fun aKeptApkOfAnotherVersionIsDeletedOnceTheUpdateIsKnown() {
        installedPackage.versionName = "1.0.0"
        val other = keep("abc", "1.1.0")
        val offered = keep("abc", "1.2.0")
        launchWithBanner()

        compose.waitUntil(5_000) { !other.exists() }
        assertTrue(offered.exists())
    }

    // Download Manager may still be closing a removed download's file, and deletes it once it does.
    @Test
    fun eachDownloadHasAFileOfItsOwn() {
        launchWithBanner()
        tapInstall()
        val first = awaitDownload(0).destination
        failDownload(0)
        awaitText(string(R.string.update_failed))

        tapInstall()

        assertNotEquals(first, awaitDownload(1).destination)
        assertNull(download(0))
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
        awaitText(string(R.string.update_install))
        tapInstall()

        awaitDownload(1)
        assertNull(app.nextStartedActivity)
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

    // As when its minimum Android is newer than the phone's.
    @Test
    fun anApkThatAndroidCannotReadIsKeptAndSaidNotToRunHere() {
        allowInstalls()
        describeNoApk()
        launchWithBanner()

        tapInstall()
        finishDownload(0)
        awaitText("This version doesn't run on this phone.")
        tapInstall()

        assertNoDownload(1)
        awaitText("This version doesn't run on this phone.")
        assertNull(app.nextStartedActivity)
    }

    @Test
    fun withNoRoomForTheCopyTheDownloadStaysForTheNextTry() {
        allowInstalls()
        launchWithBanner()
        roomOnThePhone(blocks = 0)

        tapInstall()
        val file = finishDownload(0)
        awaitText("There's no room for the update on this phone.")
        assertTrue(file.exists())
        assertNull(app.nextStartedActivity)
        roomOnThePhone(blocks = 100_000)
        tapInstall()

        assertInstallerOpened()
        assertNoDownload(1)
    }

    @Test
    fun aDownloadThatDoesNotFitSaysSoToo() {
        launchWithBanner()

        tapInstall()
        failDownload(0, DownloadManager.ERROR_INSUFFICIENT_SPACE)

        awaitText("There's no room for the update on this phone.")
    }

    // Download Manager gives other reasons too on a phone with no room at all.
    @Test
    fun aDownloadThatFailsOnAFullPhoneSaysSoToo() {
        launchWithBanner()
        roomOnThePhone(blocks = 0)

        tapInstall()
        failDownload(0, DownloadManager.ERROR_FILE_ERROR)

        awaitText("There's no room for the update on this phone.")
    }

    @Test
    fun aDownloadThatFailsWithLessRoomThanTheUpdateNeedsSaysSoToo() {
        assertFailureSays("There's no room for the update on this phone.", freeBlocks = 11_000)
    }

    @Test
    fun aDownloadThatFailsWithRoomForTheUpdateJustFailed() {
        assertFailureSays("The download failed. Try again.", freeBlocks = 12_000)
    }

    private fun assertFailureSays(
        message: String,
        freeBlocks: Int,
    ) {
        // 11,500 blocks of 4 KB.
        FakeLatestRelease.body = releaseJson("1.2.0", sha256 = ABC_SHA256, size = 11_500L * 4_096)
        launchWithBanner()
        roomOnThePhone(freeBlocks)

        tapInstall()
        failDownload(0)

        awaitText(message)
    }

    private fun assertNotHandedOver() {
        allowInstalls()
        launchWithBanner()

        tapInstall()
        finishDownload(0)

        awaitText(string(R.string.update_corrupt))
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
}
