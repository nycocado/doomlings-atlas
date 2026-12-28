package dev.nycocado.atlas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import dev.nycocado.atlas.scoring.GameStore
import dev.nycocado.atlas.scoring.SavedGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.RuntimeEnvironment
import kotlin.time.Clock

private val AllNames =
    listOf("Christopher", "Bartolomeu", "Maximiliano", "Fernanda", "Sebastião", "Ana")
private val Pools = listOf("blue", "orange", "green", "black", "pink", "rainbow")
private val Picked = listOf("ice-age", "grey-goo", "the-four-horsemen").map { "classic/catastrophes/$it" }

// The scoring screens on windows with two columns, with a game saved before the app opens.
abstract class WideScoreTest : ScoreBehaviorTest() {
    protected val sideways = "w891dp-h411dp-land-xhdpi"
    protected val smallest = "w840dp-h700dp-xhdpi"
    protected val shortTablet = "w960dp-h600dp-xhdpi"
    protected val tablet = "w1280dp-h800dp-xhdpi"

    // Of the 6 players, in the order they sit.
    protected val names = AllNames

    // Of the game's summary, which TalkBack says all at once: the parts are only in the tree with what it replaces.
    protected fun summed(name: String) =
        compose.onNode(hasContentDescription("$name, ", substring = true), useUnmergedTree = true)

    protected fun summedSlot(n: Int) =
        compose
            .onAllNodes(
                hasText(context.getString(R.string.catastrophe_slot, n), substring = true),
                useUnmergedTree = true,
            ).onLast()

    // Where it is with nothing cutting it off.
    protected fun place(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot()

    protected fun assertNear(
        expected: Dp,
        actual: Dp,
        within: Dp = 1.dp,
    ) = assertEquals(expected.value, actual.value, within.value)

    protected val DpRect.width get() = right - left

    // players is null for no game, which otherwise has the three catastrophes.
    protected fun openTheTab(
        qualifiers: String,
        players: Int? = names.size,
        bar: NavigationBarSide = NavigationBarSide.Below,
        fontScale: Float = 1f,
    ): ActivityScenario<MainActivity> {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        showBars(bar)
        if (players != null) {
            val game =
                names.take(players).zip(Pools).fold(SavedGame(startedAt = Clock.System.now())) { game, (name, pool) ->
                    game.withPlayer(name, "classic/gene-pools/$pool")
                }
            GameStore(gameFile).save(Picked.foldIndexed(game) { i, it, id -> it.pickCatastrophe(i, id) })
        }
        return openScore().also { compose.waitForIdle() }
    }

    protected fun openGame(
        qualifiers: String,
        players: Int = names.size,
        bar: NavigationBarSide = NavigationBarSide.Below,
        fontScale: Float = 1f,
    ): ActivityScenario<MainActivity> {
        val scenario = openTheTab(qualifiers, players, bar, fontScale)
        button(R.string.continue_game).performScrollTo().performClick()
        compose.waitForIdle()
        return scenario
    }

    // With a card open beside the compendium, whose dock is then at the bottom: the Score tab has it there too.
    protected fun openTheTabAboveTheDock(
        qualifiers: String,
        players: Int? = names.size,
        bar: NavigationBarSide = NavigationBarSide.Below,
    ) {
        pressBack(openTheTab(qualifiers, players, bar))
        card("Adorable").performClick()
        button(R.string.dock_score).performClick()
        compose.waitForIdle()
    }

    // For another window in the same test.
    protected fun startOver() {
        closeScreens()
        process.restart()
        gameFile.delete()
        blockedSave.delete()
        removeBars()
    }

    private val page get() = compose.onNode(scrollingList).fetchSemanticsNode()
    protected val pageTop get() = with(compose.density) { page.boundsInRoot.top.toDp() }
    protected val pageEnd get() = with(compose.density) { page.boundsInRoot.bottom.toDp() }
    protected val scrollRange get() = page.config[SemanticsProperties.VerticalScrollAxisRange]

    // Above Android's bar, in a game.
    protected fun foot(bar: NavigationBarSide = NavigationBarSide.Below) =
        pageEnd - if (bar == NavigationBarSide.Left || bar == NavigationBarSide.Right) 0.dp else bar.thickness.dp

    protected fun scrollBy(pixels: Float) {
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, pixels) }
        compose.waitForIdle()
    }

    protected fun scrollToTheEnd() = scrollBy(100_000f)

    // With the finger, which the header follows.
    protected fun dragToTheEnd() {
        compose.onNode(scrollingList).performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(0f, -20.dp.toPx())) }
            up()
        }
        compose.waitForIdle()
    }

    // To another window, or another text size.
    protected fun ActivityScenario<MainActivity>.turn(
        qualifiers: String,
        fontScale: Float = 1f,
    ) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        recreate()
        compose.waitForIdle()
    }

    protected fun SemanticsNode.spoken() =
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

    // The order in which TalkBack goes through a screen, from the extras Compose leaves in its nodes for tests.
    protected fun talkBackOrder(): List<String> {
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

    protected fun assertInThisOrder(
        order: List<String>,
        vararg parts: List<String>,
    ) {
        val places = parts.map { order.placeOf(it) }
        assertTrue("$order", places.none { it.isEmpty() })
        places.zipWithNext().forEach { (part, next) -> assertTrue("$order", part.max() < next.min()) }
    }

    protected val slots get() = (1..3).map { context.getString(R.string.catastrophe_slot, it) }
}
