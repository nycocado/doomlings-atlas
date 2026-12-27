package dev.nycocado.atlas

import android.app.DownloadManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowToast

private const val RELEASE_PAGE = "https://github.com/nycocado/doomlings-atlas/releases/tag/v1.2.0"

// Phones that lack a part of Android the update needs. As on a real one, opening a screen no app has throws.
@HiltAndroidTest
class UpdateFailureTest : UpdateBehaviorTest() {
    @Before
    fun onlyWhatThePhoneHasOpens() = app.checkActivities(true)

    @Test
    @Config(shadows = [DisabledDownloadManager::class])
    fun withDownloadManagerDisabledTheButtonOpensTheReleasePage() {
        launchWithBanner()
        installBrowser()

        text(R.string.update_install).performClick()

        assertReleasePageOpened()
        // The button still answers.
        text(R.string.update_install).performClick()
        assertReleasePageOpened()
    }

    @Test
    @Config(shadows = [DisabledDownloadManager::class])
    fun withDownloadManagerDisabledAndNoBrowserAMessageSaysSo() {
        launchWithBanner()

        text(R.string.update_install).performClick()

        assertNoWebLinksMessage()
    }

    @Test
    @Config(shadows = [RefusingDownloadManager::class])
    fun aDownloadThatAndroidDoesNotAcceptIsAFailure() = assertTapFails()

    @Test
    @Config(shadows = [BrokenDownloadManager::class])
    fun aDownloadThatAnOlderAndroidDoesNotAcceptIsAFailure() = assertTapFails()

    // With not a byte free, Download Manager can't even write the download down.
    @Test
    @Config(shadows = [BrokenDownloadManager::class])
    fun aDownloadNotAcceptedForLackOfRoomSaysSo() {
        roomOnThePhone(blocks = 0)

        assertTapFails(R.string.update_no_room)
    }

    private fun assertTapFails(message: Int = R.string.update_failed) {
        launchWithBanner()

        tapInstall()

        awaitText(string(message))
        compose.onNode(installButton).assertIsEnabled()
        assertNull(app.nextStartedActivity)
    }

    @Test
    fun withDownloadManagersDatabaseBrokenTheAppOpensAndTheTapFails() {
        ExplainingDownloadManager.broken = true
        leftDownload("0.0.0", DownloadManager.STATUS_RUNNING)

        assertTapFails()
    }

    @Test
    fun aDatabaseThatBreaksDuringTheDownloadIsAFailureAndTheNextTapFollowsIt() {
        launchWithBanner()
        tapInstall()
        awaitDownload(0).status = DownloadManager.STATUS_RUNNING
        awaitText(string(R.string.update_downloading))

        ExplainingDownloadManager.broken = true
        awaitText(string(R.string.update_failed))
        ExplainingDownloadManager.broken = false
        tapInstall()

        awaitText(string(R.string.update_downloading))
        assertNoDownload(1)
    }

    @Test
    fun withNoScreenForTheUnknownAppsSettingTheReleasePageOpens() {
        launchWithBanner()
        installBrowser()

        text(R.string.update_install).performClick()
        finishDownload(0)

        assertReleasePageOpened()
    }

    @Test
    fun withNothingToOpenWebLinksWhatsNewSaysSo() {
        launchWithBanner()

        text(R.string.release_notes).performClick()

        assertNoWebLinksMessage()
    }

    @Test
    fun theDownloadNamesTheAppAlone() {
        launchWithBanner()

        text(R.string.update_install).performClick()

        val headers = awaitDownload(0).requestHeaders
        assertEquals(listOf("User-Agent" to "DoomlingsAtlas"), headers.map { it.first to it.second })
    }

    private fun installBrowser() {
        val browser = ComponentName("com.example.browser", "com.example.browser.Main")
        shadowOf(context.packageManager).run {
            addActivityIfNotPresent(browser)
            addIntentFilterForActivity(
                browser,
                IntentFilter(Intent.ACTION_VIEW).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addDataScheme("https")
                },
            )
        }
    }

    private fun assertReleasePageOpened() {
        val opened = awaitStartedActivity()
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals(RELEASE_PAGE, opened.dataString)
    }

    private fun assertNoWebLinksMessage() {
        compose.waitUntil(5_000) {
            compose.waitForIdle()
            ShadowToast.getTextOfLatestToast() == string(R.string.no_web_links)
        }
        assertNull(app.nextStartedActivity)
    }
}

// What enqueue does when the player or a company disabled Download Manager: its provider isn't there.
@Implements(DownloadManager::class)
class DisabledDownloadManager : ExplainingDownloadManager() {
    @Implementation
    override fun enqueue(request: DownloadManager.Request): Long =
        throw IllegalArgumentException("Unknown URL content://downloads/my_downloads")
}

// What enqueue does when Download Manager's provider doesn't take the download, now and before.
@Implements(DownloadManager::class)
class RefusingDownloadManager : ExplainingDownloadManager() {
    @Implementation
    override fun enqueue(request: DownloadManager.Request): Long = -1
}

@Implements(DownloadManager::class)
class BrokenDownloadManager : ExplainingDownloadManager() {
    @Implementation
    override fun enqueue(request: DownloadManager.Request): Long = throw NullPointerException()
}
