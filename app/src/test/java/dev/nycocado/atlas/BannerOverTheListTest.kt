package dev.nycocado.atlas

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.dp
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.carddetail.FishCollector
import dev.nycocado.atlas.compendium.CompendiumContent
import dev.nycocado.atlas.compendium.CompendiumEntry
import dev.nycocado.atlas.compendium.CompendiumFilter
import dev.nycocado.atlas.compendium.SearchResults
import dev.nycocado.atlas.compendium.toGridCells
import dev.nycocado.atlas.ui.theme.AtlasTheme
import dev.nycocado.atlas.update.AppUpdate
import dev.nycocado.atlas.update.SampleUpdate
import dev.nycocado.atlas.update.UpdateCheck
import dev.nycocado.atlas.update.UpdateState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import javax.inject.Inject
import kotlin.math.abs

// Cards: far more than the screen holds, and what fits an 840dp screen only without the banner.
private const val MANY = 40
private const val FEW = 2

// The banner is the first item of the list: it comes, goes and changes height without taking the player from their place.
@HiltAndroidTest
class BannerOverTheListTest : UpdateBehaviorTest() {
    @Inject
    lateinit var check: UpdateCheck

    private var update by mutableStateOf<AppUpdate?>(null)
    private var updateState by mutableStateOf<UpdateState>(UpdateState.Idle)
    private var results by mutableStateOf<SearchResults?>(null)
    private var shown by mutableStateOf(true)

    @Test
    fun aRestoredListStaysInItsPlaceWhenABannerArrivesAfterIt() {
        val answer = CompletableDeferred<Unit>()
        FakeLatestRelease.held = answer
        val scenario = launchPastNotice()
        repeat(3) { drag(-400) }
        title.assertIsNotDisplayed()
        val before = cardPlaces()

        killAndRestore(scenario)
        assertEquals(before, cardPlaces())
        answer.complete(Unit)
        compose.waitUntil(5_000) { check.update.value != null }
        // From there to the screen.
        Thread.sleep(500)
        compose.waitForIdle()

        assertEquals(before, cardPlaces())
        title.assertIsNotDisplayed()
        // It was there all along.
        scrollListTo(installButton)
        compose.onNode(installButton).assertIsDisplayed()
    }

    // The place saved is then inside a banner that takes no room yet.
    @Test
    fun aListLeftHalfwayDownTheBannerComesBackAtItsStart() {
        show(MANY)
        val start = filtersInTheList()
        update = SampleUpdate
        compose.waitForIdle()
        drag(-130)
        title.assertIsNotDisplayed()

        shown = false
        compose.waitForIdle()
        update = null
        shown = true
        compose.waitForIdle()

        assertEquals(start, filtersInTheList(), 1f)
        title.assertIsNotDisplayed()
        update = SampleUpdate
        compose.waitForIdle()
        compose.onNode(installButton).assertIsDisplayed()
        compose.onNode(green).assertIsDisplayed()
        title.assertIsNotDisplayed()
    }

    @Test
    fun dismissingItHalfOutOfSightLeavesTheListAtItsStart() {
        show(MANY)
        val start = filtersInTheList()
        update = SampleUpdate
        compose.waitForIdle()
        drag(-130)
        title.assertIsNotDisplayed()

        dismiss()

        assertEquals(start, filtersInTheList(), 1f)
        title.assertIsNotDisplayed()
    }

    // The place the list had as the card opened was down the banner.
    @Test
    fun aListWhoseBannerIsGoneStaysAtItsStartAfterACardAndAnotherTab() {
        val scenario = launchWithBanner()
        drag(-170)
        card("Adorable").performClick()
        pressBack(scenario)
        button(R.string.update_dismiss).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val start = filtersInTheList()
        assertTrue("$start", start > 0f)

        button(R.string.dock_score).performClick()
        compose.waitForIdle()
        button(R.string.dock_cards).performClick()
        compose.waitForIdle()
        assertEquals("another tab", start, filtersInTheList())

        scenario.recreate()
        compose.waitForIdle()
        assertEquals("made again", start, filtersInTheList())
    }

    // With the banner the list had something to scroll; without it, it fits under the open header.
    @Test
    @Config(qualifiers = "w411dp-h840dp-xxhdpi")
    fun dismissingItOverAShortListShowsItWholeUnderTheOpenHeader() {
        show(FEW)
        val before = cardPlaces()
        update = SampleUpdate
        compose.waitForIdle()
        val open = listTop()
        drag(-130)
        assertTrue("The header closes as far as the banner needs", listTop() < open)

        dismiss()

        assertEquals(open, listTop())
        title.assertIsDisplayed()
        assertEquals(before, cardPlaces())
    }

    @Test
    fun aBannerThatChangesHeightAboveTheListMovesNothing() {
        update = SampleUpdate
        show(MANY)
        repeat(2) { drag(-400) }
        val before = cardPlaces()

        updateState = UpdateState.Corrupt
        compose.waitForIdle()

        assertEquals(before, cardPlaces())
        title.assertIsNotDisplayed()
    }

    // Layout changes happen at once: a card that slid would pass over the filters.
    @Test
    fun theCardsMoveTogetherWithTheFiltersAsTheBannerArrives() {
        show(MANY)

        assertMovesAtOnce { update = SampleUpdate }
    }

    @Test
    fun theCardsMoveTogetherWithTheFiltersAsTheBannerLeaves() {
        update = SampleUpdate
        show(MANY)

        assertMovesAtOnce { update = null }
    }

    @Test
    fun theCardsMoveTogetherWithTheFiltersAsABannerUnderAHalfClosedHeaderLeaves() = assertLeavesAtOnceAfter(-30)

    @Test
    fun theCardsMoveTogetherWithTheFiltersAsABannerPartlyOutOfSightLeaves() = assertLeavesAtOnceAfter(-80)

    private fun assertLeavesAtOnceAfter(drag: Int) {
        update = SampleUpdate
        show(MANY)
        drag(drag)

        assertMovesAtOnce { update = null }
    }

    // As when another letter in the search finds the same cards.
    @Test
    fun theCardsMoveTogetherWithTheFiltersAfterAResultWithTheSameCards() {
        show(MANY)
        results = traits(0..<MANY).copy(filter = CompendiumFilter(query = "Trait"))
        compose.waitForIdle()

        assertMovesAtOnce { update = SampleUpdate }
    }

    @Test
    fun theCardsMoveTogetherWithTheFiltersAsTheRedLineComes() {
        update = SampleUpdate
        show(MANY)

        assertMovesAtOnce { updateState = UpdateState.Failed }
    }

    // What the filters and the groups change is still seen to move.
    @Test
    fun theCardsSlideWhenWhatIsListedChanges() {
        update = SampleUpdate
        show(MANY)
        val from = cardPlaces().getValue(cardPlaces().keys.first { it.startsWith("Trait 1,") })

        compose.mainClock.autoAdvance = false
        results = traits(1..MANY)
        val places =
            eachFrame {
                cardPlaces()
                    .entries
                    .first { it.key.startsWith("Trait 1,") }
                    .value.topLeft
            }

        assertTrue("$from: $places", places.distinct().size > 5)
    }

    @Test
    fun theCardsMoveTogetherWithTheFiltersAFrameAfterAFilterChanged() {
        show(MANY)

        assertMovesAtOnce {
            results = traits(0..MANY)
            // Or both would land in the same frame.
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeByFrame()
            update = SampleUpdate
        }
    }

    private fun assertMovesAtOnce(change: () -> Unit) {
        val before = filtersInTheList()
        val gap = firstCardTop() - filtersInTheList()
        compose.mainClock.autoAdvance = false

        change()
        val frames = eachFrame { filtersInTheList() to firstCardTop() - filtersInTheList() }

        assertTrue("The filters move: $frames", frames.last().first != before)
        assertTrue("$gap: $frames", frames.all { (_, now) -> abs(now - gap) < 1f })
    }

    private fun firstCardTop() =
        compose
            .onNode(cardNamed("Trait 0"))
            .fetchSemanticsNode()
            .positionInRoot.y - listTop()

    // For longer than any motion of the app.
    private fun <T> eachFrame(look: () -> T): List<T> =
        List(40) {
            compose.mainClock.advanceTimeByFrame()
            look()
        }

    private fun dismiss() {
        button(R.string.update_dismiss).performClick()
        compose.waitForIdle()
    }

    // The compendium alone, with a list as long as the test needs, that leaves the screen and comes back.
    private fun show(count: Int) {
        results = traits(0..<count)
        launchPastNotice().onActivity {
            it.setContent {
                val holder = rememberSaveableStateHolder()
                AtlasTheme {
                    if (shown) {
                        holder.SaveableStateProvider("compendium") {
                            CompendiumContent(
                                CompendiumFilter(),
                                results,
                                {},
                                {},
                                {},
                                {},
                                update = update,
                                updateState = updateState,
                                onDismissUpdate = { update = null },
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun traits(numbers: IntRange) =
        SearchResults(
            CompendiumFilter(),
            numbers
                .map { CompendiumEntry.Single(FishCollector.copy(id = "trait-$it", name = "Trait $it")) }
                .toGridCells(emptySet()),
        )

    // Lifting still, so nothing flings.
    private fun drag(dp: Int) {
        compose.onNode(scrollingList).performTouchInput {
            val from = if (dp < 0) bottomCenter.copy(y = bottom - 1.dp.toPx()) else topCenter
            swipeWithVelocity(from, from.copy(y = from.y + dp.dp.toPx()), endVelocity = 0f, durationMillis = 300)
        }
        compose.waitForIdle()
    }

    private val title get() = compose.onNode(isHeading() and hasText(string(R.string.app_name)))

    // How far the filters are from the top of the list.
    private fun filtersInTheList() =
        compose
            .onNode(green)
            .fetchSemanticsNode()
            .positionInRoot.y - listTop()

    // Where the header ends.
    private fun listTop() =
        compose
            .onNode(scrollingList)
            .fetchSemanticsNode()
            .positionInRoot.y

    // Where each card in sight is, by its description: the name, then the colors and the points.
    private fun cardPlaces(): Map<String, Rect> =
        compose
            .onAllNodes(hasClickAction() and described(", ", substring = true))
            .fetchSemanticsNodes()
            // Compose keeps some that left the screen.
            .filterNot { it.boundsInRoot.isEmpty }
            .associate { it.description to it.boundsInRoot }
            .also { assertTrue("No card in sight", it.isNotEmpty()) }
}
