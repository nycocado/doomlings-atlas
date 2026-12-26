package dev.nycocado.atlas.scoring

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nycocado.atlas.R
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import kotlin.time.Clock
import kotlin.time.Instant
import java.time.Instant as JavaInstant

// When a game started, in the device's zone and the interface language: the time alone for a game of today, the date
// before it otherwise.
private fun Context.started(
    instant: Instant,
    now: Instant,
    today: Int,
    onDay: Int,
): String {
    val zone = ZoneId.systemDefault()
    val locale = resources.configuration.locales[0]
    val started = JavaInstant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(zone)
    // Android's, as java.time doesn't know the phone's 12 or 24-hour setting. Its pattern is in the interface language, but on
    // Android 8 it writes the digits, AM and PM in the process's default locale, which stays the phone's.
    val android = DateFormat.getTimeFormat(this)
    val format = if (android is SimpleDateFormat) SimpleDateFormat(android.toPattern(), locale) else android
    val time = format.format(Date(instant.toEpochMilliseconds()))
    return if (started.toLocalDate() ==
        JavaInstant.ofEpochMilli(now.toEpochMilliseconds()).atZone(zone).toLocalDate()
    ) {
        getString(today, time)
    } else {
        getString(onDay, started.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)), time)
    }
}

// Now, read again whenever the app comes back to the front: left open overnight, a game of today becomes yesterday's.
@Composable
internal fun nowOnResume(): Instant {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LifecycleResumeEffect(Unit) {
        now = Clock.System.now()
        onPauseOrDispose {}
    }
    return now
}

// "today, 14:32", beside the summary's title.
fun gameStarted(
    context: Context,
    instant: Instant,
    now: Instant,
) = context.started(instant, now, R.string.started_today, R.string.started_on_day)

// "Today's game · 14:32", over the flow's title.
fun gameEyebrow(
    context: Context,
    instant: Instant,
    now: Instant,
) = context.started(instant, now, R.string.game_today, R.string.game_on_day)
