package dev.nycocado.atlas.scoring

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.Instant

// In Portuguese, whose 24-hour clock and day-first dates make the expected text unambiguous.
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR")
class GameTimeTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    private fun at(time: String) =
        Instant.fromEpochMilliseconds(
            LocalDateTime
                .parse(time)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli(),
        )

    private val started = at("2026-11-29T14:32:00")

    @Test
    fun aGameOfTodayGoesByItsTime() {
        val now = at("2026-11-29T21:05:00")

        assertEquals("hoje, 14:32", gameStarted(resources, started, now))
        assertEquals("Partida de hoje · 14:32", gameEyebrow(resources, started, now))
    }

    @Test
    fun aGameOfAnotherDayGoesByItsDateToo() {
        val now = at("2026-11-30T09:00:00")

        assertEquals("29/11/2026, 14:32", gameStarted(resources, started, now))
        assertEquals("Partida de 29/11/2026 · 14:32", gameEyebrow(resources, started, now))
    }
}
