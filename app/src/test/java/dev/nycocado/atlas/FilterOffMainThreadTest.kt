package dev.nycocado.atlas

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.Age
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardText
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.compendium.CompendiumContent
import dev.nycocado.atlas.compendium.CompendiumViewModel
import dev.nycocado.atlas.compendium.GridCell
import dev.nycocado.atlas.ui.theme.AtlasTheme
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext

@HiltAndroidTest
class FilterOffMainThreadTest : AtlasBehaviorTest() {
    @Inject
    lateinit var repository: CardRepository

    // Runs nothing until the test says so, as a filter that takes long.
    private object Held : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            waiting += block
        }

        fun run() {
            while (waiting.isNotEmpty()) waiting.removeFirst().run()
        }
    }

    private val screen = CoroutineScope(Dispatchers.Main.immediate)

    @After
    fun leave() = screen.cancel()

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun theListKeepsItsLastResultsUntilTheNewOnesAreReady() {
        val viewModel = CompendiumViewModel(CardSource(repository, context), Held, SavedStateHandle())
        screen.launch { viewModel.results.collect {} }
        settle()
        assertNull(viewModel.results.value)
        Held.run()
        settle()
        val all = viewModel.results.value!!

        viewModel.updateFilter { it.copy(query = "Antlers") }
        settle()
        assertEquals(all, viewModel.results.value)

        Held.run()
        settle()
        assertEquals("classic/traits/antlers", viewModel.firstCard?.id)
    }

    @Test
    fun resultsThatArriveLateMoveTheListOnce() {
        val viewModel = CompendiumViewModel(CardSource(repository, context), Held, SavedStateHandle())
        launchPastNotice().onActivity { activity ->
            activity.setContent {
                val filter by viewModel.filter.collectAsState()
                val results by viewModel.results.collectAsState()
                AtlasTheme {
                    CompendiumContent(
                        filter,
                        results,
                        viewModel::updateFilter,
                        viewModel::toggleGroup,
                        {},
                        {},
                    )
                }
            }
        }
        compose.waitForIdle()
        Held.run()
        swipeTheListUp()
        val before = listPlace()

        val search = compose.onNode(hasSetTextAction())
        search.performClick()
        search.performTextInput("a")
        compose.waitForIdle()
        assertEquals("a", viewModel.filter.value.query)
        // The last results again, with a card group open, are not those of the new search.
        viewModel.toggleGroup("Swarm")
        compose.waitForIdle()
        assertEquals(before, listPlace())

        Held.run()
        card("Adorable").assertIsDisplayed()

        swipeTheListUp()
        val after = listPlace()
        viewModel.toggleGroup("Swarm")
        Held.run()
        compose.waitForIdle()
        assertEquals(after, listPlace())
    }

    private fun swipeTheListUp() {
        compose.onNode(scrollingList).performTouchInput { swipeUp() }
        card("Adorable").assertIsNotDisplayed()
    }

    // How far down the list is.
    private fun listPlace() =
        compose
            .onNode(scrollingList)
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    // Stops the app's own preparation in the middle of the texts of Antlers, which the search then needs.
    @Test
    fun theListAndASearchDoNotWaitForTheTextsToBePrepared() {
        val antlers = "classic/traits/antlers"
        val reached = CountDownLatch(1)
        val release = CountDownLatch(1)
        val portuguese =
            object : Map<String, CardText> by emptyMap() {
                override fun containsKey(key: String): Boolean {
                    if (key == antlers && Thread.currentThread().name == "search-texts") {
                        reached.countDown()
                        release.await()
                    }
                    return false
                }
            }
        val source = CardSource(withPortuguese(portuguese), context)
        val viewModel = CompendiumViewModel(source, CountingFilterDispatcher, SavedStateHandle())
        screen.launch { viewModel.results.collect {} }

        try {
            waitFor { reached.count == 0L }
            waitFor { viewModel.results.value != null }
            viewModel.updateFilter { it.copy(query = "Antlers") }
            waitFor { viewModel.firstCard?.id == antlers }
        } finally {
            release.countDown()
        }
    }

    private fun withPortuguese(texts: Map<String, CardText>) =
        object : CardRepository(context) {
            override suspend fun library() = repository.library()

            override suspend fun translations() = CardTranslations(mapOf(CardLanguage.Portuguese to texts))
        }

    // The Portuguese of every card, which says when a search asks for one and makes the first wait.
    private class HeldTranslations(
        private val texts: Map<String, CardText> = emptyMap(),
    ) : Map<String, CardText> by texts {
        val asked = AtomicInteger()
        val release = CountDownLatch(1)

        override fun containsKey(key: String): Boolean {
            asked.incrementAndGet()
            release.await()
            return false
        }
    }

    @Test
    fun aNewFilterDropsTheOneStillRunning() {
        val portuguese = HeldTranslations()
        val source = CardSource(withPortuguese(portuguese), context) {}
        val viewModel = CompendiumViewModel(source, CountingFilterDispatcher, SavedStateHandle())
        screen.launch { viewModel.results.collect {} }

        try {
            // No card has it, so this search reads every trait; it stops in the first.
            viewModel.updateFilter { it.copy(query = "zzzz") }
            waitFor { portuguese.asked.get() == 1 }
            // Nothing typed, so this one reads no text.
            viewModel.updateFilter { it.copy(kind = CardKind.Age, query = "") }
            waitFor { CountingFilterDispatcher.tasks == 1 }
        } finally {
            portuguese.release.countDown()
        }
        waitFor { CountingFilterDispatcher.isIdleNow }
        settle()

        assertEquals(1, portuguese.asked.get())
        assertTrue(viewModel.firstCard is Age)
    }

    private val CompendiumViewModel.firstCard
        get() = results.value?.let { it.cells.first() as? GridCell.Single }?.card

    private fun waitFor(condition: () -> Boolean) =
        compose.waitUntil(5_000) {
            settle()
            condition()
        }
}
