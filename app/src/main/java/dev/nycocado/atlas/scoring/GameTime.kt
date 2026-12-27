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
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import kotlin.time.Clock
import kotlin.time.Instant
import java.time.Instant as JavaInstant

// Marks of the text's direction, which Arabic patterns have between the numbers: in a line written from left to right they
// would move the numbers around.
private val DirectionMarks = Regex("\\p{Cf}")

// When a game started, in the device's zone: the time alone for a game of today, the date before it otherwise. On a phone
// with none of the app's languages the application's resources stay in the phone's (MainActivity), and give the order of the
// date and the choice of a 12 or 24-hour clock. The rest is the interface's: many languages have words in the pattern of
// their clock. English with the phone's region wouldn't do, as Android has formats of it for few regions.
private fun Context.started(
    instant: Instant,
    now: Instant,
    today: Int,
    onDay: Int,
): String {
    val zone = ZoneId.systemDefault()
    val locale = resources.configuration.locales[0]
    val phone = applicationContext.resources.configuration.locales[0]
    val started = JavaInstant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(zone)
    // Android's, as java.time doesn't know the phone's 12 or 24-hour setting.
    val hours = if (DateFormat.is24HourFormat(applicationContext)) "Hm" else "hm"
    val clock = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, hours), locale)
    // AM and PM stay on the line of the time.
    val time = started.format(clock).replace(' ', '\u00A0')
    return if (started.toLocalDate() ==
        JavaInstant.ofEpochMilli(now.toEpochMilliseconds()).atZone(zone).toLocalDate()
    ) {
        getString(today, time)
    } else {
        val pattern =
            DateTimeFormatterBuilder.getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, phone)
        val date = DateTimeFormatter.ofPattern(pattern.replace(DirectionMarks, ""), locale)
        getString(onDay, started.format(date), time)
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
