package dev.nycocado.atlas

import android.app.DownloadManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.nycocado.atlas.scoring.GameStoreModule
import dev.nycocado.atlas.scoring.SavedGame
import dev.nycocado.atlas.scoring.SavedPlayer
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateDownload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.xmlpull.v1.XmlPullParser
import java.io.File

private const val ANDROID = "http://schemas.android.com/apk/res/android"

// The rules the manifest names, against the files the app really writes.
@RunWith(RobolectricTestRunner::class)
class BackupRulesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    // Where UpdateDownload asks Download Manager to save it.
    private val apk by lazy {
        UpdateDownload(context).start(SampleUpdate)
        val downloads = shadowOf(context.getSystemService(DownloadManager::class.java))
        // The shadow numbers its downloads from 0.
        File(requireNotNull(shadowOf(downloads.getRequest(0)).destination.path))
    }

    @Test
    fun beforeAndroid12TheBackupLeavesOutTheApkAndTheGame() {
        assertLeavesOut(excluded("fullBackupContent", "full-backup-content"), gameFiles() + apk)
    }

    @Test
    fun fromAndroid12TheCloudBackupLeavesOutTheApkAndTheGame() {
        assertLeavesOut(excluded("dataExtractionRules", "cloud-backup"), gameFiles() + apk)
    }

    @Test
    fun fromAndroid12ADirectTransferLeavesOutOnlyTheApk() {
        val excluded = excluded("dataExtractionRules", "device-transfer")

        assertLeavesOut(excluded, listOf(apk))
        assertEquals(emptyList<File>(), gameFiles().filter { it.isUnder(excluded) })
    }

    // The preferences hold the notice already seen and the card language.
    @Test
    fun thePreferencesStayInEveryBackup() {
        val preferences = File(context.dataDir, "shared_prefs/$APP_PREFS.xml")

        listOf(
            excluded("fullBackupContent", "full-backup-content"),
            excluded("dataExtractionRules", "cloud-backup"),
            excluded("dataExtractionRules", "device-transfer"),
        ).forEach { assertTrue(!preferences.isUnder(it)) }
    }

    private fun assertLeavesOut(
        excluded: List<File>,
        files: List<File>,
    ) = assertEquals(emptyList<File>(), files.filterNot { it.isUnder(excluded) })

    // The game as saved, with the two copies AtomicFile keeps while it writes: .new from Android 11, .bak before.
    private fun gameFiles(): List<File> {
        GameStoreModule
            .gameStore(
                context,
            ).save(SavedGame(listOf(SavedPlayer("Ana", "classic/gene-pools/blue")), listOf(null)))
        val saved =
            context.filesDir
                .walk()
                .filter { it.isFile && "Ana" in it.readText() }
                .toList()
        assertTrue(saved.isNotEmpty())
        return saved.flatMap { listOf(it, File("$it.new"), File("$it.bak")) }
    }

    private fun File.isUnder(excluded: List<File>) = excluded.any { startsWith(it) }

    // What a section of the rules leaves out. An <include> would turn the rules into a list of what goes in.
    private fun excluded(
        attribute: String,
        section: String,
    ): List<File> {
        val excluded = mutableListOf<File>()
        var inSection = false
        context.resources.getXml(rules(attribute)).use { rules ->
            while (rules.next() != XmlPullParser.END_DOCUMENT) {
                if (rules.name == section) inSection = rules.eventType == XmlPullParser.START_TAG
                if (!inSection || rules.eventType != XmlPullParser.START_TAG || rules.name == section) continue
                assertEquals("exclude", rules.name)
                val root =
                    when (val domain = rules.getAttributeValue(null, "domain")) {
                        "file" -> context.filesDir
                        "external" -> context.getExternalFilesDir(null)
                        else -> error("Domain not known to this test: $domain")
                    }
                excluded += File(root, rules.getAttributeValue(null, "path")).normalize()
            }
        }
        return excluded
    }

    private fun rules(attribute: String): Int =
        context.assets.openXmlResourceParser("AndroidManifest.xml").use { manifest ->
            while (manifest.next() != XmlPullParser.END_DOCUMENT) {
                if (manifest.eventType == XmlPullParser.START_TAG && manifest.name == "application") {
                    return manifest.getAttributeResourceValue(ANDROID, attribute, 0).also {
                        assertTrue("The manifest names no $attribute", it != 0)
                    }
                }
            }
            error("No <application> in the manifest")
        }
}
