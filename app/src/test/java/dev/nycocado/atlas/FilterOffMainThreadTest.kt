package dev.nycocado.atlas

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.testing.HiltAndroidTest
import dev.nycocado.atlas.card.CardRepository
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.compendium.CompendiumViewModel
import dev.nycocado.atlas.compendium.GridCell
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.Shadows.shadowOf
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
}
