package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Calendar
import java.util.TimeZone

class SleepTimerEndTimeTest {

    private val paris = TimeZone.getTimeZone("Europe/Paris")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        Calendar.getInstance(paris).apply {
            clear()
            set(year, month, day, hour, minute, second)
        }.timeInMillis

    @Test
    fun secondsUntil_laterToday() {
        val now = at(2026, Calendar.JUNE, 10, 22, 15)

        assertEquals(75 * 60, SleepTimerEndTime.secondsUntil(now, 23, 30, paris))
    }

    @Test
    fun secondsUntil_pastTimeMeansTomorrow() {
        val now = at(2026, Calendar.JUNE, 10, 23, 45)

        assertEquals(45 * 60, SleepTimerEndTime.secondsUntil(now, 0, 30, paris))
    }

    @Test
    fun secondsUntil_currentMinuteMeansTomorrow() {
        val now = at(2026, Calendar.JUNE, 10, 23, 30)

        assertEquals(24 * 60 * 60, SleepTimerEndTime.secondsUntil(now, 23, 30, paris))
    }

    @Test
    fun secondsUntil_endsExactlyOnTheMinute() {
        val now = at(2026, Calendar.JUNE, 10, 22, 59, 40)

        assertEquals(20, SleepTimerEndTime.secondsUntil(now, 23, 0, paris))
    }

    @Test
    fun secondsUntil_countsTheRealDurationAcrossDaylightSavingChange() {
        // On 25 October 2026 Paris clocks go back from 03:00 to 02:00.
        val now = at(2026, Calendar.OCTOBER, 25, 0, 0)

        assertEquals(5 * 60 * 60, SleepTimerEndTime.secondsUntil(now, 4, 0, paris))
    }

    @Test
    fun endsAtMs_addsRemainingTimeToNow() {
        val now = at(2026, Calendar.JUNE, 10, 22, 0)

        assertEquals(at(2026, Calendar.JUNE, 10, 22, 30), SleepTimerEndTime.endsAtMs(now, 30 * 60L))
    }

    @Test
    fun suggestedEnd_roundsUpToTheNextFiveMinutes() {
        val now = at(2026, Calendar.JUNE, 10, 22, 12, 30)

        assertEquals(SleepTimerEndTime.HourMinute(23, 15), SleepTimerEndTime.suggestedEnd(now, 60, paris))
    }

    @Test
    fun suggestedEnd_wrapsPastMidnight() {
        val now = at(2026, Calendar.JUNE, 10, 23, 40)

        assertEquals(SleepTimerEndTime.HourMinute(0, 40), SleepTimerEndTime.suggestedEnd(now, 60, paris))
    }

    @Test
    fun choice_durationAndEndTimeGiveSeconds() {
        val now = at(2026, Calendar.JUNE, 10, 22, 15)

        assertEquals(45 * 60, SleepTimerChoice.Duration(45).seconds(now, paris))
        assertEquals(75 * 60, SleepTimerChoice.EndTime(23, 30).seconds(now, paris))
    }
}
