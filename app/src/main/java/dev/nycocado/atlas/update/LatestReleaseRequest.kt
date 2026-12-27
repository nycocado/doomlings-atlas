package dev.nycocado.atlas.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val LATEST_RELEASE = "https://api.github.com/repos/nycocado/doomlings-atlas/releases/latest"

// Without one, Android sends the phone's model and Android version.
internal const val USER_AGENT = "DoomlingsAtlas"

// The app's only network request (ADR 0012), through the platform's HttpURLConnection rather than a network library.
// Only release builds send it (UpdateModule).
suspend fun fetchLatestRelease(url: String = LATEST_RELEASE): String? =
    withContext(Dispatchers.IO) {
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                // No X-GitHub-Api-Version: GitHub retires each version, and without one it answers with the oldest it
                // still supports.
                connection.setRequestProperty("User-Agent", USER_AGENT)
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        } catch (_: Exception) {
            // Whatever goes wrong, a failed check stays silent (#106).
            null
        }
    }
