package io.github.antonldev.radiodroid3.service

import io.github.antonldev.radiodroid3.testutil.InMemorySharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SleepTimerPreferencesTest {

    private val prefs = InMemorySharedPreferences()
    private val timerPrefs = SleepTimerPreferences(prefs)

    @Test
    fun defaults_durationOfTenMinutesAndNoEndTime() {
        assertEquals(SleepTimerPreferences.Mode.DURATION, timerPrefs.mode)
        assertEquals(10, timerPrefs.minutes)
        assertNull(timerPrefs.endTime)
    }

    @Test
    fun remember_durationKeepsTheMinutesUnderTheExistingKey() {
        timerPrefs.remember(SleepTimerChoice.Duration(45))

        assertEquals(SleepTimerPreferences.Mode.DURATION, timerPrefs.mode)
        assertEquals(45, timerPrefs.minutes)
        assertEquals(45, prefs.getInt("sleep_timer_default_minutes", 0))
    }

    @Test
    fun remember_endTimeKeepsTheTimeAndTheMode() {
        timerPrefs.remember(SleepTimerChoice.EndTime(23, 30))

        assertEquals(SleepTimerPreferences.Mode.END_TIME, timerPrefs.mode)
        assertEquals(SleepTimerEndTime.HourMinute(23, 30), timerPrefs.endTime)
        assertEquals(10, timerPrefs.minutes)
    }

    @Test
    fun invalidStoredValues_fallBackToDefaults() {
        prefs.edit()
            .putString("sleep_timer_mode", "bogus")
            .putInt("sleep_timer_end_hour", 25)
            .putInt("sleep_timer_end_minute", 10)
            .apply()

        assertEquals(SleepTimerPreferences.Mode.DURATION, timerPrefs.mode)
        assertNull(timerPrefs.endTime)
    }
}
