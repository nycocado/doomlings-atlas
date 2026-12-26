package dev.nycocado.atlas

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.Age
import dev.nycocado.atlas.card.CardKind
import dev.nycocado.atlas.card.CardLanguage
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.card.CardText
import dev.nycocado.atlas.card.CardTranslations
import dev.nycocado.atlas.compendium.CompendiumViewModel
import dev.nycocado.atlas.compendium.GridCell
import dev.nycocado.atlas.compendium.SearchTexts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
        screen.launch { viewModel.cells.collect {} }
        settle()
        assertNull(viewModel.cells.value)
        Held.run()
        settle()
        val all = viewModel.cells.value!!

        viewModel.updateFilter { it.copy(query = "Adorable") }
        settle()
        assertEquals(all, viewModel.cells.value)

        Held.run()
        settle()
        val first = viewModel.cells.value!!.first() as GridCell.Single
        assertEquals("classic/traits/adorable", first.card.id)
    }

    @Test
    fun theListAndASearchDoNotWaitForTheTextsToBePrepared() {
        val toPrepare = mutableListOf<SearchTexts>()
        val source = CardSource(repository, context) { toPrepare += it }
        val viewModel = CompendiumViewModel(source, CountingFilterDispatcher, SavedStateHandle())
        screen.launch { viewModel.cells.collect {} }
        waitFor { viewModel.cells.value != null }

        viewModel.updateFilter { it.copy(query = "Adorable") }
        waitFor { (viewModel.cells.value!!.first() as? GridCell.Single)?.card?.id == "classic/traits/adorable" }

        assertSame(source.cards.value.searchTexts, toPrepare.single())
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
        val slow =
            object : CardRepository(context) {
                override suspend fun library() = repository.library()

                override suspend fun translations() = CardTranslations(mapOf(CardLanguage.Portuguese to portuguese))
            }
        val viewModel = CompendiumViewModel(CardSource(slow, context) {}, CountingFilterDispatcher, SavedStateHandle())
        screen.launch { viewModel.cells.collect {} }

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
        val first = viewModel.cells.value!!.first() as GridCell.Single
        assertTrue(first.card is Age)
    }

    private fun waitFor(condition: () -> Boolean) =
        compose.waitUntil(5_000) {
            settle()
            condition()
        }
}
