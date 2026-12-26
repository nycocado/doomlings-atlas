package dev.nycocado.atlas

import android.app.DownloadManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config

private const val APK_SIZE = 47_213_828L

// What the update sticker says from the tap on, on the compendium and on About.
@HiltAndroidTest
class UpdateStickerTest : UpdateBehaviorTest() {
    @Before
    fun aReleaseThatSaysItsSize() {
        FakeLatestRelease.body = releaseJson("1.2.0", sha256 = ABC_SHA256, size = APK_SIZE)
    }

    @Test
    fun theButtonSaysTheSizeOfTheUpdate() {
        launchWithBanner()

        onBothScreens { said("Download and install · 47 MB").assertIsDisplayed().assertIsEnabled() }
    }

    @Test
    fun aReleaseWithNoSizeLeavesItOut() {
        FakeLatestRelease.body = releaseJson("1.2.0", sha256 = ABC_SHA256)
        launchWithBanner()

        onBothScreens { said("Download and install").assertIsDisplayed().assertIsEnabled() }
    }

    @Test
    fun whileDownloadingTheButtonSaysHowFarItIsAndTakesNoTaps() {
        launchWithBanner()

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 23_400_000)

        awaitText("Downloading… 23 of 47 MB")
        onBothScreens {
            said("Downloading… 23 of 47 MB").assertIsDisplayed().assertIsNotEnabled().performClick()
            assertAccessible()
        }
        assertNoDownload(1)
    }

    @Test
    @Config(qualifiers = "+pt")
    fun thePortugueseButtonSaysItInPortuguese() {
        launchWithBanner()

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 23_400_000)

        awaitText("Baixando… 23 de 47 MB")
    }

    @Test
    fun withNoNetworkItSaysThatItWaitsUntilTheNetworkIsBack() {
        launchWithBanner()

        tapInstall()
        progress(DownloadManager.STATUS_PAUSED, 23_400_000)

        awaitText("Waiting for the internet…")
        onBothScreens { said("Waiting for the internet…").assertIsDisplayed().assertIsNotEnabled() }
        progress(DownloadManager.STATUS_RUNNING, 30_000_000)
        awaitText("Downloading… 30 of 47 MB")
    }

    // Android doesn't start a download with no network, nor says why.
    @Test
    fun aDownloadThatDoesNotStartWaitsForTheInternetToo() {
        launchWithBanner()

        tapInstall()
        progress(DownloadManager.STATUS_PENDING, 0)

        awaitText("Waiting for the internet…")
    }

    @Test
    fun aFailureSaysSoUntilTheNextTry() {
        launchWithBanner()

        tapInstall()
        failDownload(0)

        awaitText("The download failed. Try again.")
        onBothScreens {
            said("The download failed. Try again.").assertIsDisplayed()
            said("Download and install · 47 MB").assertIsEnabled()
        }
        tapInstall()
        awaitDownload(1)
        said("The download failed. Try again.").assertDoesNotExist()
    }

    @Test
    fun aDamagedDownloadSaysSoInTheSamePlace() {
        launchWithBanner()

        tapInstall()
        finishDownload(0, content = "abd")

        awaitText(string(R.string.update_corrupt))
        onBothScreens {
            text(R.string.update_corrupt).assertIsDisplayed()
            said("Download and install · 47 MB").assertIsEnabled()
        }
    }

    @Test
    fun aCancelledDownloadLeavesTheStickerAsItWas() {
        launchWithBanner()

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 23_400_000)
        awaitText("Downloading… 23 of 47 MB")
        downloadManager.remove(0)

        awaitText("Download and install · 47 MB")
        onBothScreens {
            said("Download and install · 47 MB").assertIsEnabled()
            text(R.string.update_failed).assertDoesNotExist()
        }
    }

    // TalkBack reads out what changes in a live region: the title carries what the download is doing, and the steps of the
    // progress are left for whoever goes to the button.
    @Test
    fun talkBackHearsWhatChangesButNotEachStep() {
        launchWithBanner()
        assertNull(title().state())

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 10_000_000)
        awaitText("Downloading… 10 of 47 MB")
        assertEquals("Downloading…", title().state())
        assertEquals(LiveRegionMode.Polite, title().liveRegion())
        assertNull(said("Downloading… 10 of 47 MB").liveRegion())

        progress(DownloadManager.STATUS_RUNNING, 20_000_000)
        awaitText("Downloading… 20 of 47 MB")
        assertEquals("Downloading…", title().state())

        progress(DownloadManager.STATUS_PAUSED, 20_000_000)
        awaitText("Waiting for the internet…")
        assertEquals("Waiting for the internet…", title().state())

        failDownload(0)
        awaitText("The download failed. Try again.")
        assertEquals(LiveRegionMode.Polite, said("The download failed. Try again.").liveRegion())
        assertNull(title().state())
    }

    @Test
    fun theBannerScrollsAwayWithTheList() {
        launchWithBanner()
        said("Download and install · 47 MB").assertIsDisplayed()

        scrollListTo(cardNamed("Woody Stems"))

        compose.onNode(installButton).assertDoesNotExist()
    }

    @Test
    fun aBannerThatArrivesAfterTheListShowsAboveIt() {
        val answer = CompletableDeferred<Unit>()
        FakeLatestRelease.held = answer
        launchPastNotice()
        compose.waitForIdle()
        text(R.string.color_green).assertIsDisplayed()

        answer.complete(Unit)

        awaitText("Download and install · 47 MB")
        said("Download and install · 47 MB").assertIsDisplayed()
        text(R.string.color_green).assertIsDisplayed()
    }

    @Test
    fun aBannerThatArrivesWhileThePlayerIsDownTheListMovesNothing() {
        val answer = CompletableDeferred<Unit>()
        FakeLatestRelease.held = answer
        launchPastNotice()
        scrollListTo(cardNamed("Woody Stems"))
        val before = card("Woody Stems").fetchSemanticsNode().boundsInRoot

        answer.complete(Unit)
        compose.waitUntil(5_000) { FakeLatestRelease.asked.get() > 0 }
        Thread.sleep(500)
        compose.waitForIdle()

        assertEquals(before, card("Woody Stems").fetchSemanticsNode().boundsInRoot)
    }

    private fun onBothScreens(check: () -> Unit) {
        check()
        button(R.string.about).performClick()
        compose.waitForIdle()
        check()
        button(R.string.back).performClick()
        compose.waitForIdle()
    }

    private fun progress(
        status: Int,
        bytes: Long,
    ) = awaitDownload(0).let {
        it.totalSize = APK_SIZE
        it.bytesSoFar = bytes
        it.status = status
    }

    // The app keeps a number and its unit on one line, with spaces that don't break.
    private fun said(text: String): SemanticsNodeInteraction = compose.onNodeWithText(text.withFirmSpaces())

    private fun title() = compose.onNode(hasText(context.getString(R.string.update_available, "1.2.0")))

    private fun SemanticsNodeInteraction.state() =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun SemanticsNodeInteraction.liveRegion() =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion)

    override fun awaitText(text: String) = super.awaitText(text.withFirmSpaces())

    private fun String.withFirmSpaces() = replace(Regex("""(?<=\d) (?=of|de|MB)|(?<=of|de) (?=\d)"""), "\u00A0")
}
