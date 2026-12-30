package dev.nycocado.atlas

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.scoring.SavedGame
import dev.nycocado.atlas.ui.component.pointsText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The Piles step and the trait picker. Names, face values and rules from assets/doomlings/classic/cards.json: Antlers is red
// and worth 3, Sentience red and 2, and Ice Age takes 1 for each red trait.
@HiltAndroidTest
class PilesStepTest : ScoreBehaviorTest() {
    private fun string(
        @StringRes id: Int,
        vararg args: Any,
    ) = context.getString(id, *args)

    // A control by what it says, whether shown or only spoken.
    private fun control(says: String) =
        compose.onNode(hasClickAction() and (hasText(says) or hasContentDescription(says)))

    private fun control(
        @StringRes id: Int,
    ) = control(string(id))

    private fun tab(name: String) =
        compose.onNode(
            hasContentDescription("$name, ", substring = true) and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )

    private fun SemanticsNodeInteraction.said() =
        fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()

    private fun assertScore(
        name: String,
        points: Int,
    ) = assertTrue(
        tab(name).said(),
        ", ${context.resources.pointsText(points)}" in tab(name).said(),
    )

    private fun toThePiles() = button(R.string.step_piles).performClick()

    // Ana and Bruno, after Ice Age, Grey Goo and the last catastrophe.
    private fun openThePiles(last: String = "The Big One") =
        openScore().also {
            startGame()
            addPlayer("Ana", R.string.gene_pool_blue)
            addPlayer("Bruno", R.string.gene_pool_pink)
            listOf("Ice Age", "Grey Goo", last).forEachIndexed { n, name -> pickCatastrophe(n + 1, name) }
            toThePiles()
        }

    private fun openTraits() = control(R.string.add_traits).performScrollTo().performClick()

    private fun find(name: String): SemanticsNodeInteraction {
        compose.onNode(hasSetTextAction()).run {
            performTextClearance()
            performTextInput(name)
        }
        return card(name)
    }

    private fun done(traits: Int) =
        control(context.resources.getQuantityString(R.plurals.done_traits, traits, traits)).performClick()

    private fun build(vararg names: String) {
        openTraits()
        names.forEach { find(it).performClick() }
        done(names.size)
    }

    private fun assertPile(size: Int) =
        shown(
            if (size == 0) {
                string(R.string.empty_pile)
            } else {
                context.resources.getQuantityString(R.plurals.traits_in_pile, size, size)
            },
        ).assertExists()

    private fun SemanticsNodeInteraction.actions() =
        fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    private fun SemanticsNodeInteraction.seeDetails() {
        val action = actions().single { it.label == string(R.string.card_details) }
        compose.runOnIdle { action.action() }
    }

    // Scrolled out from under the button that ends the page too.
    private fun SemanticsNodeInteraction.reach() =
        apply {
            performScrollTo()
            compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 400f) }
            compose.waitForIdle()
        }

    private val sheet get() = button(R.string.close_details)

    // The pile

    @Test
    fun aPileIsBuiltThroughTheSearch() {
        openThePiles()
        assertPile(0)
        assertAccessible()

        build("Antlers", "Sentience")

        assertPile(2)
        card("Antlers").assertExists()
        assertAccessible()
    }

    @Test
    fun aSecondTapInThePickerTakesTheTraitBackOut() {
        openThePiles()
        openTraits()
        find("Antlers").performClick()
        control(context.resources.getQuantityString(R.plurals.done_traits, 1, 1)).assertExists()
        assertAccessible()

        card("Antlers").performClick()

        done(0)
        assertPile(0)
    }

    @Test
    fun theScoreFollowsThePile() {
        openThePiles()
        assertTrue(string(R.string.no_score_yet) in tab("Ana").said())

        build("Antlers", "Sentience")
        // 3 and 2, and The Big One takes 2 for each of the three colors the pile has none of.
        assertScore("Ana", 5 - 2 * 3)
        control(R.string.color_red).reach().performClick()

        // Sentience gives 1 for each of the two red traits.
        assertScore("Ana", 5 - 2 * 3 + 2)
        control(R.string.point_more).reach().performClick()
        assertScore("Ana", 5 - 2 * 3 + 3)
    }

    @Test
    fun aTraitWithAnotherPlayerCanOnlyBeSeen() {
        openThePiles()
        build("Antlers")
        tab("Bruno").performClick()
        openTraits()

        val antlers = find("Antlers")
        assertTrue(antlers.actions().any { it.label == string(R.string.card_details) })
        antlers.performTouchInput {
            down(center)
            up()
        }
        sheet.assertDoesNotExist()
        antlers.performTouchInput { longClick() }

        text(R.string.in_pile_of, "Ana").assertIsDisplayed()
        control(R.string.add_to_pile).assertDoesNotExist()
        assertAccessible()
    }

    private fun text(
        @StringRes id: Int,
        vararg args: Any,
    ) = shown(string(id, *args))

    @Test
    fun aTraitLeavesThePileFromItsSheet() {
        openThePiles()
        build("Antlers", "Sentience")

        card("Sentience").reach().performClick()
        text(R.string.color_question_leaves, "Sentience").assertIsDisplayed()
        assertAccessible()
        control(R.string.remove_from_pile).performClick()

        assertPile(1)
        sheet.assertDoesNotExist()
        text(R.string.ask_color, "Sentience").assertDoesNotExist()
    }

    // Six cards share the name.
    @Test
    fun aClosedCardGroupSaysHowManyOfItsCardsAreInUse() {
        openThePiles()
        openTraits()
        compose.onNode(hasSetTextAction()).performTextInput("Kidney")
        compose.onNode(collapsedStack("Kidney", 6)).performClick()
        compose.onAllNodes(described("Kidney, Red", substring = true)).onFirst().performClick()
        compose
            .onNode(
                described(
                    context.resources.getQuantityString(R.plurals.card_group_open, 6, "Kidney", 6),
                    substring = true,
                ),
            ).performClick()

        val used = "${context.resources.getQuantityString(
            R.plurals.card_group_collapsed,
            6,
            "Kidney",
            6,
        )}, 1 of 6 in use"
        compose.onNode(described(used)).assertExists()
        assertAccessible()
    }

    // With TalkBack

    @Test
    fun talkBackGetsToTheCardsOfThePickerAndToDone() {
        turnTalkBackOn()
        openThePiles()
        openTraits()

        fun search(name: String) =
            compose.onNode(hasSetTextAction()).run {
                performTextClearance()
                performTextInput(name)
            }

        search("Antlers")
        val done = control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0))
        listOf(card("Antlers"), done, shown(string(R.string.hold_for_details))).forEach {
            assertTrue(it.fetchSemanticsNode().getsToTalkBack())
        }
        assertAccessible()

        card("Antlers").performClick()
        // What it says meanwhile covers nothing either.
        assertTrue(card("Antlers").fetchSemanticsNode().getsToTalkBack())
    }

    // On a phone on its side

    @Test
    fun doneIsInTheMiddleOfAPhoneOnItsSide() {
        openThePiles()
        openTraits()
        RuntimeEnvironment.setQualifiers("w891dp-h411dp-land-xxhdpi")
        compose.waitForIdle()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()

        val done = control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).place()
        val window = compose.onAllNodes(isRoot()).onFirst().place()

        assertEquals(window.center.x, done.center.x, 1f)
    }

    // Holding a card

    private fun holdingOnlyShows(open: SemanticsNodeInteraction.() -> Unit) {
        openThePiles()
        openTraits()

        find("Antlers").open()

        control(R.string.add_to_pile).assertIsDisplayed()
        assertAccessible()
        sheet.performClick()
        done(0)
        assertPile(0)
    }

    @Test
    fun holdingACardInThePickerShowsItWithoutAddingIt() = holdingOnlyShows { performTouchInput { longClick() } }

    @Test
    fun itsActionShowsItToo() = holdingOnlyShows { seeDetails() }

    @After
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun holdingEnterShowsItToo() {
        // With a finger on the screen nothing takes the focus.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        holdingOnlyShows {
            requestFocus()
            assertIsFocused()
            performKeyInput { keyDown(Key.Enter) }
            compose.mainClock.advanceTimeBy(1_000)
            sheet.letGoOfEnter()
        }
    }

    @Test
    fun holdingEnterShowsACatastropheToChooseToo() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        openThePiles()
        build("Prepper")
        val option = compose.onNode(isSelectable() and hasText("Grey Goo")).reach()

        option.requestFocus()
        option.performKeyInput { keyDown(Key.Enter) }
        compose.mainClock.advanceTimeBy(1_000)
        sheet.letGoOfEnter()

        control(R.string.choose).assertIsDisplayed()
        option.assertIsNotSelected()
        // Enter works as ever from there.
        sheet.performKeyInput { pressKey(Key.Enter) }
        sheet.assertDoesNotExist()
    }

    @Test
    fun holdingAClosedCardGroupDoesNothing() {
        openThePiles()
        openTraits()
        compose.onNode(hasSetTextAction()).performTextInput("Kidney")
        val group = compose.onNode(collapsedStack("Kidney", 6))

        group.performTouchInput { longClick() }

        group.assertExists()
        assertEquals(emptyList<Any>(), group.actions())
        val node = group.fetchSemanticsNode()
        val provider = (node.root as ViewRootForTest).view.accessibilityNodeProvider
        val forTalkBack = provider.createAccessibilityNodeInfo(node.id)!!
        assertFalse(AccessibilityAction.ACTION_LONG_CLICK in forTalkBack.actionList)
        sheet.assertDoesNotExist()
        group.performClick()
        group.assertDoesNotExist()
    }

    @Test
    fun norDoesHoldingEnterOnOne() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        openThePiles()
        openTraits()
        compose.onNode(hasSetTextAction()).performTextInput("Kidney")
        val group = compose.onNode(collapsedStack("Kidney", 6))
        group.requestFocus()

        group.performKeyInput { keyDown(Key.Enter) }
        compose.mainClock.advanceTimeBy(1_000)
        group.performKeyInput { keyUp(Key.Enter) }

        group.assertExists()
        group.performSemanticsAction(SemanticsActions.OnClick)
        group.assertDoesNotExist()
    }

    // The list takes the finger from the card, however long it stays down.
    @Test
    fun aFingerThatScrollsOpensNothing() {
        openThePiles()
        openTraits()

        compose.onNode(scrollingList).performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -40f), delayMillis = 20) }
            advanceEventTime(2_000)
            up()
        }

        sheet.assertDoesNotExist()
        done(0)
        assertPile(0)
    }

    @Test
    fun theSheetsButtonAddsTheCard() {
        openThePiles()
        openTraits()
        find("Antlers").performTouchInput { longClick() }

        control(R.string.add_to_pile).performClick()

        sheet.assertDoesNotExist()
        done(1)
        assertPile(1)
    }

    @Test
    fun holdingAPreppersCatastropheShowsItWithoutChoosingIt() {
        openThePiles()
        build("Prepper")
        val option = compose.onNode(isSelectable() and (hasText("Grey Goo") or hasContentDescription("Grey Goo")))
        option.reach().assertIsNotSelected()

        option.performTouchInput { longClick() }

        text(R.string.only_worlds_end_counts).assertExists()
        sheet.performClick()
        option.assertIsNotSelected()

        option.performTouchInput { longClick() }
        control(R.string.choose).performClick()

        option.assertIsSelected()
        option.performTouchInput { longClick() }
        text(R.string.already_chosen).assertExists()
        control(R.string.choose).assertDoesNotExist()
    }

    @Test
    fun theSmallCardOfAQuestionShowsWhatItDoes() {
        openThePiles()
        build("Sentience")
        text(R.string.ask_color, "Sentience").reach()

        compose.onNode(described("Sentience")).performClick()

        sheet.assertExists()
        control(R.string.remove_from_pile).assertDoesNotExist()
    }

    // The questions

    @Test
    fun theHandAndTheGenePoolSizeAreAskedOnlyForACardThatNeedsThem() {
        openThePiles()
        val size = text(R.string.gene_pool_size)
        val hand = text(R.string.empty_hand)
        build("Antlers")
        size.assertDoesNotExist()
        hand.assertDoesNotExist()
        text(R.string.what_cards_ask).assertDoesNotExist()

        openTraits()
        find("Altruistic").performClick()
        done(2)
        size.assertExists()
        hand.assertDoesNotExist()

        openTraits()
        find("Fortunate").performClick()
        done(3)
        hand.assertExists()
    }

    @Test
    fun eachChoiceIsAskedOnlyWithItsCard() {
        openThePiles("Deus Ex Machina")
        val questions =
            mapOf(
                "Sentience" to R.string.ask_color,
                "Viral" to R.string.ask_color,
                "Faith" to R.string.ask_color_change,
                "Prepper" to R.string.ask_worlds_end,
                "Denial" to R.string.ask_ignored,
            )
        build("Antlers")
        questions.forEach { (name, question) -> text(question, name).assertDoesNotExist() }
        // Of the last catastrophe, for every player.
        text(R.string.ask_drawn, "Ana").assertExists()

        openTraits()
        questions.keys.forEach { find(it).performClick() }
        done(1 + questions.size)

        questions.forEach { (name, question) -> text(question, name).assertExists() }
        assertAccessible()
    }

    @Test
    fun aHandIsFilledAndEmptied() {
        openThePiles()
        build("Fortunate")
        control(R.string.add_hand_cards).reach().performClick()
        find("Antlers").performClick()
        control(context.resources.getQuantityString(R.plurals.done_cards, 1, 1)).performClick()
        shown(context.resources.getQuantityString(R.plurals.hand_cards, 1, 1)).assertExists()

        card("Antlers").reach().performClick()
        control(R.string.remove_from_hand).performClick()

        text(R.string.empty_hand).assertExists()
    }

    @Test
    fun aDrawnTraitIsPickedOnce() {
        openThePiles("Deus Ex Machina")
        build("Antlers")
        control(R.string.choose_trait).reach().performClick()

        find("Flight").performClick()

        button(R.string.step_piles).assertIsSelected()
        card("Flight").performScrollTo().assertIsDisplayed()
        // Antlers and Flight.
        assertScore("Ana", 3 + 2)
    }

    private fun answer(
        @StringRes id: Int,
    ) = compose.onAllNodes(isSelectable() and (hasText(string(id)) or hasContentDescription(string(id))))

    // Its answer left with it.
    @Test
    fun faithTakenOutAndPutBackChangesNoColor() {
        openThePiles()
        build("Faith")
        answer(R.string.color_changed).onFirst().reach().performClick()
        answer(R.string.color_red).onFirst().reach().performClick()
        answer(R.string.color_blue).onLast().reach().performClick()
        assertTrue(gameFile.readText(), "colorChange" in gameFile.readText())
        openTraits()
        find("Faith").performClick()
        find("Faith").performClick()

        done(1)

        answer(R.string.color_kept).onFirst().assertIsSelected()
        answer(R.string.color_red).assertCountEquals(0)
    }

    // The game doesn't keep half of a change, and the question does.
    @Test
    fun aChangeWithoutItsSecondColorIsThereAfterThePicker() {
        openThePiles()
        build("Faith")
        answer(R.string.color_changed).onFirst().reach().performClick()
        answer(R.string.color_red).onFirst().reach().performClick()

        openTraits()
        done(1)

        answer(R.string.color_changed).onFirst().assertIsSelected()
        answer(R.string.color_red).onFirst().assertIsSelected()
    }

    // A finger lets go of a color after another one has opened the picker: the game doesn't take it, so neither does the question.
    private fun aColorLetGoLate(gap: Long) {
        openThePiles()
        build("Faith")

        fun tap(colors: SemanticsNodeInteraction) {
            colors.performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }
        tap(answer(R.string.color_changed).onFirst())
        tap(answer(R.string.color_red).onFirst())
        tap(answer(R.string.color_blue).onLast())
        val add = control(R.string.add_traits).middle()
        // The part of it above the button for the next player.
        val blue =
            answer(R.string.color_blue).onFirst().fetchSemanticsNode().boundsInRoot.let {
                Offset(it.center.x, (it.top + next.place().top) / 2)
            }

        compose.mainClock.autoAdvance = false
        touch { down(0, blue) }
        compose.mainClock.advanceTimeBy(100)
        touch {
            down(1, add)
            advanceEventTime(30)
            up(1)
        }
        compose.mainClock.advanceTimeBy(gap)
        touch { up(0) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        done(1)

        answer(R.string.color_red).onFirst().assertIsSelected()
        answer(R.string.color_blue).onLast().assertIsSelected()
    }

    @Test
    fun aColorLetGoAsThePickerOpensChangesNothing() = aColorLetGoLate(gap = 20)

    @Test
    fun norDoesOneLetGoLater() = aColorLetGoLate(gap = 150)

    // Double taps

    private fun touch(act: TouchInjectionScope.() -> Unit) =
        compose.onAllNodes(isRoot()).onFirst().performTouchInput(act)

    private fun SemanticsNodeInteraction.middle() = fetchSemanticsNode().boundsInRoot.center

    private val next get() = control(string(R.string.next_player, "Bruno"))

    private fun skipsNoOne(apart: Long) {
        openThePiles()
        openScoreOfThree()

        next.tapTwice(apart)

        tab("Bruno").assertIsSelected()
        // Only for a moment.
        compose.mainClock.advanceTimeBy(300)
        control(string(R.string.next_player, "Carla")).tapTwice(apart)
        tab("Carla").assertIsSelected()
    }

    // Carla joins Ana and Bruno.
    private fun openScoreOfThree() {
        button(R.string.step_match).performClick()
        addPlayer("Carla", R.string.gene_pool_green)
        toThePiles()
    }

    @Test
    fun aDoubleTapOnTheNextPlayerSkipsNoOne() = skipsNoOne(apart = 60)

    @Test
    fun norDoesASlowOne() = skipsNoOne(apart = 260)

    @Test
    fun aDoubleTapThatBuildsThePilesSkipsNoOne() {
        openThePiles()
        button(R.string.step_match).performClick()

        control(R.string.build_piles).tapTwice(apart = 200)

        tab("Ana").assertIsSelected()
    }

    @Test
    fun aDoubleTapOnDoneSkipsNoOne() {
        openThePiles()
        openTraits()

        control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).tapTwice(apart = 150)

        tab("Ana").assertIsSelected()
    }

    // The picker leaves at the first tap, and the second falls on the page.
    @Test
    fun aDoubleTapOnTheDrawnTraitOnlyPicksIt() {
        openThePiles("Deus Ex Machina")
        build("Antlers")
        val onNext = next.middle()
        control(R.string.choose_trait).reach().performClick()
        compose.waitForIdle()
        // Where the button for the next player is, on one of the two columns of cards.
        val at = Offset(onNext.x / 2, onNext.y)

        compose.mainClock.autoAdvance = false
        repeat(2) {
            touch {
                down(at)
                advanceEventTime(30)
                up()
            }
            compose.mainClock.advanceTimeBy(150)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        tab("Ana").assertIsSelected()
        control(R.string.choose_trait).assertDoesNotExist()
        sheet.assertDoesNotExist()
    }

    // Without animations the sheet is gone in a frame.
    @Test
    fun aDoubleTapInASheetOnlyChoosesTheDrawnTrait() {
        openThePiles("Deus Ex Machina")
        build("Antlers")
        control(R.string.choose_trait).reach().performClick()
        find("Fear")
        animations.scaleFactor = 0f
        card("Fear").performTouchInput { longClick() }

        control(R.string.choose).tapTwiceInASheet()

        tab("Ana").assertIsSelected()
        control(R.string.choose_trait).assertDoesNotExist()
    }

    @Test
    fun aDoubleTapThatClosesASheetTouchesNothingBehindIt() {
        openThePiles()
        openTraits()
        animations.scaleFactor = 0f
        card("Antlers").performTouchInput { longClick() }

        // Its middle is over the space between the two columns of cards.
        sheet.tapTwiceInASheet(x = 0.1f)

        sheet.assertDoesNotExist()
        done(0)
    }

    // On the darkened area above the sheet, over a card of the picker.
    private fun closeTheSheetOver(
        name: String,
        thenOn: String,
    ) {
        openThePiles()
        openTraits()
        val first = card(name).middle()
        val second = card(thenOn).middle()
        animations.scaleFactor = 0f
        card("Antlers").performTouchInput { longClick() }
        assertTrue(first.y < sheet.fetchSemanticsNode().boundsInRoot.top)

        tapTwiceOverASheet(first, second)
    }

    @Test
    fun aDoubleTapOutsideASheetOnlyClosesIt() {
        closeTheSheetOver("Altruistic", thenOn = "Altruistic")

        done(0)
    }

    @Test
    fun aTapOnAnotherCardRightAfterTheSheetCounts() {
        closeTheSheetOver("Altruistic", thenOn = "Antlers")

        done(1)
    }

    // A swipe that starts on a button over the page's end

    private fun scrolledBy() =
        compose
            .onNode(scrollingList)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    // Slow, so that it only goes as far as the finger, and with its last frames still.
    private fun swipeUpFrom(at: Offset) {
        touch {
            down(at)
            repeat(20) { moveBy(Offset(0f, -30f), delayMillis = 16) }
            repeat(10) { moveBy(Offset.Zero, delayMillis = 16) }
            up()
        }
        compose.waitForIdle()
    }

    private fun assertScrollsFrom(at: () -> Offset) {
        swipeUpFrom(Offset(at().x, 1500f))
        val asAnywhere = scrolledBy()
        assertTrue("$asAnywhere", asAnywhere > 0f)
        button(R.string.back).assertIsNotDisplayed()
        touch { swipeDown(startY = 900f, endY = 2300f) }
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        compose.waitForIdle()
        touch { swipeDown(startY = 900f, endY = 2300f) }
        compose.waitForIdle()
        button(R.string.back).assertIsDisplayed()

        swipeUpFrom(at())

        assertEquals(asAnywhere, scrolledBy(), 1f)
        button(R.string.back).assertIsNotDisplayed()
    }

    @Test
    fun aSwipeFromTheNextButtonScrollsThePage() {
        openThePiles()
        buildWithOneMissing()

        assertScrollsFrom { next.middle() }

        tab("Ana").assertIsSelected()
    }

    @Test
    fun soDoesOneFromTheButtonToAMissingAnswer() {
        openThePiles()
        buildWithOneMissing()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()
        val before = scrolledBy()

        val from = missingColor.middle()
        touch {
            down(from)
            repeat(20) { moveBy(Offset(0f, 15f), delayMillis = 16) }
            repeat(10) { moveBy(Offset.Zero, delayMillis = 16) }
            up()
        }
        compose.waitForIdle()

        assertTrue("$before to ${scrolledBy()}", scrolledBy() in before - 300f..before - 100f)
    }

    @Test
    fun soDoesOneFromDone() {
        openThePiles()
        openTraits()
        val onDone = control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).middle()

        swipeUpFrom(onDone)

        button(R.string.back).assertIsNotDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
        done(0)
    }

    @Test
    fun aFlingFromTheNextButtonGoesOn() {
        openThePiles()
        buildWithOneMissing()
        val from = next.middle()

        touch {
            down(from)
            repeat(6) { moveBy(Offset(0f, -60f), delayMillis = 8) }
            up()
        }
        compose.waitForIdle()

        // Past the 360 px of the finger.
        assertTrue("${scrolledBy()}", scrolledBy() > 500f)
        tab("Ana").assertIsSelected()
    }

    // It leaves once what it leads to is in sight, before the page stops.
    @Test
    fun aFlingFromTheButtonToAMissingAnswerOutlivesIt() {
        openThePiles()
        build(
            "Sentience",
            "Antlers",
            "Fear",
            "Immunity",
            "Heat Vision",
            "Flight",
            "Scutes",
            "Appealing",
            "Faith",
            "Denial",
        )

        fun flingFrom(at: Offset): Float {
            touch {
                down(at)
                repeat(12) { moveBy(Offset(0f, -40f), delayMillis = 8) }
                up()
            }
            compose.waitForIdle()
            return scrolledBy()
        }
        val onIt = missingColor.middle()
        val asAnywhere = flingFrom(Offset(onIt.x, 1500f))
        missingColor.assertDoesNotExist()
        touch { swipeDown(startY = 900f, endY = 2300f) }
        compose.waitForIdle()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        compose.waitForIdle()
        touch { swipeDown(startY = 900f, endY = 2300f) }
        compose.waitForIdle()
        assertEquals(0f, scrolledBy())

        assertEquals(asAnywhere, flingFrom(missingColor.middle()), 30f)
    }

    // The page moves on by itself, and the button doesn't.
    @Test
    fun aTapOnNextCountsWhileThePageStillMoves() {
        openThePiles()
        buildWithOneMissing()
        val onNext = next.middle()
        compose.mainClock.autoAdvance = false
        touch {
            down(Offset(onNext.x, 1800f))
            repeat(6) { moveBy(Offset(0f, -60f), delayMillis = 8) }
            up()
        }
        compose.mainClock.advanceTimeBy(100)
        val moving = scrolledBy()
        compose.mainClock.advanceTimeBy(50)
        assertTrue(scrolledBy() > moving)

        touch { click(onNext) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        tab("Bruno").assertIsSelected()
    }

    // Until the page has something of these there, out of sight under the foot.
    private fun hideOneUnder(
        spot: Offset,
        hidden: SemanticsMatcher,
    ) {
        fun isThere() = compose.onAllNodes(hidden).fetchSemanticsNodes().any { spot in it.boundsInRoot }
        repeat(20) {
            if (isThere()) return
            compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 40f) }
            compose.waitForIdle()
        }
        error("nothing there")
    }

    private fun takesNoCardFrom(spot: (done: Rect) -> Offset) {
        openThePiles()
        openTraits()
        val at = spot(control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).place())
        hideOneUnder(at, SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
        assertAccessible()

        touch { longClick(at) }
        sheet.assertDoesNotExist()
        touch { click(at) }
        done(0)
    }

    @Test
    fun noCardIsTakenFromUnderDone() = takesNoCardFrom { Offset(it.left + 200f, it.bottom + 20f) }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi")
    fun norFromUnderDoneOnATablet() = takesNoCardFrom { Offset(it.left + 200f, it.bottom + 20f) }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi")
    fun norFromBesideIt() = takesNoCardFrom { Offset(it.left / 2, it.center.y) }

    @Test
    @Config(qualifiers = "w411dp-h640dp-xxhdpi")
    fun aTapUnderNextOpensNoCard() {
        openThePiles()
        // Rows enough to go under it.
        val names =
            listOf(
                "Antlers",
                "Fear",
                "Immunity",
                "Flight",
                "Scutes",
                "Appealing",
                "Denial",
                "Bark",
                "Big Ears",
                "Gills",
                "Fangs",
            )
        build(*names.toTypedArray())
        val button = next.place()
        val at = Offset(button.left + 100f, button.bottom + 20f)
        hideOneUnder(at, SemanticsMatcher("a card of the pile") { node -> names.any { cardNamed(it).matches(node) } })

        touch { click(at) }
        compose.waitForIdle()

        sheet.assertDoesNotExist()
        tab("Ana").assertIsSelected()
    }

    @Test
    fun aSwipeFromUnderTheNextButtonScrollsThePage() {
        openThePiles()
        buildWithOneMissing()

        assertScrollsFrom { next.place().run { Offset(center.x, bottom + 20f) } }
    }

    // As the arrows do.
    @Test
    fun thePageKeysOnNextOnlyMoveTheFocus() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        openThePiles()
        buildWithOneMissing()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 200f) }
        compose.waitForIdle()
        next.requestFocus()
        compose.waitForIdle()
        val before = scrolledBy()

        next.performKeyInput { pressKey(Key.PageDown) }
        compose.waitForIdle()
        next.assertIsFocused()
        assertEquals(before, scrolledBy())

        fun focusedAfter(key: Key): Pair<Rect, Float> {
            next.requestFocus()
            next.performKeyInput { pressKey(key) }
            compose.waitForIdle()
            return compose.onNode(isFocused()).fetchSemanticsNode().boundsInRoot to scrolledBy()
        }
        assertEquals(focusedAfter(Key.DirectionUp), focusedAfter(Key.PageUp))
        next.assertIsNotFocused()
    }

    // The page still shows there.
    @Test
    fun aTapGetsToWhatShowsRightAboveDone() {
        openThePiles()
        openTraits()
        val button = control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).place()
        // A card's row under the end of the page.
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100f) }

        touch { click(Offset(button.left + 200f, button.top - 15f)) }

        done(1)
    }

    // A picker on its way out

    @Test
    fun aCardHeldAsThePickerLeavesOpensNoSheet() {
        openThePiles()
        openTraits()
        val card = find("Antlers").middle()
        val done = control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).middle()
        compose.mainClock.autoAdvance = false
        touch { down(0, card) }
        compose.mainClock.advanceTimeBy(300)

        touch {
            down(1, done)
            advanceEventTime(30)
            up(1)
        }

        repeat(20) {
            compose.mainClock.advanceTimeBy(32)
            control(R.string.add_to_pile).assertDoesNotExist()
        }
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun aTraitTappedAsThePickerLeavesIsNotSaidToBeAdded() {
        openThePiles()
        openTraits()
        val card = find("Antlers").middle()
        val done = control(context.resources.getQuantityString(R.plurals.done_traits, 0, 0)).middle()
        compose.mainClock.autoAdvance = false
        touch { down(0, card) }
        compose.mainClock.advanceTimeBy(50)
        touch {
            down(1, done)
            advanceEventTime(30)
            up(1)
        }
        compose.mainClock.advanceTimeBy(50)

        touch { up(0) }

        repeat(6) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNode(hasText(string(R.string.trait_added, "Antlers"))).assertDoesNotExist()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertPile(0)
    }

    // The manual adjustment

    private fun held(): Int {
        val more = control(R.string.point_more).reach()
        compose.mainClock.autoAdvance = false
        more.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_500)
        return shownAdjustment()
    }

    private fun shownAdjustment() =
        compose
            .onNode(described(string(R.string.manual_adjustment), substring = true))
            .said()
            .filter(Char::isDigit)
            .toInt()

    @Test
    fun theAdjustmentIsKeptOnceTheButtonIsLetGo() {
        openThePiles()

        assertTrue(held() > 5)

        assertEquals(0, savedAdjustment())
        control(R.string.point_more).performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue(savedAdjustment() > 5)
        assertEquals(shownAdjustment(), savedAdjustment())
    }

    @Test
    fun theAdjustmentIsKeptWhenTheAppStopsUnderTheFinger() {
        val scenario = openThePiles()

        val points = held()
        scenario.moveToState(Lifecycle.State.CREATED)

        assertEquals(points, savedAdjustment())
        compose.mainClock.autoAdvance = true
    }

    // Both before the page has the first.
    @Test
    fun aPointMoreAndOneLessInAFrameChangeNothing() {
        val scenario = openThePiles()
        val more = control(R.string.point_more).reach().middle()
        val less = control(R.string.point_less).middle()

        // Straight to the window, as each touch of a test's own waits for a frame.
        scenario.onActivity { activity ->
            listOf(more, less).forEach { at ->
                listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                    val now = SystemClock.uptimeMillis()
                    val event = MotionEvent.obtain(now, now, it, at.x, at.y, 0)
                    event.source = InputDevice.SOURCE_TOUCHSCREEN
                    activity.window.decorView.dispatchTouchEvent(event)
                    event.recycle()
                }
            }
        }
        compose.waitForIdle()

        assertEquals(0, shownAdjustment())
        assertEquals(0, savedAdjustment())
    }

    private fun savedAdjustment() =
        SavedGame
            .decode(gameFile.readText())!!
            .players
            .first()
            .manualAdjustment

    // What is missing

    @Test
    fun aMissingAnswerShowsOnItsFieldAndOnItsPlayer() {
        openThePiles()
        build("Sentience")
        val missing =
            compose.onNode(
                hasText(string(R.string.ask_color, "Sentience")) and
                    hasStateDescription(string(R.string.answer_missing)),
            )
        missing.assertExists()
        assertTrue(string(R.string.something_missing) in tab("Ana").said())

        control(R.string.color_red).reach().performClick()

        missing.assertDoesNotExist()
        assertTrue(string(R.string.something_missing) !in tab("Ana").said())
    }

    @Test
    fun theButtonLeadsToTheMissingAnswer() {
        openThePiles()
        build("Sentience", "Antlers", "Fear", "Immunity", "Heat Vision", "Flight", "Scutes", "Appealing")
        val question = text(R.string.ask_color, "Sentience")
        val way = control(string(R.string.one_missing, string(R.string.missing_color, "Sentience")))
        way.assertIsDisplayed()
        assertAccessible()

        way.performClick()

        question.assertIsDisplayed()
        question.assertIsFocused()
        way.assertDoesNotExist()
    }

    private val missingColor get() =
        control(string(R.string.one_missing, string(R.string.missing_color, "Sentience")))

    private fun SemanticsNodeInteraction.place() = fetchSemanticsNode().boundsInRoot

    // The first question is the only one without its answer.
    private fun buildWithOneMissing() = build("Sentience", "Faith", "Denial", "Fortunate")

    private fun theEndIsClearOfTheButton(turn: () -> Unit = {}) {
        openThePiles()
        turn()
        buildWithOneMissing()

        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.waitForIdle()

        val way = missingColor.assertIsDisplayed().place()
        listOf(R.string.point_less, R.string.point_more).forEach {
            assertTrue("$way", control(it).place().bottom <= way.top)
        }
        assertAccessible()
    }

    @Test
    fun theEndOfThePageIsClearOfTheButtonToAMissingAnswer() = theEndIsClearOfTheButton()

    @Test
    fun soIsItInLargeText() =
        theEndIsClearOfTheButton {
            RuntimeEnvironment.setQualifiers("w360dp-h800dp-xxhdpi")
            RuntimeEnvironment.setFontScale(2f)
        }

    @Test
    @Config(qualifiers = "w1280dp-h600dp-land-xhdpi")
    fun soIsItInTwoColumns() = theEndIsClearOfTheButton()

    // It ends the second column, and the other button comes over it.
    @Test
    @Config(qualifiers = "w1280dp-h500dp-land-xhdpi")
    fun theNextButtonStaysStillAsTheOneToAMissingAnswerComes() {
        openThePiles()
        build(
            "Sentience",
            "Antlers",
            "Fear",
            "Immunity",
            "Heat Vision",
            "Flight",
            "Scutes",
            "Appealing",
            "Echolocation",
        )
        val place = next.place()

        repeat(12) {
            compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 40f) }
            compose.waitForIdle()
            assertEquals("after ${it + 1} scrolls", place, next.place())
        }

        missingColor.assertIsDisplayed()
    }

    @Test
    fun aCardOfTheHandWithTheFocusIsClearOfTheButtons() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        openThePiles()
        RuntimeEnvironment.setQualifiers("w360dp-h640dp-xxhdpi")
        buildWithOneMissing()
        control(R.string.add_hand_cards).reach().performClick()
        find("Antlers").performClick()
        control(context.resources.getQuantityString(R.plurals.done_cards, 1, 1)).performClick()
        compose.onNode(scrollingList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        compose.waitForIdle()

        val card = card("Antlers")
        card.requestFocus()
        compose.waitForIdle()

        card.assertIsFocused()
        assertTrue(card.place().bottom < missingColor.assertIsDisplayed().place().top)
    }

    @Test
    fun aMissingAnswerDoesntStopThePlayer() {
        openThePiles()
        build("Sentience")

        control(string(R.string.next_player, "Bruno")).performClick()

        tab("Bruno").assertIsSelected()
        assertPile(0)
    }

    // No score

    @Test
    fun withoutItsCatastrophesAGameSaysWhyItHasNoScore() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_pink)
        toThePiles()

        shown(context.resources.getQuantityString(R.plurals.no_score_catastrophes, 3, 3)).assertIsDisplayed()
        build("Antlers")
        assertTrue(string(R.string.no_score_yet) in tab("Ana").said())
        control(R.string.back_to_match).reach().performClick()

        slot(1).assertExists()
    }

    // Android closing the app

    @Test
    fun theStepComesBackAsItWas() {
        val scenario = openThePiles()
        tab("Bruno").performClick()
        build("Antlers", "Sentience")
        control(R.string.color_red).reach().performClick()
        control(R.string.point_less).reach().performClick()
        val said = tab("Bruno").said()

        killAndRestore(scenario)

        tab("Bruno").assertIsSelected()
        assertEquals(said, tab("Bruno").said())
        assertPile(2)
        control(R.string.color_red).assertIsSelected()
    }

    // Its header has the steps and the players only once the cards load, and a page laid out before them is taller.
    @Test
    fun thePageComesBackAtItsPlace() {
        val scenario = openThePiles()
        build("Sentience", "Viral", "Faith")
        compose.onNode(scrollingList).performTouchInput { repeat(4) { swipeUp() } }
        val place = control(R.string.point_more).assertIsDisplayed().getBoundsInRoot()

        killAndRestore(scenario)

        assertEquals(place, control(R.string.point_more).getBoundsInRoot())
    }

    @Test
    fun anOpenSheetComesBack() {
        val scenario = openThePiles()
        openTraits()
        find("Antlers").performTouchInput { longClick() }

        killAndRestore(scenario)

        control(R.string.add_to_pile).assertExists()
    }

    // The small window

    @Test
    fun inLargeTextInANarrowWindowEveryAnswerIsInReach() {
        openThePiles()
        RuntimeEnvironment.setQualifiers("w320dp-h640dp-xxhdpi")
        RuntimeEnvironment.setFontScale(2f)
        build("Sentience")

        control(R.string.color_red).reach().performClick()

        control(R.string.color_red).assertIsSelected()
        assertAccessible()
    }
}
