package io.github.antonldev.radiodroid3.service

import android.content.SharedPreferences

/** Remembers the last sleep timer choice so the dialog opens on it. */
class SleepTimerPreferences(private val prefs: SharedPreferences) {

    enum class Mode { DURATION, END_TIME }

    val mode: Mode
        get() = Mode.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) } ?: Mode.DURATION

    val minutes: Int
        get() = prefs.getInt(KEY_MINUTES, DEFAULT_MINUTES)

    val endTime: SleepTimerEndTime.HourMinute?
        get() {
            val hour = prefs.getInt(KEY_END_HOUR, -1)
            val minute = prefs.getInt(KEY_END_MINUTE, -1)
            return if (hour in HOURS && minute in MINUTES) SleepTimerEndTime.HourMinute(hour, minute) else null
        }

    fun remember(choice: SleepTimerChoice) {
        val editor = prefs.edit()
        when (choice) {
            is SleepTimerChoice.Duration -> editor
                .putString(KEY_MODE, Mode.DURATION.name)
                .putInt(KEY_MINUTES, choice.minutes)
            is SleepTimerChoice.EndTime -> editor
                .putString(KEY_MODE, Mode.END_TIME.name)
                .putInt(KEY_END_HOUR, choice.hour)
                .putInt(KEY_END_MINUTE, choice.minute)
        }
        editor.apply()
    }

    private companion object {
        const val KEY_MODE = "sleep_timer_mode"
        const val KEY_MINUTES = "sleep_timer_default_minutes"
        const val KEY_END_HOUR = "sleep_timer_end_hour"
        const val KEY_END_MINUTE = "sleep_timer_end_minute"
        const val DEFAULT_MINUTES = 10
        val HOURS = 0..23
        val MINUTES = 0..59
    }
}
