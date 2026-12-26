package dev.nycocado.atlas.update

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.security.MessageDigest

// What the app checks each time before it opens the installer. An APK the player opens from Download Manager's
// notification doesn't pass through here.

// sha256 is the hex digest GitHub gives for the Release asset (AppUpdate).
fun File.hasDigest(sha256: String): Boolean {
    val digest = MessageDigest.getInstance("SHA-256")
    try {
        forEachBlock { buffer, read -> digest.update(buffer, 0, read) }
    } catch (_: IOException) {
        return false
    }
    return digest.digest().toHexString().equals(sha256, ignoreCase = true)
}

// The APK has to be Atlas's own, by package and signature.
fun File.isAtlas(context: Context): Boolean {
    val packages = context.packageManager
    val apk = packages.getPackageArchiveInfo(path, SIGNATURES) ?: return false
    val installed = packages.getPackageInfo(context.packageName, SIGNATURES)
    val signers = installed.signers()
    return apk.packageName == installed.packageName && signers.isNotEmpty() && apk.signers() == signers
}

// The flag that replaced it from Android 9 on gives no certificates for an APK file before Android 11. For a key that
// was rotated, both sides give the first one.
@Suppress("DEPRECATION")
@SuppressLint("PackageManagerGetSignatures")
private const val SIGNATURES = PackageManager.GET_SIGNATURES

@Suppress("DEPRECATION")
private fun PackageInfo.signers() = signatures.orEmpty().toSet()
