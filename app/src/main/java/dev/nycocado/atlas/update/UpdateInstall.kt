package dev.nycocado.atlas.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import dev.nycocado.atlas.R

// Runs while the activity is started, so a download that ends in the background opens the installer when the player comes
// back: Android doesn't let a backgrounded app start an activity.
@Composable
fun InstallUpdate(
    state: UpdateState,
    releaseUrl: String?,
    onTaken: () -> Unit,
    onBackFromSetting: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val setting =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onBackFromSetting() }
    val openReleasePage = {
        if (releaseUrl != null) uriHandler.openReleasePage(context, releaseUrl)
    }
    LaunchedEffect(state) {
        when (state) {
            is UpdateState.Step -> {
                onTaken()
                try {
                    when (state) {
                        is UpdateState.OpenInstaller -> openInstaller(context, state.apk)
                        UpdateState.AskPermission -> setting.launch(unknownAppsSetting(context))
                        UpdateState.OpenReleasePage -> openReleasePage()
                    }
                } catch (_: ActivityNotFoundException) {
                    // The phone has no installer, or no screen for the setting.
                    openReleasePage()
                }
            }

            // A Toast rather than a snackbar (ADR 0006): this rare message can come on any screen, and the app has no
            // snackbar host. The banner's button stays there to try again.
            UpdateState.Corrupt -> {
                Toast.makeText(context, R.string.update_corrupt, Toast.LENGTH_LONG).show()
                onTaken()
            }

            UpdateState.Idle, UpdateState.Checking, UpdateState.Downloading -> {
                Unit
            }
        }
    }
}

private fun unknownAppsSetting(context: Context) =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())

// The system installer, where the player confirms; Android itself refuses an APK signed with another key.
private fun openInstaller(
    context: Context,
    apk: Uri,
) = context.startActivity(
    Intent(Intent.ACTION_VIEW)
        .setDataAndType(apk, APK_TYPE)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
)
