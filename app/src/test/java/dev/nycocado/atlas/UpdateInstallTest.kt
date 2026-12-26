package dev.nycocado.atlas

import android.provider.Settings
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.shadows.ShadowToast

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

    // The app learns of the end a moment later, and until then the button takes no taps.
    private fun tapUntilDownload(id: Long) =
        compose.waitUntil("download $id", 5_000) {
            tapInstall()
            download(id) != null
        }
}
