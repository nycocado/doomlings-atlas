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
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Date
import kotlin.time.Clock
import kotlin.time.Instant
import java.time.Instant as JavaInstant

// Marks of the text's direction, which Arabic and Hebrew patterns have between the numbers: in a line written from left to
// right they would move the numbers around.
private val DirectionMarks = Regex("\\p{Cf}")

// When a game started, in the device's zone: the time alone for a game of today, the date before it otherwise. The formats
// are the phone's and the words and digits the interface's, which are in two languages on a phone with none of the app's:
// the application's resources stay in the phone's (MainActivity). English with the phone's region wouldn't do, as Android
// has formats of it for few regions.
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
    // Android's, as java.time doesn't know the phone's 12 or 24-hour setting. Only its pattern, as it writes in the phone's
    // language.
    val clock = DateFormat.getTimeFormat(applicationContext)
    val format =
        if (clock is SimpleDateFormat) {
            SimpleDateFormat(
                clock.toPattern().replace(DirectionMarks, ""),
                locale,
            )
        } else {
            clock
        }
    val time = format.format(Date(instant.toEpochMilliseconds()))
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
