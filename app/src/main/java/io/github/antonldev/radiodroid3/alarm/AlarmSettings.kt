package io.github.antonldev.radiodroid3.alarm

import android.content.SharedPreferences

object AlarmSettings {
    private const val KEY_TIMEOUT = "alarm_timeout"
    private const val KEY_SNOOZE = "alarm_snooze_minutes"
    const val DEFAULT_TIMEOUT_MINUTES = 10
    const val DEFAULT_SNOOZE_MINUTES = 10

    /** How long an alarm plays (radio or fallback sound) before it stops by itself. */
    fun timeoutMinutes(prefs: SharedPreferences): Int =
        prefs.getString(KEY_TIMEOUT, null)?.toIntOrNull()?.takeIf { it > 0 } ?: DEFAULT_TIMEOUT_MINUTES

    /** How long Snooze silences an alarm before it rings again. */
    fun snoozeMinutes(prefs: SharedPreferences): Int =
        prefs.getString(KEY_SNOOZE, null)?.toIntOrNull()?.takeIf { it > 0 } ?: DEFAULT_SNOOZE_MINUTES
}
