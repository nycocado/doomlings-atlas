package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

// What the app gives TalkBack to say, and in which language. Card names come from assets/doomlings/classic: cards.json and pt.json.
@HiltAndroidTest
class SpokenNamesTest : ScoreBehaviorTest() {
    private fun spoken(matcher: SemanticsMatcher): AnnotatedString =
        compose
            .onNode(matcher)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.Text)
            .orEmpty()
            .single()

    // Its parts in a language of their own; the rest is in the interface's.
    private fun AnnotatedString.languages(): Map<String, String> =
        spanStyles
            .filter { it.item.localeList != null }
            .associate {
                text.substring(it.start, it.end) to
                    it.item.localeList!!
                        .localeList
                        .joinToString { locale -> locale.toLanguageTag() }
            }

    @Test
    fun aCitedNameIsReadInItsLanguageInsideATranslatedEffect() {
        useCardLanguage("pt")
        launchPastNotice()
        text(R.string.kind_ages).performClick()
        compose.onNode(described("Age of Dracula")).performClick()

        val effect = spoken(hasText("Vampirism", substring = true))
        val cited = effect.spanStyles.filter { it.item.localeList != null }
        val name = effect.text.indexOf("Vampirism")
        // One language for each place in the text, so none is read twice or in the wrong one.
        val languages =
            effect.text.indices.map { at ->
                cited.filter { at in it.start until it.end }.map {
                    it.item.localeList!!
                        .localeList[0]
                        .language
                }
            }
        assertEquals(setOf(listOf("en")), languages.subList(name, name + "Vampirism".length).toSet())
        assertEquals(
            setOf(listOf("pt")),
            (languages.take(name) + languages.drop(effect.text.indexOf(' ', name))).toSet(),
        )
    }

    @Test
    fun eachGenePoolIsReadWithItsOwnName() {
        launchPastNotice()
        text(R.string.kind_gene_pools).performClick()

        val names = listOf("Blue", "Black", "Rainbow", "Pink", "Green", "Orange").map { "$it Gene Pool" }
        names.forEach { scrollListTo(described(it, substring = true)) }

        compose.onNode(described("Blue Gene Pool", substring = true)).performClick()
        assertEquals("Blue Gene Pool", spoken(isHeading() and hasText("Blue Gene Pool")).text)
    }

    // The announcements: each is a text that shows up, and goes, in a live region with no size to see.

    private fun announced(during: () -> Unit): List<AnnotatedString> {
        val before = announcementTexts().firstOrNull() ?: AnnotatedString("")
        compose.mainClock.autoAdvance = false
        during()
        val said = mutableListOf(before)
        repeat(200) {
            compose.mainClock.advanceTimeByFrame()
            // None while the activity is made again.
            val now = announcementTexts().firstOrNull() ?: return@repeat
            if (now != said.last()) said += now
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        return said.drop(1).filter { it.isNotEmpty() }
    }

    private fun List<AnnotatedString>.assertSaid(vararg names: String) = assertEquals(names.toList(), map { it.text })

    private fun opensACardAndTheOneItCites() {
        val scenario = launchPastNotice()
        text(R.string.kind_ages).performClick()

        val opened = announced { compose.onNode(described("Age of Dracula")).performClick() }
        opened.assertSaid("Age of Dracula")
        assertEquals(mapOf("Age of Dracula" to "en"), opened.single().languages())

        val effect = compose.onNode(hasText("Vampirism", substring = true))
        announced { effect.performFirstLinkClick() }.assertSaid("Vampirism")
        announced { pressBackNow(scenario) }.assertSaid("Age of Dracula")
    }

    private fun pressBackNow(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    @Test
    fun aCardIsAnnouncedAsItOpensAndAsBackReturnsToIt() = opensACardAndTheOneItCites()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardIsAnnouncedBesideTheListToo() = opensACardAndTheOneItCites()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun anotherCardBesideTheListIsAnnouncedAndClosingItIsNot() {
        val scenario = launchPastNotice()
        announced { card("Adorable").performClick() }.assertSaid("Adorable")
        announced { card("Altruistic").performClick() }.assertSaid("Altruistic")

        // The list was there all along.
        announced { pressBackNow(scenario) }.assertSaid()
    }

    @Test
    fun aScreenIsAnnouncedByItsTitle() {
        // As the app opens, Android says its name.
        val scenario = launchPastNotice()
        compose.mainClock.advanceTimeByFrame()

        announced { button(R.string.about).performClick() }.assertSaid(string(R.string.about))
        announced { pressBackNow(scenario) }.assertSaid(string(R.string.app_name))
        announced { button(R.string.dock_score).performClick() }.assertSaid(string(R.string.score_title))
        announced { button(R.string.new_game).performClick() }.assertSaid(string(R.string.game_title))
        slot(1).performScrollTo()
        announced { slot(1).performClick() }.assertSaid("1st catastrophe")
        announced { compose.onNode(described("AI Takeover")).performClick() }.assertSaid(string(R.string.game_title))
    }

    @Test
    fun theOpeningAndATurnedPhoneAnnounceNothing() {
        lateinit var scenario: ActivityScenario<MainActivity>
        announced { scenario = launchPastNotice() }.assertSaid()
        card("Adorable").performClick()

        announced { scenario.recreate() }.assertSaid()
    }

    @Test
    fun aGenePoolIsAnnouncedByItsOwnName() {
        launchPastNotice()
        text(R.string.kind_gene_pools).performClick()

        announced {
            compose.onAllNodes(described("Gene Pool", substring = true)).onFirst().performClick()
        }.assertSaid("Blue Gene Pool")
    }
}
