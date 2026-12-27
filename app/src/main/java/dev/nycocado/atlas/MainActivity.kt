package dev.nycocado.atlas

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import dev.nycocado.atlas.card.CardSource
import dev.nycocado.atlas.ui.theme.AtlasTheme
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var flags: FeatureFlags

    @Inject lateinit var cards: CardSource

    // On a phone with none of the app's languages, the texts Android finds are the English ones, but the plurals, digits and
    // direction would still be of the phone's language. Only the activity changes: the application's resources and the
    // process's default locale stay in the phone's language, which is where a game's date takes its format from, and its
    // time the 12 or 24 hours (GameTime.kt).
    @SuppressLint("AppBundleLocaleChanges")
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        // Through Locale, as it writes some languages with an older code than their folder.
        val written = Locale.forLanguageTag(newBase.getString(R.string.interface_language))
        val phone = newBase.resources.configuration.locales[0]
        if (phone.language != written.language) {
            // Only the locale: what else the configuration held would stay as it is now.
            applyOverrideConfiguration(Configuration().apply { setLocale(written) })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Headers are dark in both themes, so status bar icons are light unless a screen says otherwise.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        cards.refreshLanguage()
        setContent {
            AtlasTheme { AtlasApp(flags) }
        }
    }
}
