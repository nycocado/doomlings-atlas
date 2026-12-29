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
    private val cited = CardKey("c", depth = 1)

    private fun phone(vararg keys: NavKey) = BackStack(NavBackStack(CompendiumKey, *keys)) { false }

    private fun wide(vararg keys: NavKey) = BackStack(NavBackStack(CompendiumKey, *keys)) { true }

    private fun BackStack.assertOver(vararg keys: NavKey) = assertEquals(listOf(CompendiumKey, *keys), this.keys)

    @Test
    fun theScreenOnTopOpensAnother() =
        phone().run {
            open(CompendiumKey, card)
            assertOver(card)
        }

    @Test
    fun aCoveredScreenOpensNothing() =
        phone(ScoreKey, GameKey, CatastropheKey(0)).run {
            open(GameKey, CatastropheKey(1))
            open(ScoreKey, GameKey)
            open(CompendiumKey, card)
            assertOver(ScoreKey, GameKey, CatastropheKey(0))
        }

    @Test
    fun aScreenThatLeftOpensNothing() =
        phone().run {
            open(ScoreKey, GameKey)
            open(card, cited)
            assertOver()
        }

    @Test
    fun aCitedCardOpensOnceOverItsCiter() =
        phone(card).run {
            open(card, cited)
            open(card, cited.copy(opening = 1))
            assertOver(card, cited)
        }

    @Test
    fun theListUnderACardIsNotInUseOnItsOwnPane() =
        phone(card).run {
            assertFalse(inUse(CompendiumKey))
            open(CompendiumKey, other)
            assertOver(card)
        }

    @Test
    fun theListBesideACardIsInUseToo() =
        wide(card).run {
            assertTrue(inUse(CompendiumKey))
            assertTrue(inUse(card))
            assertTrue(cardBesideList)
        }

    @Test
    fun aCardOpenedFromTheListTakesThePlaceOfTheOnesBesideIt() =
        wide(card, cited).run {
            open(CompendiumKey, other)
            assertOver(other)
        }

    @Test
    fun aboutOpensFromTheListOverTheCardsBesideIt() =
        wide(card, cited).run {
            open(CompendiumKey, AboutKey)
            open(CompendiumKey, AboutKey)
            assertOver(card, cited, AboutKey)
            leave(AboutKey)
            assertOver(card, cited)
        }

    @Test
    fun aCiterIsNotInUseUnderItsCitedCardBesideTheList() =
        wide(card, cited).run {
            assertFalse(inUse(card))
            open(card, other)
            assertOver(card, cited)
        }

    @Test
    fun theListIsNotInUseUnderAScreenOverBothPanes() {
        for (over in listOf(AboutKey, ScoreKey)) {
            wide(card, over).run {
                assertFalse(inUse(CompendiumKey))
                assertFalse(inUse(card))
                assertFalse(cardBesideList)
                open(CompendiumKey, other)
                assertOver(card, over)
            }
        }
    }

    @Test
    fun aScreenLeavesOnceAndOnlyFromTheTop() =
        phone(card, cited).run {
            leave(card)
            assertOver(card, cited)
            leave(cited)
            leave(cited)
            assertOver(card)
        }

    @Test
    fun theListNeverLeaves() {
        phone().run {
            leave(CompendiumKey)
            back()
            assertOver()
        }
        wide(card).run {
            leave(CompendiumKey)
            assertOver(card)
        }
    }

    @Test
    fun backTakesTheTopAway() =
        wide(card, cited).run {
            back()
            assertOver(card)
        }

    @Test
    fun theDockChangesTabsWhateverIsOnTop() =
        phone().run {
            assertTrue(show(DockTab.Score))
            assertOver(ScoreKey)
            assertTrue(show(DockTab.Cards))
            assertOver()
        }

    @Test
    fun theTabAlreadyThereStays() =
        phone().run {
            assertFalse(show(DockTab.Cards))
            show(DockTab.Score)
            assertFalse(show(DockTab.Score))
            assertOver(ScoreKey)
        }

    @Test
    fun aTabTappedAsTheGameOpensOverItWins() {
        phone(ScoreKey, GameKey).run {
            assertTrue(show(DockTab.Cards))
            assertOver()
        }
        phone(ScoreKey, GameKey).run {
            assertTrue(show(DockTab.Score))
            assertOver(ScoreKey)
        }
    }

    @Test
    fun aTabTappedAsAScreenOpensOverTheListWins() {
        for (over in listOf(card, AboutKey)) {
            phone(over).run {
                assertTrue(show(DockTab.Cards))
                assertOver()
            }
            phone(over).run {
                assertTrue(show(DockTab.Score))
                assertOver(ScoreKey)
                show(DockTab.Cards)
                assertOver()
            }
        }
    }

    @Test
    fun aTabTappedAsAboutOpensOverBothPanesKeepsTheCardBesideTheList() {
        wide(card, AboutKey).run {
            assertTrue(show(DockTab.Cards))
            assertOver(card)
        }
        wide(card, AboutKey).run {
            assertTrue(show(DockTab.Score))
            assertOver(card, ScoreKey)
        }
    }

    @Test
    fun aCardUnderTheScoreTabIsStillThereInAWindowOfOnePane() {
        var sideBySide = true
        val stack = BackStack(NavBackStack(CompendiumKey, card)) { sideBySide }
        stack.show(DockTab.Score)

        sideBySide = false
        stack.show(DockTab.Cards)

        stack.assertOver(card)
    }

    @Test
    fun theCardBesideTheListIsThereAfterTheScoreTab() =
        wide(card).run {
            assertFalse(show(DockTab.Cards))
            show(DockTab.Score)
            assertOver(card, ScoreKey)
            show(DockTab.Cards)
            assertOver(card)
        }

    // AboutKey stands for any screen that opens cards.
    @Test
    fun aCardOfAnotherScreenIsNotBesideTheListUnderIt() {
        val fromAbout = CardKey("d", fromList = false)
        wide(card, AboutKey, fromAbout).run {
            assertFalse(cardBesideList)
            assertFalse(inUse(CompendiumKey))
            open(CompendiumKey, other)
            assertOver(card, AboutKey, fromAbout)
            leave(fromAbout)
            assertOver(card, AboutKey)
        }
    }

    @Test
    fun aTabTappedAsAnotherScreenOpensACardWinsAndKeepsTheOneBesideTheList() =
        wide(card, AboutKey, CardKey("d", fromList = false)).run {
            show(DockTab.Cards)
            assertOver(card)
        }

    // With the Scanner's place taken by a screen, as a third tab will be.
    private fun withScanner(vararg keys: NavKey) =
        BackStack(
            NavBackStack(CompendiumKey, *keys),
            screenOf = { if (it == DockTab.Scanner) AboutKey else it.screen },
        ) { true }

    @Test
    fun aTabTakesThePlaceOfTheOneThatWasThereOverTheListAndItsCard() =
        withScanner(card).run {
            show(DockTab.Score)
            assertTrue(show(DockTab.Scanner))
            assertOver(card, AboutKey)
            assertEquals(DockTab.Scanner, tab)
            assertTrue(show(DockTab.Score))
            assertOver(card, ScoreKey)
            assertEquals(DockTab.Score, tab)
            back()
            assertOver(card)
            assertEquals(DockTab.Cards, tab)
        }

    @Test
    fun aTabLeavesWithWhatItOpened() =
        withScanner(card, ScoreKey, GameKey).run {
            assertTrue(show(DockTab.Scanner))
            assertOver(card, AboutKey)
        }

    @Test
    fun aPlaceOfTheDockWithoutAScreenOpensNothing() =
        wide(card).run {
            assertFalse(show(DockTab.Tutorial))
            assertOver(card)
        }
}
