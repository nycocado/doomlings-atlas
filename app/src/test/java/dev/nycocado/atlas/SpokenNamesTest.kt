package dev.nycocado.atlas

import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.GameStore
import dev.nycocado.atlas.scoring.SavedGame
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

// Where Compose leaves, for tests, the node it told Android to go to after this one.
internal const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"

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
    fun aNameInTheListIsReadInTheLanguageItIsWrittenIn() {
        launchPastNotice()

        assertEquals(mapOf("Adorable" to "en"), spoken(cardNamed("Adorable")).languages())
    }

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp-xxhdpi")
    fun theColorAndThePointsStayInTheLanguageOfTheInterface() {
        launchPastNotice()

        val description = spoken(cardNamed("Adorable"))
        assertEquals("Adorable, Roxo, 4 pontos", description.text)
        assertEquals(mapOf("Adorable" to "en"), description.languages())
    }

    @Test
    fun theNameOfACardGroupIsReadInItsLanguage() {
        launchPastNotice()
        compose.onNode(hasSetTextAction()).performTextInput("Kidney")

        assertEquals(mapOf("Kidney" to "en"), spoken(collapsedStack("Kidney", 6)).languages())
        compose.onNode(collapsedStack("Kidney", 6)).performClick()

        assertEquals(mapOf("Kidney" to "en"), spoken(openGroup("Kidney", 6)).languages())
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
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun theCatastrophesOfAGameAreReadInTheirLanguageAmongAllOfItToo() {
        useCardLanguage("pt")
        GameStore(gameFile).save(SavedGame().pickCatastrophe(0, "classic/catastrophes/ice-age"))
        openScore()

        val game = hasText("Era Glacial", substring = true)
        assertEquals(mapOf("Era Glacial" to "pt"), spoken(game).languages())
    }

    // The picker's names are in the card language, where the card has a translation.
    @Test
    fun theCatastrophesOfAGameAreReadInTheirLanguage() {
        useCardLanguage("pt")
        val scenario = openScore()
        startGame()
        openPicker(1)

        assertEquals(mapOf("Era Glacial" to "pt"), spoken(described("Era Glacial")).languages())
        compose.onNode(described("Era Glacial")).performClick()

        val picked = hasText("Era Glacial", substring = true)
        assertEquals(mapOf("Era Glacial" to "pt"), spoken(picked).languages())

        // Marked as the first one's.
        openPicker(2)
        assertEquals(mapOf("Era Glacial" to "pt"), spoken(picked).languages())
        pressBack(scenario)

        // The summary on the Score tab.
        pressBack(scenario)
        text(R.string.game_in_progress).assertIsDisplayed()
        assertEquals(mapOf("Era Glacial" to "pt"), spoken(picked).languages())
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

    // By any of them: a screen can have its own. Null with none there.
    private fun saidNow(): AnnotatedString? =
        announcementTexts().run { firstOrNull { it.isNotEmpty() } ?: firstOrNull() }

    private fun announced(during: () -> Unit): List<AnnotatedString> {
        val before = saidNow() ?: AnnotatedString("")
        compose.mainClock.autoAdvance = false
        during()
        val said = mutableListOf(before)
        // As often as Compose looks for changes to tell TalkBack.
        repeat(33) {
            compose.mainClock.advanceTimeBy(100)
            // None while the activity is made again.
            val now = saidNow() ?: return@repeat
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
    fun aCardIsAnnouncedOnAWideWindowToo() = opensACardAndTheOneItCites()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun theListACardClosesOnIsAnnouncedOnAWideWindowToo() {
        val scenario = launchPastNotice()
        announced { card("Adorable").performClick() }.assertSaid("Adorable")
        announced { pressBackNow(scenario) }.assertSaid(string(R.string.app_name))
        announced { card("Altruistic").performClick() }.assertSaid("Altruistic")
    }

    // Classic has 6 Kidneys.
    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun anotherVariantWithTheSameNameIsAnnouncedToo() {
        val scenario = launchPastNotice()
        compose.onNode(hasSetTextAction()).performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).performClick()
        val variants = compose.onAllNodes(cardNamed("Kidney") and described("6", substring = true))

        announced { variants[1].performClick() }.assertSaid("Kidney")
        announced { pressBackNow(scenario) }.assertSaid(string(R.string.app_name))
        announced { variants[2].performClick() }.assertSaid("Kidney")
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

    // TalkBack puts its first focus on the first thing it can say, in the order Android gives it.
    private fun assertAControlComesFirst(opens: () -> Unit) {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        opens()
        compose.mainClock.advanceTimeBy(1_500)
        val announcers = compose.onAllNodes(isAnnouncement).fetchSemanticsNodes()
        val saying = announcers.single { !it.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() }
        val provider = (saying.root as ViewRootForTest).view.accessibilityNodeProvider

        fun next(id: Int) =
            provider
                .createAccessibilityNodeInfo(id)
                ?.extras
                ?.getInt(TRAVERSAL_BEFORE, 0)
                ?.takeIf { it != 0 }
        val everything = compose.onAllNodes(SemanticsMatcher("is anything") { true }, useUnmergedTree = true)
        val before = everything.fetchSemanticsNodes().filter { next(it.id) == saying.id }

        assertEquals("what comes after the announcement", null, next(saying.id))
        assertEquals("how many come right before it", 1, before.size)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test
    fun aScreenThatOpensStartsAtAControlAndNotAtWhatIsSaid() {
        turnTalkBackOn()
        val scenario = launchPastNotice()
        assertAControlComesFirst { button(R.string.about).performClick() }
        assertAControlComesFirst { pressBackNow(scenario) }
        assertAControlComesFirst { card("Adorable").performClick() }
        assertAControlComesFirst { pressBackNow(scenario) }
        assertAControlComesFirst { button(R.string.dock_score).performClick() }
        assertAControlComesFirst { button(R.string.new_game).performClick() }
        slot(1).performScrollTo()
        assertAControlComesFirst { slot(1).performClick() }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    fun aCardThatOpensOnAWideWindowStartsAtAControlAndNotAtWhatIsSaid() {
        turnTalkBackOn()
        launchPastNotice()
        assertAControlComesFirst { card("Adorable").performClick() }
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
