package dev.nycocado.atlas.scoring

import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.AtlasBehaviorTest
import dev.nycocado.atlas.TEST_BASE_SET
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardName
import dev.nycocado.atlas.cardDataHeld
import dev.nycocado.atlas.ui.theme.PlayerCard
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowLooper.idleMainLooper

// What the scoring screens read, on the Classic cards. Names and texts in Portuguese are TestTranslations'.
@HiltAndroidTest
class GameViewModelTest : AtlasBehaviorTest() {
    private val blue = "classic/gene-pools/blue"
    private val iceAge = "classic/catastrophes/ice-age"

    private fun viewModel() = GameViewModel(process.source(), process.game())

    private val GameViewModel.shown get() = state.value

    // The game must not be a frame behind what the player did: a change of seat is animated from it.
    @Test
    fun aChangeShowsAtOnceInTheViewModelOfEveryScreen() {
        val home = viewModel()
        val game = viewModel()
        waitForTheCards(home)
        assertNull(home.shown.game)

        game.startGame()
        game.addPlayer("Ana", blue)
        game.pickCatastrophe(1, iceAge)
        game.openStep(GameStep.Piles)

        listOf(home, game).forEach { viewModel ->
            val shown = viewModel.shown.game!!
            assertEquals(listOf("Ana"), shown.players.map { it.player.name })
            assertEquals(
                blue,
                shown.players
                    .single()
                    .genePool
                    ?.id,
            )
            assertEquals(listOf(null, iceAge, null), shown.catastrophes.map { it?.id })
            assertEquals(GameStep.Piles, shown.step)
        }
        assertEquals(home.shown, viewModel().shown)
    }

    @Test
    fun aCardLanguageChosenElsewhereNamesTheCatastrophes() {
        val viewModel = viewModel()
        waitForTheCards(viewModel)
        viewModel.startGame()
        viewModel.pickCatastrophe(0, iceAge)
        assertEquals(
            CardName("Ice Age", CardLanguage.English),
            viewModel.shown.game!!
                .catastrophes[0]
                ?.name,
        )

        process.source().chooseLanguage(CardLanguage.Portuguese)

        val catastrophe = viewModel.shown.game!!.catastrophes[0]!!
        assertEquals(CardName("Era Glacial", CardLanguage.Portuguese), catastrophe.name)
        assertEquals("Descarte cartas da mão.", catastrophe.effect)
    }

    @After
    fun letTheCardsLoad() {
        cardDataHeld = null
    }

    @Test
    fun aGameWhoseCardsAreLoadingIsThereWithoutThem() {
        val held = CompletableDeferred<Unit>().also { cardDataHeld = it }
        process.game().start()
        process.game().change { it.withPlayer("Ana", blue).pickCatastrophe(0, iceAge) }
        val viewModel = viewModel()

        assertTrue(viewModel.shown.loading)
        assertEquals(
            listOf("Ana"),
            viewModel.shown.game!!
                .players
                .map { it.player.name },
        )

        held.complete(Unit)
        waitForTheCards(viewModel)

        assertEquals(
            iceAge,
            viewModel.shown.game!!
                .catastrophes[0]
                ?.id,
        )
        assertEquals(PlayerCard.entries.size, viewModel.shown.genePools.size)
        assertEquals(listOf(TEST_BASE_SET), viewModel.shown.scoredSetNames)
    }

    private fun waitForTheCards(viewModel: GameViewModel) {
        compose.waitUntil(5_000) {
            idleMainLooper()
            !viewModel.shown.loading
        }
        assertFalse(viewModel.shown.loading)
    }
}
