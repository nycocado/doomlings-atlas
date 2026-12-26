package dev.nycocado.atlas

import android.app.DownloadManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateCheck
import dev.nycocado.atlas.update.UpdateState
import dev.nycocado.atlas.update.UpdateSticker
import dev.nycocado.atlas.update.Updater
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import javax.inject.Inject

private const val APK_SIZE = 47_213_828L

// In milliseconds. Download Manager is asked twice a second.
private const val SEVERAL_POLLS = 1_200L

// What the update sticker says from the tap on, on the compendium and on About.
@HiltAndroidTest
class UpdateStickerTest : UpdateBehaviorTest() {
    @Inject
    lateinit var updater: Updater

    @Inject
    lateinit var check: UpdateCheck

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
    fun atItsEndTheDownloadHasAsMuchAsItsSize() {
        FakeLatestRelease.body = releaseJson("1.2.0", sha256 = ABC_SHA256, size = 47_600_000)
        launchWithBanner()

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 47_600_000, total = 47_600_000)

        awaitText("Downloading… 48 of 48 MB")
    }

    // Android's own text of a size takes its digits from the process's default locale on some versions up to 13.
    @Test
    @Config(sdk = [26, 33])
    fun onAnOlderArabicPhoneTheSizesAreInEnglish() {
        phoneLanguages("ar-EG")
        launchWithBanner()
        said("Download and install · 47 MB").assertIsDisplayed()

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 23_400_000)

        awaitText("Downloading… 23 of 47 MB")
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
        ExplainingDownloadManager.reason = DownloadManager.PAUSED_WAITING_FOR_NETWORK
        progress(DownloadManager.STATUS_PAUSED, 23_400_000)

        awaitText("Waiting for the internet…")
        onBothScreens { said("Waiting for the internet…").assertIsDisplayed().assertIsNotEnabled() }
        progress(DownloadManager.STATUS_RUNNING, 30_000_000)
        awaitText("Downloading… 30 of 47 MB")
    }

    @Test
    fun aDownloadThatAndroidKeepsForWifiWaitsForTheInternetToo() {
        launchWithBanner()

        tapInstall()
        ExplainingDownloadManager.reason = DownloadManager.PAUSED_QUEUED_FOR_WIFI
        progress(DownloadManager.STATUS_PAUSED, 23_400_000)

        awaitText("Waiting for the internet…")
    }

    // As when the server doesn't answer: it can take Download Manager many minutes to give up.
    @Test
    fun aDownloadThatWaitsToTryAgainSaysSo() {
        launchWithBanner()

        tapInstall()
        ExplainingDownloadManager.reason = DownloadManager.PAUSED_WAITING_TO_RETRY
        progress(DownloadManager.STATUS_PAUSED, 23_400_000)

        awaitText("Waiting to try again…")
        assertEquals("Waiting to try again…", spoken())
        onBothScreens { said("Waiting to try again…").assertIsDisplayed().assertIsNotEnabled() }
        progress(DownloadManager.STATUS_RUNNING, 30_000_000)
        awaitText("Downloading… 30 of 47 MB")
    }

    // Download Manager says that it is running at each attempt, also at one the server doesn't answer.
    @Test
    fun theWaitToTryAgainStaysThroughAttemptsThatBringNothing() {
        launchWithBanner()
        tapInstall()
        ExplainingDownloadManager.reason = DownloadManager.PAUSED_WAITING_TO_RETRY
        progress(DownloadManager.STATUS_PAUSED, 23_400_000)
        awaitText("Waiting to try again…")
        val states = CopyOnWriteArrayList<UpdateState>()
        val watching = CoroutineScope(Dispatchers.Unconfined).launch { updater.state.collect { states += it } }

        repeat(2) {
            progress(DownloadManager.STATUS_RUNNING, 23_400_000)
            Thread.sleep(SEVERAL_POLLS)
            progress(DownloadManager.STATUS_PAUSED, 23_400_000)
            Thread.sleep(SEVERAL_POLLS)
        }
        watching.cancel()

        assertEquals(1, states.size)
        progress(DownloadManager.STATUS_RUNNING, 30_000_000)
        awaitText("Downloading… 30 of 47 MB")
        Thread.sleep(SEVERAL_POLLS)
        said("Downloading… 30 of 47 MB").assertExists()
    }

    @Test
    fun aPauseWithNoReasonIsStillADownload() {
        launchWithBanner()

        tapInstall()
        ExplainingDownloadManager.reason = DownloadManager.PAUSED_UNKNOWN
        progress(DownloadManager.STATUS_PAUSED, 23_400_000)

        awaitText("Downloading… 23 of 47 MB")
        said("Waiting for the internet…").assertDoesNotExist()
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

    // The steps of the progress are left for whoever goes to the button.
    @Test
    fun talkBackHearsWhatChangesButNotEachStep() {
        launchWithBanner()
        assertEquals("", spoken())

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 10_000_000)
        awaitText("Downloading… 10 of 47 MB")
        assertEquals("Downloading…", spoken())

        progress(DownloadManager.STATUS_RUNNING, 20_000_000)
        awaitText("Downloading… 20 of 47 MB")
        assertEquals("Downloading…", spoken())

        ExplainingDownloadManager.reason = DownloadManager.PAUSED_WAITING_FOR_NETWORK
        progress(DownloadManager.STATUS_PAUSED, 20_000_000)
        awaitText("Waiting for the internet…")
        assertEquals("Waiting for the internet…", spoken())

        failDownload(0)
        awaitText("The download failed. Try again.")
        assertEquals("The download failed. Try again.", spoken())
    }

    @Test
    fun talkBackHearsItWithTheBannerOutOfSightOrHidden() {
        launchWithBanner()
        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 10_000_000)
        awaitText("Downloading… 10 of 47 MB")

        scrollListTo(cardNamed("Woody Stems"))
        ExplainingDownloadManager.reason = DownloadManager.PAUSED_WAITING_FOR_NETWORK
        progress(DownloadManager.STATUS_PAUSED, 10_000_000)
        compose.waitUntil(5_000) { spoken() == "Waiting for the internet…" }

        scrollListTo(hasText(string(R.string.release_notes)))
        button(R.string.update_dismiss).performClick()
        failDownload(0)
        compose.waitUntil(5_000) { spoken() == "The download failed. Try again." }
    }

    // The scoring screens say so at their bottom, in a live region of its own.
    @Test
    fun theGameThatIsNotSavedAndTheUpdateAreSaidApart() {
        launchWithBanner()
        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 10_000_000)
        awaitText("Downloading… 10 of 47 MB")
        File(context.filesDir, "game.json.new").mkdirs()
        button(R.string.dock_score).performClick()
        button(R.string.new_game).performClick()
        val notSaved = text(R.string.game_not_saved)
        notSaved.assertIsDisplayed()

        failDownload(0)
        compose.waitUntil("the failure, said", 8_000) { spoken() == "The download failed. Try again." }

        notSaved.assertIsDisplayed()
        assertTrue(notSaved.fetchSemanticsNode().config.contains(SemanticsProperties.LiveRegion))
        notSaved.performClick()
        compose.waitForIdle()
        notSaved.assertDoesNotExist()
    }

    @Test
    fun theButtonKeepsTheFocusWhileItDownloads() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        launchWithBanner()
        compose.onNode(installButton).requestFocus().assertIsFocused()

        tapInstall()
        progress(DownloadManager.STATUS_RUNNING, 10_000_000)
        awaitText("Downloading… 10 of 47 MB")

        said("Downloading… 10 of 47 MB").assertIsFocused().assertIsNotEnabled()
        failDownload(0)
        awaitText("The download failed. Try again.")
        compose.onNode(installButton).assertIsFocused().assertIsEnabled()
    }

    @Test
    fun whatWasSaidIsNotLeftOnTheScreenAndTheSameFailureIsSaidAgain() {
        launchWithBanner()
        tapInstall()
        failDownload(0)
        awaitText("The download failed. Try again.")
        assertEquals("The download failed. Try again.", spoken())

        compose.waitUntil("nothing left to say", 20_000) { spoken().isEmpty() }
        said("The download failed. Try again.").assertIsDisplayed()
        tapInstall()
        failDownload(1)

        compose.waitUntil("the same failure again", 10_000) { spoken() == "The download failed. Try again." }
    }

    @Test
    fun aTapThatFailsAtOnceIsSeenToTryAgain() {
        launchWithBanner()
        roomOnThePhone(blocks = 0)
        tapInstall()
        finishDownload(0)
        awaitText(string(R.string.update_no_room))

        tapInstall()

        val start = System.nanoTime()
        awaitText("Checking…")
        awaitText(string(R.string.update_no_room))
        val shown = (System.nanoTime() - start) / 1_000_000
        assertTrue("Checking… for $shown ms", shown >= 400)
    }

    @Test
    fun whileTheFinishedDownloadIsCheckedTheButtonSaysSo() {
        launchWithBanner()
        tapInstall()
        ExplainingDownloadManager.removalHeld = CountDownLatch(1)

        finishDownload(0)

        awaitText("Checking…")
        ExplainingDownloadManager.removalHeld!!.countDown()
        awaitStartedActivity()
    }

    @Test
    fun whileItLooksForTheUpdateOnThePhoneTheButtonSaysSo() {
        launchWithBanner()
        ExplainingDownloadManager.held = CountDownLatch(1)

        tapInstall()

        awaitText("Checking…")
        onBothScreens { said("Checking…").assertIsDisplayed().assertIsNotEnabled() }
        ExplainingDownloadManager.held!!.countDown()
        awaitDownload(0)
    }

    @Test
    fun aStickerWithAlmostNoRoomUprightStillDraws() {
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme { Box(Modifier.height(20.dp)) { UpdateSticker(SampleUpdate, UpdateState.Failed, {}) } }
            }
        }

        compose.onNode(hasText(context.getString(R.string.update_available, "1.2.0"))).assertExists()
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
        compose.waitUntil(5_000) { check.update.value != null }
        // From there to the screen.
        Thread.sleep(500)
        compose.waitForIdle()

        assertEquals(before, card("Woody Stems").fetchSemanticsNode().boundsInRoot)
        // No waiting here: the banner has to have been there all along.
        scrollListTo(installButton)
        compose.onNode(installButton).assertIsDisplayed()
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
        total: Long = APK_SIZE,
    ) = awaitDownload(0).let {
        it.totalSize = total
        it.bytesSoFar = bytes
        it.status = status
    }

    // The app keeps a number and its unit on one line, and the dot on the line before, with spaces that don't break.
    private fun said(text: String): SemanticsNodeInteraction = compose.onNodeWithText(text.withFirmSpaces())

    // What the live region over every screen says. It has no text: other live regions do.
    private fun spoken(): String =
        compose
            .onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                    SemanticsMatcher.keyNotDefined(SemanticsProperties.Text),
            ).fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ContentDescription)
            .orEmpty()
            .joinToString()

    override fun awaitText(text: String) = super.awaitText(text.withFirmSpaces())

    private fun String.withFirmSpaces() = replace(Regex("""(?<=\d) (?=of|de|MB)|(?<=of|de) (?=\d)| (?=·)"""), "\u00A0")
}
