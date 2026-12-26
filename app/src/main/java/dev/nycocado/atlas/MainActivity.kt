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

    // On a phone with none of the app's languages, the texts Android finds are the English ones, but the plurals, digits,
    // dates and direction would still be of the phone's language. English as the phone's region writes it, which keeps its
    // dates and its 24-hour clock, and nothing else of the phone's locale: its extensions can name other digits.
    // The process's default locale stays the phone's, so formats take theirs from the activity's resources.
    @SuppressLint("AppBundleLocaleChanges")
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val phone = newBase.resources.configuration.locales[0]
        val written = newBase.getString(R.string.interface_language)
        if (phone.language != written) {
            val locale =
                Locale
                    .Builder()
                    .setLanguage(written)
                    .setRegion(phone.country)
                    .build()
            // Only the locale: what else the configuration held would stay as it is now.
            applyOverrideConfiguration(Configuration().apply { setLocale(locale) })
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
