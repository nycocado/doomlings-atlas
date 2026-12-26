package dev.nycocado.atlas.update

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.UriHandler
import dev.nycocado.atlas.R

// A Toast for the same reason as in InstallUpdate. UriHandler throws IllegalArgumentException when no app opens the link.
fun UriHandler.openReleasePage(
    context: Context,
    url: String,
) {
    try {
        openUri(url)
    } catch (_: IllegalArgumentException) {
        Toast.makeText(context, R.string.no_web_links, Toast.LENGTH_LONG).show()
    }
}
