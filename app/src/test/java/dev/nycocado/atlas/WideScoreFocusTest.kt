package dev.nycocado.atlas

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.ui.theme.FocusRingReach
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// The two columns with a keyboard and with TalkBack: one and then the other, each control clear of what is over the page.
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
class WideScoreFocusTest : WideScoreTest() {
    @Before
    fun keyboard() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private val focused get() = compose.onNode(isFocused())

    private fun SemanticsNode.spoken() =
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

    private val message get() = text(R.string.game_not_saved)

    // Whole, with its ring.
    private fun assertInSight(
        case: String,
        end: Dp,
    ) {
        val place = place(focused)
        val name = focused.fetchSemanticsNode().spoken()
        assertTrue("$case: $name from ${place.top}, header to $pageTop", place.top - FocusRingReach >= pageTop - 1.dp)
        assertTrue("$case: $name to ${place.bottom}, room to $end", place.bottom + FocusRingReach <= end + 1.dp)
    }

    // From the last step to the button of the second column, and what each has around it.
    private fun walkThePage(
        case: String,
        key: (Int) -> Key = { Key.Tab },
        ends: (inSecond: Boolean) -> Dp,
    ): List<String> {
        val walked = mutableListOf<String>()
        while (true) {
            press(key(walked.size))
            val name = focused.fetchSemanticsNode().spoken().orEmpty()
            walked += name
            val build = name == string(R.string.build_piles)
            if (!build) assertInSight(case, ends(walked.size > names.size))
            if (build || walked.size > 12) return walked
        }
    }

    private fun assertOneColumnThenTheOther(
        case: String,
        walked: List<String>,
    ) {
        assertEquals("$case $walked", 10, walked.size)
        assertEquals(case, names.toSet(), walked.take(6).map { it.substringBefore(',') }.toSet())
        (1..3).forEach {
            assertTrue(
                "$case $walked",
                context.getString(R.string.catastrophe_slot, it) in walked[5 + it],
            )
        }
    }

    private val build get() = button(R.string.build_piles)

    @Test
    fun tabGoesThroughThePlayersAndThenTheCatastrophesClearOfTheHeaderAndTheButton() =
        listOf("en", "pt", "es").forEach { language ->
            listOf(smallest, shortTablet, tablet, sideways).forEach { size ->
                listOf(1f, 2f).forEach { scale ->
                    val case = "$language $size $scale"
                    val bar = if (size == sideways) NavigationBarSide.Right else NavigationBarSide.Below
                    openGame("$language-$size", bar = bar, fontScale = scale)
                    button(R.string.step_result).requestFocus()

                    val walked =
                        walkThePage(case) { inSecond ->
                            if (inSecond && size != sideways) minOf(place(build).top, foot(bar)) else foot(bar)
                        }

                    assertOneColumnThenTheOther(case, walked)
                    startOver()
                }
            }
        }

    @Test
    fun whatTheKeyboardGoesToInTheFirstColumnStopsAboveTheMessage() =
        listOf(smallest, shortTablet, tablet, sideways).forEach { size ->
            val bar = if (size == sideways) NavigationBarSide.Right else NavigationBarSide.Below
            openGame("pt-$size", bar = bar)
            blockedSave.mkdirs()
            button(R.string.step_piles).performClick()
            button(R.string.step_match).performClick()
            message.assertIsDisplayed()
            button(R.string.step_result).requestFocus()

            val walked =
                walkThePage(size) { inSecond ->
                    when {
                        !inSecond -> place(message).top
                        size != sideways -> minOf(place(build).top, foot(bar))
                        else -> foot(bar)
                    }
                }

            message.assertIsDisplayed()
            assertOneColumnThenTheOther(size, walked)
            startOver()
        }

    @Test
    fun inLargeTextOnAPhoneOnItsSideTheKeyboardStaysClearOfTheMessageBothWays() {
        // In Portuguese the message is the tallest.
        openGame("pt-$sideways", bar = NavigationBarSide.Right, fontScale = 2f)
        blockedSave.mkdirs()
        button(R.string.step_piles).performClick()
        button(R.string.step_match).performClick()
        button(R.string.step_result).requestFocus()
        val ends = { inSecond: Boolean -> if (inSecond) foot(NavigationBarSide.Right) else place(message).top }

        assertOneColumnThenTheOther("Tab", walkThePage("Tab", ends = ends))
        // Back from the button, over the catastrophes, to the first of the players.
        (names.size + 3 downTo 1).forEach { nth ->
            compose.onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
            compose.waitForIdle()
            assertInSight("Shift+Tab", ends(nth > names.size))
        }

        message.assertIsDisplayed()
    }

    // The order in which TalkBack goes through a screen, from the extras Compose leaves in its nodes for tests.
    private fun talkBackOrder(): List<String> {
        val all =
            compose
                .onAllNodes(SemanticsMatcher("is anything") { true })
                .fetchSemanticsNodes()
                .associateBy { it.id }
        val provider = (all.values.first().root as ViewRootForTest).view.accessibilityNodeProvider
        val next =
            all.keys
                .mapNotNull { id ->
                    provider
                        .createAccessibilityNodeInfo(id)
                        ?.extras
                        ?.getInt(TRAVERSAL_BEFORE, 0)
                        ?.takeIf { it != 0 }
                        ?.let { id to it }
                }.toMap()
        val first = (next.keys - next.values.toSet()).single()
        return generateSequence(first) { next[it] }.mapNotNull { all[it]?.spoken() }.toList()
    }

    // What is below the window isn't in the order until the page scrolls.
    private fun List<String>.placeOf(what: List<String>) =
        what.map { name -> indexOfFirst { name in it } }.filter { it >= 0 }

    private fun assertInThisOrder(
        order: List<String>,
        vararg parts: List<String>,
    ) {
        val places = parts.map { order.placeOf(it) }
        assertTrue("$order", places.none { it.isEmpty() })
        places.zipWithNext().forEach { (part, next) -> assertTrue("$order", part.max() < next.min()) }
    }

    private val slots get() = (1..3).map { context.getString(R.string.catastrophe_slot, it) }

    @Test
    fun talkBackGoesThroughOneColumnAndThenTheOther() {
        turnTalkBackOn()
        listOf(tablet, shortTablet, sideways).forEach { size ->
            openGame(size)

            val start = talkBackOrder()
            assertInThisOrder(
                start,
                listOf(string(R.string.back)),
                listOf(string(R.string.game_title)),
                listOf(string(R.string.step_match)),
                listOf(string(R.string.step_result)),
                listOf(string(R.string.who_played)),
                names,
                listOf(string(R.string.catastrophes_in_order)),
                slots,
            )
            scrollToTheEnd()
            assertInThisOrder(talkBackOrder(), names, slots, listOf(string(R.string.build_piles)))
            startOver()
        }
    }

    // Everything Compose gives TalkBack, in its order or not.
    private fun given(): List<String> {
        val nodes =
            compose
                .onAllNodes(SemanticsMatcher("is anything") { true }, useUnmergedTree = true)
                .fetchSemanticsNodes()
        val provider = (nodes.first().root as ViewRootForTest).view.accessibilityNodeProvider
        return nodes
            .mapNotNull { provider.createAccessibilityNodeInfo(it.id) }
            .mapNotNull { (it.contentDescription ?: it.text)?.toString() }
    }

    // What is out of sight isn't in the order, and with the other column still to go TalkBack doesn't scroll to it.
    private fun assertTheGameIsSaidOnce() {
        val order = talkBackOrder()
        val game = order.single { slots.first() in it }
        val parts = slots + names
        assertEquals(game, parts, parts.sortedBy { game.indexOf(it) })
        assertInThisOrder(order, listOf(slots.first()), listOf(string(R.string.continue_game)))
        val all = given().joinToString("\n")
        parts.forEach { assertEquals("$it in\n$all", 2, all.split(it).size) }
        startOver()
    }

    @Test
    fun onTheTabTalkBackSaysTheWholeGameOnceAlsoWhatIsOutOfSight() {
        turnTalkBackOn()
        listOf(1f, 2f).forEach { scale ->
            openTheTab(sideways, fontScale = scale)
            assertTrue(names.any { place(summed(it)).top > pageEnd })
            assertTheGameIsSaidOnce()
        }
        openTheTab(tablet)
        assertTheGameIsSaidOnce()
        // The page ends before the players begin.
        openTheTabAboveTheDock(sideways, bar = NavigationBarSide.Gestures)
        assertTrue(names.all { place(summed(it)).top > pageEnd })
        assertTheGameIsSaidOnce()
    }

    @Test
    fun onTheTabTalkBackSaysThatThereAreNoPlayersYet() {
        turnTalkBackOn()
        openTheTab(sideways, players = 0)

        val game = talkBackOrder().single { slots.first() in it }

        assertTrue(game, game.endsWith(string(R.string.no_players_yet)))
    }

    @Test
    fun onTheTabTalkBackSaysItsTitleAndThenTheGameAndWhatToDoWithIt() {
        turnTalkBackOn()
        listOf(tablet, sideways).forEach { size ->
            openTheTab(size)

            val order = talkBackOrder()

            assertInThisOrder(
                order,
                slots,
                listOf(string(R.string.game_in_progress)),
                listOf(string(R.string.continue_game)),
            )
            assertEquals("$order", string(R.string.score_title), order.first())
            assertTrue("$order", order.none { string(R.string.app_name) in it })
            startOver()
        }
    }
}
