package io.github.antonldev.radiodroid3.alarm

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class AlarmSnoozeTest {

    @Test
    fun triggerAtMs_addsTheSnoozeMinutes() {
        assertEquals(1_000_000L + 10 * 60_000L, AlarmSnooze.triggerAtMs(1_000_000L, 10))
    }

    @Test
    fun requestCode_neverCollidesWithTheAlarmsOwnRequestCode() {
        for (id in listOf(0, 1, 7, 42, 999)) {
            assertNotEquals(id, AlarmSnooze.requestCode(id))
        }
    }

    @Test
    fun requestCode_isDistinctPerAlarm() {
        assertNotEquals(AlarmSnooze.requestCode(1), AlarmSnooze.requestCode(2))
    }
}
