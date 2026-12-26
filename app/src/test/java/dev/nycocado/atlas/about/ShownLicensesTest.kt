package dev.nycocado.atlas.about

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// The licenses About shows: the app's, the fonts' and those of the libraries in this build.
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class ShownLicensesTest {
    private val shown =
        loadLicenses(ApplicationProvider.getApplicationContext<Context>()).run { fonts + libraries + app }

    @Test
    fun noLicenseHasABlankLeftToFill() {
        assertTrue("${shown.size} licenses", shown.size > 100)

        val blanks =
            shown.associate { it.name to blanksOf(it.text.orEmpty()) }.filterValues { it.isNotEmpty() }

        assertEquals(emptyMap<String, List<String>>(), blanks)
    }

    @Test
    fun everyLicenseHasItsText() {
        assertEquals(emptyList<String>(), shown.filter { it.text.isNullOrBlank() }.map { it.name })
    }

    @Test
    fun theLibraryWithItsOwnLicenseFileNamesItsAuthor() {
        val text = shown.single { it.id == "ca.solo-studios:kt-string-similarity" }.text.orEmpty()

        assertTrue(text, "Copyright (c) 2021-2025 solonovamax" in text)
    }

    private val howToApply =
        Regex(
            """END OF TERMS AND CONDITIONS.*?(limitations under the License\.|why-not-lgpl\.html>)""",
            RegexOption.DOT_MATCHES_ALL,
        )

    // The ways the license templates leave one: <year>, [yyyy], {name}, ____. The GPL and Apache keep theirs in what follows
    // their terms, which tells others how to use the license.
    private fun blanksOf(text: String) =
        Regex("""<[^<>\n]+>|\[[^\[\]\n]+]|\{[^{}\n]+\}|_{3,}""")
            .findAll(text.replace(howToApply, ""))
            .map { it.value }
            .filterNot { "://" in it || "@" in it }
            .toList()
}
