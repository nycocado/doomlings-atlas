package dev.nycocado.atlas.scoring

import android.content.res.Resources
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

// "today, 14:32", beside the summary's title.
fun gameStarted(
    resources: Resources,
    instant: Instant,
    now: Instant = Clock.System.now(),
) = resources.started(instant, now, R.string.started_today, R.string.started_on_day)

// "Today's game · 14:32", over the flow's title.
fun gameEyebrow(
    resources: Resources,
    instant: Instant,
    now: Instant = Clock.System.now(),
) = resources.started(instant, now, R.string.game_today, R.string.game_on_day)
