package dev.nycocado.atlas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The first step of a game: its players and catastrophes.
@HiltAndroidTest
class MatchStepTest : ScoreBehaviorTest() {
    private fun threePlayers() {
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_orange)
        addPlayer("Carla", R.string.gene_pool_pink)
    }

    private fun SemanticsNodeInteraction.assertDescribedAs(vararg parts: String) =
        assertContentDescriptionEquals(parts.joinToString(", "))

    private fun toTheLeft(name: String) = context.getString(R.string.player_to_the_left, name)

    @Test
    fun aPlayerIsDescribedWithTheGenePoolAndWhoIsToTheLeft() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").assertDescribedAs("Ana", string(R.string.gene_pool_blue))
        assertEquals(
            string(R.string.edit_player),
            token("Ana").fetchSemanticsNode().config[SemanticsActions.OnClick].label,
        )

        addPlayer("Bruno", R.string.gene_pool_orange)
        addPlayer("Carla", R.string.gene_pool_pink)

        token("Ana").assertDescribedAs("Ana", string(R.string.gene_pool_blue), toTheLeft("Bruno"))
        token("Bruno").assertDescribedAs("Bruno", string(R.string.gene_pool_orange), toTheLeft("Carla"))
        // Around the table: after the last comes the first.
        token("Carla").assertDescribedAs("Carla", string(R.string.gene_pool_pink), toTheLeft("Ana"))
    }

    // The table

    @Test
    fun theOnlyPlayerCanLeaveTheTable() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)

        token("Ana").performClick()
        compose.onNode(hasText(context.getString(R.string.remove_player, "Ana"))).performClick()

        token("Ana").assertDoesNotExist()
        text(R.string.start_with_anyone).assertIsDisplayed()
        button(R.string.add_player).assertIsDisplayed()
    }

    @Test
    fun thePlayersSitClockwiseFromTheBottomAndTheNextSeatIsTheOneToAdd() {
        openScore()
        startGame()
        text(R.string.clockwise).assertIsDisplayed()
        text(R.string.start_with_anyone).assertIsDisplayed()

        threePlayers()
        text(R.string.start_with_anyone).assertDoesNotExist()

        fun SemanticsNodeInteraction.center() = getBoundsInRoot().run { (left + right) / 2 to (top + bottom) / 2 }
        val (table, ana, bruno) =
            listOf(
                text(R.string.next_to_the_left),
                token("Ana"),
                token("Bruno"),
            ).map { it.center() }
        val (carla, add) = listOf(token("Carla"), button(R.string.add_player)).map { it.center() }
        // Seen from above, clockwise from the bottom goes left, top, right.
        assertTrue(ana.second > table.second)
        assertTrue(bruno.first < table.first)
        assertTrue(carla.second < table.second)
        assertTrue(add.first > table.first)
    }
}
