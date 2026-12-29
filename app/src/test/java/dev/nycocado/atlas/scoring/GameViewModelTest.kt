package dev.nycocado.atlas.scoring

import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.AtlasBehaviorTest
import dev.nycocado.atlas.TEST_BASE_SET
import dev.nycocado.atlas.card.CardColor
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

    private fun trait(name: String) = "classic/traits/$name"

    // Ana and Bruno, with these catastrophes.
    private fun twoPlayers(vararg catastrophes: String = arrayOf("grey-goo", "the-big-one", "ice-age")) =
        viewModel().also { viewModel ->
            waitForTheCards(viewModel)
            viewModel.startGame()
            viewModel.addPlayer("Ana", blue)
            viewModel.addPlayer("Bruno", "classic/gene-pools/orange")
            catastrophes.forEachIndexed { i, name -> viewModel.pickCatastrophe(i, "classic/catastrophes/$name") }
        }

    private fun GameViewModel.pile(
        player: Int,
        vararg names: String,
    ) = names.forEach { putTrait(TraitPlace(player, TraitSpot.Pile), trait(it)) }

    private val GameViewModel.ana get() =
        shown.game!!
            .piles
            .first()

    @Test
    fun aPileHasItsCardsItsFaceValueAndTheScoreOfTheRules() {
        val viewModel = twoPlayers()
        assertEquals(
            listOf(null, null),
            viewModel.shown.game!!
                .piles
                .map { it.score },
        )

        viewModel.pile(0, "antlers", "sentience", "fear", "altruistic")
        viewModel.choose(0, trait("sentience"), Choice.Color(CardColor.Red))
        viewModel.setGenePoolSize(0, 5)
        viewModel.setManualAdjustment(0, -1)

        val ana = viewModel.ana
        assertEquals(listOf("antlers", "sentience", "fear", "altruistic").map(::trait), ana.pile.map { it.card.id })
        // Antlers 3, Sentience 2, Fear 1 and Altruistic's compass star.
        assertEquals(6, ana.faceValue)
        val scores =
            process
                .game()
                .game.value!!
                .entered(
                    process
                        .source()
                        .cards.value.library,
                ).finished!!
                .score()
        assertEquals(scores.first().score, ana.score)
        // Sentience's own two reds, Altruistic's 5, the adjustment and Ice Age's -1 for each red.
        assertEquals(6 + 2 + 5 - 1 - 2, ana.score)
        assertNull(
            viewModel.shown.game!!
                .piles
                .last()
                .score,
        )
    }

    @Test
    fun noPlayerHasAScoreWithoutTheThreeCatastrophes() {
        val viewModel = twoPlayers("ice-age")
        viewModel.pile(0, "antlers")

        assertNull(viewModel.ana.score)
    }

    @Test
    fun whatTheCardsAskComesInTheOrderTheyCameToThePile() {
        val viewModel = twoPlayers("grey-goo", "the-big-one", "deus-ex-machina")
        viewModel.pile(0, "fortunate", "antlers", "altruistic", "denial", "camouflage", "sentience")
        viewModel.putTrait(TraitPlace(0, TraitSpot.Hand), trait("bark"))

        val asked = viewModel.ana.asked
        assertEquals(
            listOf(
                Asked.HAND,
                Asked.GENE_POOL_SIZE,
                trait("denial"),
                trait("sentience"),
                "classic/catastrophes/deus-ex-machina",
            ),
            asked.map { it.key },
        )
        val hand = asked.first() as Asked.Hand
        assertEquals(listOf("Fortunate", "Camouflage"), hand.by.map { it.text })
        assertEquals(listOf(trait("bark")), hand.cards.map { it.card.id })
        assertEquals(
            listOf(Asked.GENE_POOL_SIZE, trait("sentience"), "classic/catastrophes/deus-ex-machina"),
            viewModel.ana.missing.map { it.key },
        )
    }

    @Test
    fun aQuestionHasTheCardsItIsAnsweredWith() {
        val viewModel = twoPlayers("grey-goo", "the-big-one", "deus-ex-machina")
        viewModel.pile(0, "prepper")
        val deus = "classic/catastrophes/deus-ex-machina"
        viewModel.choose(0, trait("prepper"), SavedChoice.OfCatastrophe(deus))
        viewModel.putTrait(TraitPlace(0, TraitSpot.Drawn(deus)), trait("bark"))

        val (prepper, drawn) = viewModel.ana.asked.map { it as Asked.Choice }
        assertEquals(listOf("Grey Goo", "The Big One", "Deus Ex Machina"), prepper.options.map { it?.name?.text })
        assertEquals(
            deus,
            prepper.options
                .last()
                ?.card
                ?.id,
        )
        assertEquals("Bark", drawn.drawn?.name?.text)
        assertEquals(emptyList<Asked>(), viewModel.ana.missing)

        viewModel.takeTrait(TraitPlace(0, TraitSpot.Drawn(deus)), trait("bark"))

        assertEquals(listOf(deus), viewModel.ana.missing.map { it.key })
    }

    private fun waitForTheCards(viewModel: GameViewModel) {
        compose.waitUntil(5_000) {
            idleMainLooper()
            !viewModel.shown.loading
        }
        assertFalse(viewModel.shown.loading)
    }
}
