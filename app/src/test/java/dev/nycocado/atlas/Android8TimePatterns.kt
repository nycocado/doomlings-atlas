package dev.nycocado.atlas

import android.icu.text.DateTimePatternGenerator
import android.text.format.DateFormat
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.util.Locale

// On Android 8 Robolectric answers getBestDateTimePattern with the skeleton it was asked for. This asks Android's own data
// for that version, as Android does.
@Implements(value = DateFormat::class, maxSdk = 27)
class Android8TimePatterns {
    companion object {
        @Implementation
        @JvmStatic
        fun getBestDateTimePattern(
            locale: Locale,
            skeleton: String,
        ): String = DateTimePatternGenerator.getInstance(locale).getBestPattern(skeleton)
    }
}
