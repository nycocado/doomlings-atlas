package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.compendium.GridTopRoom
import dev.nycocado.atlas.scoring.GameContent
import dev.nycocado.atlas.scoring.GameStep
import dev.nycocado.atlas.scoring.GameStore
import dev.nycocado.atlas.scoring.MatchState
import dev.nycocado.atlas.scoring.NoActions
import dev.nycocado.atlas.scoring.NoPilesActions
import dev.nycocado.atlas.scoring.PlayerEntry
import dev.nycocado.atlas.scoring.PlayerSheet
import dev.nycocado.atlas.scoring.PlayerTable
import dev.nycocado.atlas.scoring.SavedGame
import dev.nycocado.atlas.scoring.SavedPlayer
import dev.nycocado.atlas.scoring.SixPlayers
import dev.nycocado.atlas.scoring.SlotChip
import dev.nycocado.atlas.scoring.sampleGenePool
import dev.nycocado.atlas.ui.component.TokenName
import dev.nycocado.atlas.ui.component.roomForNames
import dev.nycocado.atlas.ui.component.sharedNameSize
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.ui.theme.PlayerCard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.util.TimeZone
import kotlin.math.absoluteValue
import kotlin.math.sin
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// Room over a card for its chip.
private val CARD_TOP = 60.dp

private const val SHORT_PHONE = "w411dp-h640dp-xxhdpi"

// The first step of a game: its players and catastrophes.
@HiltAndroidTest
class MatchStepTest : ScoreBehaviorTest() {
    private val zone = TimeZone.getDefault()

    @After
    fun backToTheZone() = TimeZone.setDefault(zone)

    private fun threePlayers() {
        addPlayer("Ana", R.string.gene_pool_blue)
        addPlayer("Bruno", R.string.gene_pool_orange)
        addPlayer("Carla", R.string.gene_pool_pink)
    }

    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.game_title)))

    // The sheet

    private fun aSheetActsOnce(
        button: String,
        acted: () -> Int,
    ) {
        val node = compose.onNode(hasText(button) or described(button))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // As two presses of Enter: a finger can't reach the button while the sheet moves.
        node.performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(50)
        node.performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        assertEquals(1, acted())
    }

    private fun sheetAlone(
        onSave: () -> Unit = {},
        onRemove: () -> Unit = {},
    ) = launchPastNotice().onActivity {
        it.setContent {
            AtlasTheme {
                PlayerSheet(
                    SavedPlayer(1, "Ana", "classic/gene-pools/blue"),
                    PlayerCard.entries.map(::sampleGenePool),
                    emptyMap(),
                    { _, _ -> onSave() },
                    onRemove,
                    {},
                )
            }
        }
    }

    @Test
    fun removePressedTwiceRemovesOnce() {
        var removed = 0
        sheetAlone(onRemove = { removed++ })

        aSheetActsOnce(context.getString(R.string.remove_player, "Ana")) { removed }
    }

    @Test
    fun savePressedTwiceSavesOnce() {
        var saved = 0
        sheetAlone(onSave = { saved++ })

        aSheetActsOnce(string(R.string.save)) { saved }
    }

    @Test
    fun aRotationKeepsTheNamesCursorAndLeavesTheKeyboardAlone() {
        val scenario = openScore()
        startGame()
        button(R.string.add_player).performClick()
        nameField.assertIsFocused()
        nameField.performTextInput("Aa")
        nameField.performTextInputSelection(TextRange(1))

        scenario.recreate()

        nameField.assertIsNotFocused()
        assertEquals(
            TextRange(1),
            nameField.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange],
        )
        nameField.performTextInput("n")
        nameField.assertTextEquals("Ana")
    }

    @Test
    fun aTapOnTheLabelInsideTheNameFieldStartsTyping() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").performClick()
        nameField.assertIsNotFocused()

        // The label starts 40dp from the edge: the sheet's 20 and the field's.
        val left = nameField.fetchSemanticsNode().positionInRoot.x
        nameField.performTouchInput { click(Offset(44.dp.toPx() - left, centerY)) }

        nameField.assertIsFocused()
    }

    // The place

    private fun scrolledToTheEnd(): ActivityScenario<MainActivity> {
        val scenario = openScore()
        startGame()
        threePlayers()
        compose.onNode(scrollingList).performTouchInput { repeat(3) { swipeUp() } }
        title.assertIsNotDisplayed()
        slot(3).assertIsDisplayed()
        return scenario
    }

    // It is hidden there, behind the foot of the page.
    private fun aTapUnderTheButtonOpensNoSlot() {
        openScore()
        startGame()
        threePlayers()
        val foot = button(R.string.build_piles).fetchSemanticsNode().boundsInRoot
        val at = Offset(foot.center.x, foot.bottom + 20f)
        val list = compose.onNode(scrollingList)

        fun isThere() = (1..3).any { at in slot(it).fetchSemanticsNode().boundsInRoot }
        repeat(20) {
            if (!isThere()) list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 40f) }
            compose.waitForIdle()
        }
        assertTrue(isThere())

        compose.onNode(isRoot()).performTouchInput { click(at) }
        compose.waitForIdle()

        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        button(R.string.build_piles).assertIsDisplayed()
    }

    @Test
    fun aTapUnderTheButtonOpensNoCatastrophe() = aTapUnderTheButtonOpensNoSlot()

    @Test
    @Config(qualifiers = SHORT_PHONE)
    fun norDoesItOnAShortPhone() = aTapUnderTheButtonOpensNoSlot()

    @Test
    @Config(qualifiers = SHORT_PHONE)
    fun aSwipeFromTheButtonOverThePageScrollsIt() {
        openScore()
        startGame()
        threePlayers()
        title.assertIsDisplayed()
        val from = button(R.string.build_piles).fetchSemanticsNode().boundsInRoot.center

        repeat(3) {
            compose.onNode(isRoot()).performTouchInput { swipeUp(startY = from.y, endY = from.y - 500f) }
            compose.waitForIdle()
        }

        title.assertIsNotDisplayed()
        slot(3).assertIsDisplayed()
        button(R.string.build_piles).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = SHORT_PHONE)
    fun theHeaderAndTheListComeBackFromThePickerAsTheyWere() {
        scrolledToTheEnd()
        val place = slot(3).getBoundsInRoot()

        pickCatastrophe(3, "The Big One")

        title.assertIsNotDisplayed()
        assertEquals(place, slot(3).getBoundsInRoot())
    }

    @Test
    @Config(qualifiers = SHORT_PHONE)
    fun theHeaderAndTheListComeBackFromARotationAsTheyWere() {
        val scenario = scrolledToTheEnd()
        val place = slot(3).getBoundsInRoot()

        scenario.recreate()

        title.assertIsNotDisplayed()
        assertEquals(place, slot(3).getBoundsInRoot())
    }

    @Test
    @Config(qualifiers = SHORT_PHONE)
    fun theHeaderAndTheListComeBackAfterAndroidClosesTheApp() {
        val scenario = scrolledToTheEnd()
        val place = slot(3).getBoundsInRoot()

        killAndRestore(scenario)

        title.assertIsNotDisplayed()
        assertEquals(place, slot(3).getBoundsInRoot())
    }

    // Its page is empty while the cards load, and would cut the place it comes back to.
    @Test
    @Config(qualifiers = "w411dp-h560dp-xxhdpi")
    fun theScoreTabComesBackAtItsPlaceAfterAndroidClosesTheApp() {
        val scenario = openScore()
        button(R.string.new_game).performScrollTo()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        pressBack(scenario)
        compose.onNode(scrollingList).performTouchInput { repeat(3) { swipeUp() } }
        val place = button(R.string.end_game).assertIsDisplayed().getBoundsInRoot()

        killAndRestore(scenario)

        assertEquals(place, button(R.string.end_game).assertIsDisplayed().getBoundsInRoot())
    }

    @Test
    @Config(qualifiers = SHORT_PHONE)
    fun anotherStepOpensWithTheHeaderWhole() {
        scrolledToTheEnd()

        button(R.string.step_piles).performClick()

        title.assertIsDisplayed()
    }

    // The day

    // A zone where this instant is at that hour of the day.
    private fun Instant.zoneWhereItIs(hour: Int): TimeZone {
        val minutes = (toEpochMilliseconds() / 60_000 % 1440).toInt()
        val offset = (hour * 60 - minutes + 720).mod(1440) - 720
        val sign = if (offset < 0) "-" else "+"
        return TimeZone.getTimeZone("GMT%s%02d:%02d".format(sign, offset.absoluteValue / 60, offset.absoluteValue % 60))
    }

    @Test
    fun aGameOfTheDayBeforeIsNoLongerTodaysOnceTheAppComesBack() {
        val now = Clock.System.now()
        val started = now - 5.minutes
        GameStore(gameFile).save(SavedGame(startedAt = started).withPlayer("Ana", "classic/gene-pools/blue"))
        TimeZone.setDefault(now.zoneWhereItIs(12))
        val scenario = openScore()
        val today = hasText(context.getString(R.string.started_today, ""), substring = true)
        compose.onNode(today).assertIsDisplayed()

        // The clock can't be moved here, so midnight is: with the app in the background, it falls between then and now.
        scenario.moveToState(Lifecycle.State.CREATED)
        TimeZone.setDefault(now.zoneWhereItIs(0))
        scenario.moveToState(Lifecycle.State.RESUMED)

        compose.onNode(today).assertDoesNotExist()

        TimeZone.setDefault(now.zoneWhereItIs(12))
        button(R.string.continue_game).performClick()
        val eyebrow = hasText(context.getString(R.string.game_today, "").uppercase(), substring = true)
        compose.onNode(eyebrow).assertIsDisplayed()
        scenario.moveToState(Lifecycle.State.CREATED)
        TimeZone.setDefault(now.zoneWhereItIs(0))
        scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNode(eyebrow).assertDoesNotExist()
    }

    // The order

    @Test
    fun aCardAnotherSlotHasSwapsTheTwo() {
        openScore()
        startGame()
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        openPicker(1)
        assertAccessible()

        val taken = context.getString(R.string.catastrophe_taken, "Grey Goo", string(R.string.ordinal_2))
        compose
            .onNode(described(taken))
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        slot(1).assertDescriptionContains("Grey Goo")
        slot(2).assertDescriptionContains("Ice Age")
    }

    private val SemanticsNodeInteraction.tapLabel get() = fetchSemanticsNode().config[SemanticsActions.OnClick].label

    @Test
    fun aTakenCardSaysOnceWhichSlotHasItAndWhetherItSwapsOrMoves() {
        openScore()
        startGame()
        pickCatastrophe(1, "Ice Age")
        pickCatastrophe(2, "Grey Goo")
        val taken = context.getString(R.string.catastrophe_taken, "Grey Goo", string(R.string.ordinal_2))

        fun openAtTheTakenCard(slot: Int): SemanticsNodeInteraction {
            openPicker(slot)
            compose.onNode(hasSetTextAction()).performTextInput("Grey Goo")
            return compose.onNode(described(taken)).assertIsDisplayed()
        }

        val swapped = openAtTheTakenCard(1)
        compose
            .onNodeWithText(
                context.getString(R.string.already_slot, string(R.string.ordinal_2)),
            ).assertDoesNotExist()
        assertEquals(string(R.string.swap_catastrophes), swapped.tapLabel)
        swapped.performClick()
        button(R.string.step_match).assertIsSelected()
        // Now slot 1 has it, and slot 3 is empty.
        openPicker(3)
        compose.onNode(hasSetTextAction()).performTextInput("Grey Goo")
        val inTheFirst = context.getString(R.string.catastrophe_taken, "Grey Goo", string(R.string.ordinal_1))
        assertEquals(string(R.string.move_catastrophe), compose.onNode(described(inTheFirst)).tapLabel)
    }

    private fun chipAt(
        fontScale: Float,
        // By default a card of the picker on a phone 360dp wide.
        card: Dp = 151.dp,
    ) =
        launchPastNotice().onActivity {
            it.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    AtlasTheme {
                        Box(Modifier.padding(top = CARD_TOP).width(card)) { SlotChip(string(R.string.ordinal_2)) }
                    }
                }
            }
        }

    // How far down a card the chip comes, below its text.
    private fun SemanticsNodeInteraction.chipEnd() = getBoundsInRoot().bottom + 4.dp - CARD_TOP

    // Where a print starts on a card tilted the most, as shares of the card's width measured on the art: how far down, and
    // how far from the left, which the tilt lifts.
    private fun Dp.printAt(
        down: Float,
        left: Float,
    ) = this * down - this * (0.5f - left) * sin(Math.toRadians(2.5)).toFloat()

    @Test
    fun theChipStaysOffTheWordAndTheNamePrintedOnTheCard() {
        // On phones 320, 360 and 411dp wide.
        listOf(131.dp, 151.dp, 176.dp).forEach { card ->
            chipAt(1f, card).use {
                val word = card.printAt(down = 0.083f, left = 0.33f)
                val end = compose.onNode(hasText(sentence) or hasText(string(R.string.ordinal_2))).chipEnd()
                assertTrue("$end over the word at $word", end <= word)
            }
            chipAt(2f, card).use {
                val name = card.printAt(down = 0.175f, left = 0.1f)
                val end = text(R.string.ordinal_2).chipEnd()
                assertTrue("$end over the name at $name", end <= name)
                // Nor over the name of the card above.
                assertTrue(text(R.string.ordinal_2).getBoundsInRoot().top - 4.dp >= CARD_TOP - GridTopRoom)
            }
        }
    }

    private val sentence get() = context.getString(R.string.already_slot, string(R.string.ordinal_2))

    @Test
    fun theChipSaysTheSentenceWhereItFitsOnOneLine() {
        chipAt(1f)

        compose.onNodeWithText(sentence).assertIsDisplayed()
    }

    @Test
    fun theChipSaysOnlyTheSlotWhereTheSentenceDoesntFitOnOneLine() {
        chipAt(2f)

        compose.onNodeWithText(sentence).assertDoesNotExist()
        text(R.string.ordinal_2).assertIsDisplayed()
    }

    // TalkBack

    private fun SemanticsNodeInteraction.assertDescribedAs(vararg parts: String) =
        assertContentDescriptionEquals(parts.joinToString(", "))

    private fun toTheLeft(name: String) = context.getString(R.string.player_to_the_left, name)

    @Test
    fun aPlayerIsDescribedWithTheGenePoolAndWhoIsToTheLeft() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").assertDescribedAs("Ana", string(R.string.gene_pool_blue))
        assertEquals(string(R.string.edit_player), token("Ana").tapLabel)

        addPlayer("Bruno", R.string.gene_pool_orange)
        addPlayer("Carla", R.string.gene_pool_pink)

        token("Ana").assertDescribedAs("Ana", string(R.string.gene_pool_blue), toTheLeft("Bruno"))
        token("Bruno").assertDescribedAs("Bruno", string(R.string.gene_pool_orange), toTheLeft("Carla"))
        // Around the table: after the last comes the first.
        token("Carla").assertDescribedAs("Carla", string(R.string.gene_pool_pink), toTheLeft("Ana"))
    }

    @Test
    fun theSummaryNumbersEachCatastropheAndSaysWhichIsMissing() {
        val scenario = openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        pickCatastrophe(1, "Ice Age")
        pressBack(scenario)
        text(R.string.game_in_progress).assertIsDisplayed()

        val missing = string(R.string.catastrophe_missing)

        fun nth(n: Int) = context.getString(R.string.catastrophe_slot, n)
        token("Ana").assertDescribedAs("Ana", string(R.string.gene_pool_blue))
        slot(1).assertTextEquals(listOf(nth(1), "Ice Age").joinToString(", "))
        slot(2).assertTextEquals(listOf(nth(2), missing).joinToString(", "))
        slot(3).assertTextEquals(listOf(nth(3), string(R.string.worlds_end), missing).joinToString(", "))
    }

    @Test
    fun aStepAlreadyPassedIsSaidDone() {
        openScore()
        startGame()
        button(R.string.step_piles).performClick()

        fun state(step: Int) = button(step).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals(string(R.string.step_done), state(R.string.step_match))
        assertEquals(null, state(R.string.step_piles))
        assertEquals(null, state(R.string.step_result))
    }

    // The table

    // A sheet of someone who left the game, as when the screen comes back to a game that changed, doesn't show, so it
    // covers nothing.
    @Test
    fun theSheetOfAPlayerNoLongerInTheGameCoversNoMessage() {
        var players by mutableStateOf(SixPlayers.take(2))
        var covered = false
        launchPastNotice().onActivity {
            it.setContent {
                AtlasTheme {
                    val match = MatchState(players, listOf(null, null, null), emptyList(), emptyList())
                    GameContent(GameStep.Match, {}, {}, null, match, NoActions, NoPilesActions, message = { c, _, _ ->
                        covered =
                            c
                    })
                }
            }
        }
        token("Bruno").performClick()
        nameField.assertIsDisplayed()
        assertTrue(covered)

        players = SixPlayers.take(1)
        compose.waitForIdle()

        nameField.assertDoesNotExist()
        assertFalse(covered)
    }

    private fun nameAt(
        name: String,
        fontScale: Float,
    ): TextLayoutResult {
        launchPastNotice().onActivity {
            it.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    AtlasTheme { Box(Modifier.width(88.dp)) { TokenName(name, AtlasTheme.colors.onSurface) } }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(name).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    // The size drawn is only told by the lines, which grow with it.
    private val TextLayoutResult.line get() = getLineBottom(0) - getLineTop(0)

    // labelSm's line at 100%.
    private val normalLine get() = with(compose.density) { 16.dp.toPx() }

    private val TextLayoutResult.cut get() = isLineEllipsized(lineCount - 1)

    @Test
    fun aLongNameInLargeTextShrinksUntilItFitsWholeInTwoLines() {
        val layout = nameAt("Maximilianenrique", 2f)

        assertFalse(layout.cut)
        assertEquals(2, layout.lineCount)
        assertTrue(layout.line > normalLine)
    }

    // At 200%, side by side as in the summary on a phone 360dp wide, with 8dp or 4dp between two.
    private fun drawTogether(names: () -> List<String>) =
        launchPastNotice().onActivity {
            it.setContent {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    AtlasTheme {
                        val rooms = with(LocalDensity.current) { listOf(64.dp.roundToPx(), 68.dp.roundToPx()) }
                        val room = roomForNames(names(), rooms)
                        val size = sharedNameSize(names(), room)
                        Column(Modifier.width(with(LocalDensity.current) { room.toDp() })) {
                            names().forEach { name -> TokenName(name, AtlasTheme.colors.onSurface, size = size) }
                        }
                    }
                }
            }
        }

    private fun layoutOf(name: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        // What breaks a name after its hyphen is part of its text.
        compose
            .onNodeWithText(name.replace("-", "-\u200B"))
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    // Tells the size drawn, on any number of lines.
    private val TextLayoutResult.ascent get() = getLineBaseline(0) - getLineTop(0)

    @Test
    fun namesSideBySideInLargeTextShareTheSizeOfTheLongest() {
        val names = listOf("Ana", "Fernanda", "Maria Clara", "Jean-Pierre")
        drawTogether { names }

        val layouts = names.map(::layoutOf)
        assertEquals(1, layouts.map { it.ascent }.distinct().size)
        assertTrue(layouts.none { it.cut })
    }

    @Test
    fun aNameThatFitsOnlyWithLessRoomBetweenNamesIsNotCut() {
        var names by mutableStateOf(listOf("Ana"))
        drawTogether { names }

        val cut =
            listOf("José Carlos Silva", "Luis Miguel Santos", "Maria Clara Souza").filter {
                names = listOf("Ana", it)
                compose.waitForIdle()
                layoutOf(it).cut
            }

        assertEquals(emptyList<String>(), cut)
    }

    @Test
    fun aNameCutAtAnySizeLeavesTheOthersTheirs() {
        val tooLong = "Maximilianenrique".repeat(4)
        var names by mutableStateOf(listOf("Bia", "Fernanda"))
        drawTogether { names }
        val before = layoutOf("Bia").run { ascent to size.width }

        names = listOf("Bia", "Fernanda", tooLong)
        compose.waitForIdle()

        assertTrue(layoutOf(tooLong).cut)
        assertEquals(before, layoutOf("Bia").run { ascent to size.width })
    }

    @Test
    fun aNameTakesTheNewSizeAsTheOthersChange() {
        var names by mutableStateOf(listOf("Ana", "Fernanda"))
        drawTogether { names }
        val small = layoutOf("Ana").ascent

        names = listOf("Ana", "Bia")
        compose.waitForIdle()

        assertTrue(layoutOf("Ana").ascent > small)
        assertEquals(layoutOf("Bia").ascent, layoutOf("Ana").ascent)
    }

    @Test
    fun aNameIsOnlyCutPastItsSizeAtNormalText() {
        val layout = nameAt("Maximilianenrique".repeat(4), 2f)

        assertTrue(layout.cut)
        assertEquals(normalLine, layout.line, 1f)
    }

    private fun tableAlone(
        direction: LayoutDirection = LayoutDirection.Ltr,
        onPlayer: (Int) -> Unit = {},
        players: () -> List<PlayerEntry>,
    ) = launchPastNotice().onActivity {
        it.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                AtlasTheme { PlayerTable(players(), null, onPlayer, {}) }
            }
        }
    }

    @Test
    fun theFreeSeatStaysOffTheTitleAsTheOnlyPlayerLeaves() {
        openScore()
        startGame()
        addPlayer("Ana", R.string.gene_pool_blue)
        token("Ana").performClick()
        val title = text(R.string.who_played).getBoundsInRoot()
        val resting = button(R.string.add_player).getBoundsInRoot().top

        compose.mainClock.autoAdvance = false
        compose.onNode(hasText(context.getString(R.string.remove_player, "Ana"))).performClick()
        // The sheet leaves first, then the player.
        repeat(80) {
            compose.mainClock.advanceTimeByFrame()
            val top = button(R.string.add_player).getBoundsInRoot().top
            assertTrue("The free seat at $top, under a title that ends at ${title.bottom}", top >= resting - 1.dp)
        }
        compose.mainClock.autoAdvance = true
        text(R.string.start_with_anyone).assertIsDisplayed()
    }

    @Test
    fun theSixthPlayerTakesTapsAsSoonAsTheySit() {
        var count by mutableIntStateOf(5)
        var tapped = -1
        tableAlone(onPlayer = { tapped = it }) { SixPlayers.take(count) }
        compose.waitForIdle()

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { count = 6 }
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(100)
        token(SixPlayers.last().player.name).performTouchInput { click() }
        compose.mainClock.autoAdvance = true

        compose.waitForIdle()
        assertEquals(SixPlayers.last().player.id, tapped)
    }

    @Test
    fun thePlayersSitClockwiseInARightToLeftLanguageToo() {
        tableAlone(LayoutDirection.Rtl) { SixPlayers.take(3) }

        val (ana, bruno, carla) = listOf("Ana", "Bruno", "Carla").map { token(it).getBoundsInRoot() }
        assertTrue(ana.top > bruno.top)
        assertTrue(bruno.right < ana.left + 1.dp)
        assertTrue(carla.top < bruno.top)
        assertTrue(button(R.string.add_player).getBoundsInRoot().left > ana.right - 1.dp)
    }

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
