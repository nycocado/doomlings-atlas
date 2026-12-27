package dev.nycocado.atlas.scoring

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nycocado.atlas.R
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Clock
import kotlin.time.Instant
import java.time.Instant as JavaInstant

// When a game started, in the device's zone and the interface language: the time alone for a game of today, the date
// before it otherwise.
private fun Resources.started(
    instant: Instant,
    now: Instant,
    today: Int,
    onDay: Int,
): String {
    val zone = ZoneId.systemDefault()
    val locale = configuration.locales[0]
    val started = JavaInstant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(zone)
    val time = started.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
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
    resources: Resources,
    instant: Instant,
    now: Instant,
) = resources.started(instant, now, R.string.started_today, R.string.started_on_day)

// "Today's game · 14:32", over the flow's title.
fun gameEyebrow(
    resources: Resources,
    instant: Instant,
    now: Instant,
) = resources.started(instant, now, R.string.game_today, R.string.game_on_day)
