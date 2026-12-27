package dev.nycocado.atlas.scoring

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import dev.nycocado.atlas.Android8TimePatterns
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
@Config(qualifiers = "pt-rBR", shadows = [Android8TimePatterns::class])
class GameTimeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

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

        assertEquals("hoje, 14:32", gameStarted(context, started, now))
        assertEquals("Partida de hoje\u00A0· 14:32", gameEyebrow(context, started, now))
    }

    @Test
    fun aGameOfAnotherDayGoesByItsDateToo() {
        val now = at("2026-11-30T09:00:00")

        assertEquals("29/11/2026, 14:32", gameStarted(context, started, now))
        assertEquals("Partida de 29/11/2026\u00A0· 14:32", gameEyebrow(context, started, now))
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun theTimeFollowsThePhonesClockSetting() {
        val now = at("2026-11-30T09:00:00")

        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        assertEquals("today, 14:32", gameStarted(context, started, started))
        assertEquals("Game from 11/29/26\u00A0· 14:32", gameEyebrow(context, started, now))

        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        assertEquals("today, 2:32\u00A0PM", gameStarted(context, started, started))
    }

    // Before AM and PM, one that keeps them on the line of the time: in its newer data Android has a narrow one of its own,
    // but for the English of the United States.
    private val space = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) "\u202F" else "\u00A0"

    private fun assertClock(
        with12Hours: String,
        with24Hours: String,
    ) {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        assertEquals(with12Hours, gameStarted(context, started, started))

        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "24")
        assertEquals(with24Hours, gameStarted(context, started, started))
    }

    @Test
    @Config(sdk = [26, 36], qualifiers = "en-rUS")
    fun anEnglishPhonesClock() = assertClock("today, 2:32\u00A0PM", "today, 14:32")

    @Test
    @Config(sdk = [26, 36], qualifiers = "en-rGB")
    fun aBritishPhonesClock() = assertClock("today, 2:32${space}pm", "today, 14:32")

    @Test
    @Config(sdk = [26, 36], qualifiers = "pt-rBR")
    fun aPortuguesePhonesClock() = assertClock("hoje, 2:32${space}PM", "hoje, 14:32")

    @Test
    @Config(sdk = [26, 36], qualifiers = "es-rMX")
    fun aSpanishPhonesClock() = assertClock("hoy, 2:32${space}p.m.", "hoy, 14:32")
}
