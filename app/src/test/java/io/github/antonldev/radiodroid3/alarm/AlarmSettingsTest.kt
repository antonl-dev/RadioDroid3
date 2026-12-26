package io.github.antonldev.radiodroid3.alarm

import io.github.antonldev.radiodroid3.testutil.InMemorySharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AlarmSettingsTest {

    private val prefs = InMemorySharedPreferences()

    @Test
    fun timeoutMinutes_defaultsToTen() {
        assertEquals(10, AlarmSettings.timeoutMinutes(prefs))
    }

    @Test
    fun timeoutMinutes_readsTheStoredListValue() {
        prefs.edit().putString("alarm_timeout", "30").apply()

        assertEquals(30, AlarmSettings.timeoutMinutes(prefs))
    }

    @Test
    fun timeoutMinutes_ignoresInvalidValues() {
        for (bad in listOf("", "abc", "0", "-5")) {
            prefs.edit().putString("alarm_timeout", bad).apply()
            assertEquals(10, AlarmSettings.timeoutMinutes(prefs), bad)
        }
    }
}
