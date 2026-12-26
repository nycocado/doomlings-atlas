package dev.nycocado.atlas

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.nycocado.atlas.update.LatestRelease
import dev.nycocado.atlas.update.UpdateModule
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.atomic.AtomicInteger

// GitHub's answer for the latest Release, set by each test; null is a failed request, the default for every other UI
// test. Counts how often the app asked.
object FakeLatestRelease : LatestRelease {
    @Volatile
    var body: String? = null
    val asked = AtomicInteger()

    // While set, GitHub's answer is on its way.
    @Volatile
    var held: CompletableDeferred<Unit>? = null

    override suspend fun fetch(): String? {
        asked.incrementAndGet()
        held?.await()
        return body
    }

    fun reset() {
        body = null
        asked.set(0)
        held = null
    }
}

// Written after GitHub's documented response for GET /repos/{owner}/{repo}/releases/latest, trimmed to what the app
// reads. The installed version in tests is 0.0.0 (app/build.gradle.kts), so any Release is newer.
fun releaseJson(
    version: String,
    withApk: Boolean = true,
    sha256: String = "ab".repeat(32),
    size: Long? = null,
) = """
    {
      "tag_name": "v$version",
      "html_url": "https://github.com/nycocado/doomlings-atlas/releases/tag/v$version",
      "draft": false,
      "prerelease": false,
      "assets": [
        ${if (withApk) apkAsset(version, sha256, size) else ""}
      ]
    }
    """.trimIndent()

private fun apkAsset(
    version: String,
    sha256: String,
    size: Long?,
) = """
    {
      ${size?.let { "\"size\": $it," }.orEmpty()}
      "name": "doomlings-atlas-v$version.apk",
      "browser_download_url": "https://github.com/nycocado/doomlings-atlas/releases/download/v$version/doomlings-atlas-v$version.apk",
      "digest": "sha256:$sha256"
    }
    """.trimIndent()

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [UpdateModule::class])
object TestUpdateModule {
    @Provides
    fun latestRelease(): LatestRelease = FakeLatestRelease
}
