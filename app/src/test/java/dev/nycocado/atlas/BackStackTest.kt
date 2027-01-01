package dev.nycocado.atlas

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.nycocado.atlas.cardpane.CardKey
import dev.nycocado.atlas.ui.component.DockTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackStackTest {
    private val card = CardKey("a")
    private val other = CardKey("b")
    private val cited = CardKey("c")

    private fun stack(vararg keys: NavKey) = BackStack(NavBackStack(CompendiumKey, *keys))

    private fun BackStack.assertOver(vararg keys: NavKey) = assertEquals(listOf(CompendiumKey, *keys), this.keys)

    @Test
    fun theScreenOnTopOpensAnother() =
        stack().run {
            open(CompendiumKey, card)
            assertOver(card)
        }

    @Test
    fun aCoveredScreenOpensNothing() =
        stack(ScoreKey, GameKey, CatastropheKey(0)).run {
            open(GameKey, CatastropheKey(1))
            open(ScoreKey, GameKey)
            open(CompendiumKey, card)
            assertOver(ScoreKey, GameKey, CatastropheKey(0))
        }

    @Test
    fun aScreenThatLeftOpensNothing() =
        stack().run {
            open(ScoreKey, GameKey)
            open(card, cited)
            assertOver()
        }

    @Test
    fun aCitedCardOpensOnceOverItsCiter() =
        stack(card).run {
            open(card, cited)
            open(card, cited.copy(opening = 1))
            assertOver(card, cited)
        }

    @Test
    fun theListUnderACardIsNotInUse() =
        stack(card).run {
            assertFalse(inUse(CompendiumKey))
            open(CompendiumKey, other)
            assertOver(card)
        }

    @Test
    fun aCiterIsNotInUseUnderItsCitedCard() =
        stack(card, cited).run {
            assertFalse(inUse(card))
            open(card, other)
            assertOver(card, cited)
        }

    @Test
    fun aCardUnderAnotherScreenIsNotInUse() =
        stack(card, AboutKey).run {
            assertFalse(inUse(CompendiumKey))
            assertFalse(inUse(card))
            open(CompendiumKey, other)
            assertOver(card, AboutKey)
        }

    @Test
    fun aScreenLeavesOnceAndOnlyFromTheTop() =
        stack(card, cited).run {
            leave(card)
            assertOver(card, cited)
            leave(cited)
            leave(cited)
            assertOver(card)
        }

    @Test
    fun theListNeverLeaves() {
        stack().run {
            leave(CompendiumKey)
            back()
            assertOver()
        }
        stack(card).run {
            leave(CompendiumKey)
            assertOver(card)
        }
    }

    @Test
    fun backTakesTheTopAway() =
        stack(card, cited).run {
            back()
            assertOver(card)
        }

    @Test
    fun theDockChangesTabsWhateverIsOnTop() =
        stack().run {
            assertTrue(show(DockTab.Score))
            assertOver(ScoreKey)
            assertTrue(show(DockTab.Cards))
            assertOver()
        }

    @Test
    fun theTabAlreadyThereStays() =
        stack().run {
            assertFalse(show(DockTab.Cards))
            show(DockTab.Score)
            assertFalse(show(DockTab.Score))
            assertOver(ScoreKey)
        }

    @Test
    fun aTabTappedAsTheGameOpensOverItWins() {
        stack(ScoreKey, GameKey).run {
            assertTrue(show(DockTab.Cards))
            assertOver()
        }
        stack(ScoreKey, GameKey).run {
            assertTrue(show(DockTab.Score))
            assertOver(ScoreKey)
        }
    }

    @Test
    fun aTabTappedAsAScreenOpensOverTheListWins() {
        for (over in listOf(card, AboutKey)) {
            stack(over).run {
                assertTrue(show(DockTab.Cards))
                assertOver()
            }
            stack(over).run {
                assertTrue(show(DockTab.Score))
                assertOver(ScoreKey)
                show(DockTab.Cards)
                assertOver()
            }
        }
    }

    // AboutKey stands for any screen that opens cards.
    @Test
    fun aTabTappedAsAnotherScreenOpensACardWins() =
        stack(card, AboutKey, other).run {
            show(DockTab.Cards)
            assertOver()
        }

    // With the Scanner's place taken by a screen, as a third tab will be.
    private fun withScanner(vararg keys: NavKey) =
        BackStack(
            NavBackStack(CompendiumKey, *keys),
            screenOf = { if (it == DockTab.Scanner) AboutKey else it.screen },
        )

    @Test
    fun aTabTakesThePlaceOfTheOneThatWasThereOverTheList() =
        withScanner().run {
            show(DockTab.Score)
            assertTrue(show(DockTab.Scanner))
            assertOver(AboutKey)
            assertEquals(DockTab.Scanner, tab)
            assertTrue(show(DockTab.Score))
            assertOver(ScoreKey)
            assertEquals(DockTab.Score, tab)
            back()
            assertOver()
            assertEquals(DockTab.Cards, tab)
        }

    @Test
    fun aTabLeavesWithWhatItOpened() =
        withScanner(ScoreKey, GameKey).run {
            assertTrue(show(DockTab.Scanner))
            assertOver(AboutKey)
        }

    @Test
    fun aPlaceOfTheDockWithoutAScreenOpensNothing() =
        stack(card).run {
            assertFalse(show(DockTab.Tutorial))
            assertOver(card)
        }
}
