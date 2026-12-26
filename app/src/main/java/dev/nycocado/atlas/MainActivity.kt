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
    // dates and direction would still be of the phone's language. The process's default locale stays the phone's: nothing
    // the app shows is formatted with it.
    @SuppressLint("AppBundleLocaleChanges")
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val written = Locale.forLanguageTag(newBase.getString(R.string.interface_language))
        if (newBase.resources.configuration.locales[0]
                .language != written.language
        ) {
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
