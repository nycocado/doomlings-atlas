package dev.nycocado.atlas.about

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withJson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.nycocado.atlas.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

// Keeps the licenses through a rotation: the list finds its place again only if they are there in its first frame.
@HiltViewModel
class AboutViewModel
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : ViewModel() {
        val licenses: StateFlow<Licenses?> =
            flow { emit(loadLicenses(context)) }
                .flowOn(Dispatchers.IO)
                .stateIn(viewModelScope, SharingStarted.Lazily, null)
    }

internal fun loadLicenses(context: Context): Licenses {
    fun read(path: String) =
        context.assets
            .open("licenses/$path")
            .bufferedReader()
            .use { it.readText() }

    val fonts =
        context.assets
            .list("licenses")
            .orEmpty()
            .filter { it.endsWith("-OFL.txt") }
            .associateWith(::read)
    val libraryTexts =
        context.assets
            .list("licenses/libraries")
            .orEmpty()
            .associateWith { read("libraries/$it") }
    // Generated at build time by the AboutLibraries plugin from the app's dependencies.
    val libraries =
        Libs
            .Builder()
            .withJson(context, R.raw.aboutlibraries)
            .build()
            .libraries
    return licenses(context.getString(R.string.app_name), read("LICENSE"), fonts, libraries, libraryTexts)
}
