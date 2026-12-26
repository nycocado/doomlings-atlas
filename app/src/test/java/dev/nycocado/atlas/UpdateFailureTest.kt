package dev.nycocado.atlas

import android.app.Application
import android.app.DownloadManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Environment
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowDownloadManager
import org.robolectric.shadows.ShadowToast
import java.io.File

private const val RELEASE_PAGE = "https://github.com/nycocado/doomlings-atlas/releases/tag/v1.2.0"

// The SHA-256 of "abc", from FIPS 180-2's worked example.
private const val ABC_SHA256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

// Phones that lack a part of Android the update needs. As on a real one, opening a screen no app has throws.
@HiltAndroidTest
class UpdateFailureTest : AtlasBehaviorTest() {
    private val app get() = shadowOf(context as Application)

    @Before
    fun aNewerRelease() {
        FakeLatestRelease.reset()
        FakeLatestRelease.body = releaseJson("1.2.0", sha256 = ABC_SHA256)
    }

    @After
    fun clear() = FakeLatestRelease.reset()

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
    fun withNoScreenForTheUnknownAppsSettingTheReleasePageOpens() {
        launchWithBanner()
        installBrowser()

        text(R.string.update_install).performClick()
        finishDownload()

        compose.waitUntil(5_000) {
            compose.waitForIdle()
            app.peekNextStartedActivity() != null
        }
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
        compose.waitForIdle()

        val headers = shadowOf(downloads.getRequest(downloadId)).requestHeaders
        assertEquals(listOf("User-Agent" to "DoomlingsAtlas"), headers.map { it.first to it.second })
    }

    private val downloads get() = shadowOf(context.getSystemService(DownloadManager::class.java))

    // The shadow numbers its downloads from 0.
    private val downloadId = 0L

    private fun launchWithBanner() {
        launchPastNotice()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(string(R.string.update_install)).fetchSemanticsNodes().isNotEmpty()
        }
        app.clearNextStartedActivities()
        app.checkActivities(true)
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

    // Download Manager's part: the file in its place, its status, and the broadcast.
    private fun finishDownload() {
        compose.waitForIdle()
        File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "doomlings-atlas-v1.2.0.apk",
        ).writeText("abc")
        shadowOf(downloads.getRequest(downloadId)).setStatus(DownloadManager.STATUS_SUCCESSFUL)
        context.sendBroadcast(
            Intent(DownloadManager.ACTION_DOWNLOAD_COMPLETE).putExtra(DownloadManager.EXTRA_DOWNLOAD_ID, downloadId),
        )
    }

    private fun assertReleasePageOpened() {
        compose.waitForIdle()
        val opened = app.nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened?.action)
        assertEquals(RELEASE_PAGE, opened?.dataString)
    }

    private fun assertNoWebLinksMessage() {
        compose.waitForIdle()
        assertEquals(string(R.string.no_web_links), ShadowToast.getTextOfLatestToast())
        assertNull(app.nextStartedActivity)
    }
}

// What enqueue does when the player or a company disabled Download Manager: its provider isn't there.
@Implements(DownloadManager::class)
class DisabledDownloadManager : ShadowDownloadManager() {
    @Implementation
    override fun enqueue(request: DownloadManager.Request): Long =
        throw IllegalArgumentException("Unknown URL content://downloads/my_downloads")
}
