package dev.nycocado.atlas.update

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.UriHandler
import dev.nycocado.atlas.R

// A Toast rather than a snackbar (ADR 0006): this rare message can come on any screen, and the app has no snackbar host.
// UriHandler throws IllegalArgumentException when no app opens the link.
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
