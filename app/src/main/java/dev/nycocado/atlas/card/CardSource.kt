package dev.nycocado.atlas.card

import android.content.Context
import androidx.core.content.edit
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.nycocado.atlas.APP_PREFS
import dev.nycocado.atlas.CARD_LANGUAGE
import dev.nycocado.atlas.compendium.SearchTexts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import javax.inject.Singleton
import kotlin.concurrent.thread

// The one source of the cards as the player reads them, for every screen: the data is decoded once per process and
// arrives whole, never the cards without their translations.
class CardSource(
    repository: CardRepository,
    private val context: Context,
    prepareSearch: (SearchTexts) -> Unit = ::prepareInBackground,
) {
    private val prefs = context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE)
    private val mutableCards = MutableStateFlow(CardsInLanguage(currentLanguage()))
    val cards: StateFlow<CardsInLanguage> = mutableCards.asStateFlow()

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            val library = async { repository.library() }
            val translations = repository.translations()
            val loaded = library.await()
            val shown = mutableCards.updateAndGet { CardsInLanguage(it.language, loaded, translations) }
            prepareSearch(shown.searchTexts)
        }
    }

    // Until the player picks a language nothing is stored, and it is the one Android gives the app now (ADR 0008); the
    // pick is stored and wins from then on.
    private fun currentLanguage() =
        cardLanguageOf(prefs.getString(CARD_LANGUAGE, null))
            ?: cardLanguageOf(
                context.resources.configuration.locales[0]
                    .language,
            )
            ?: CardLanguage.English

    // The device's language can change while the process lives, so the activity says when it starts.
    fun refreshLanguage() = mutableCards.update { it.copy(language = currentLanguage()) }

    fun chooseLanguage(language: CardLanguage) {
        prefs.edit { putString(CARD_LANGUAGE, language.code) }
        mutableCards.update { it.copy(language = language) }
    }
}

// A thread of its own, as a coroutine dispatcher has no priority: the lowest, so that it gives way to the drawing of the
// list, which doesn't wait for it.
private fun prepareInBackground(texts: SearchTexts) {
    thread(name = "search-texts", isDaemon = true, priority = Thread.MIN_PRIORITY) { texts.prepare() }
}

private fun cardLanguageOf(code: String?) = CardLanguage.entries.find { it.code == code }

@Module
@InstallIn(SingletonComponent::class)
object CardSourceModule {
    @Provides
    @Singleton
    fun cardSource(
        repository: CardRepository,
        @ApplicationContext context: Context,
    ) = CardSource(repository, context)
}
