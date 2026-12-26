package io.github.antonldev.radiodroid3.alarm

import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Test

class DataRadioStationAlarmTest {

    @Test
    fun copy_createsDistinctInstanceWithIndependentWeekDays() {
        val original = DataRadioStationAlarm().apply {
            id = 7
            hour = 8
            minute = 30
            repeating = true
            enabled = true
            weekDays = arrayListOf(1, 3)
            station = DataRadioStation().apply {
                stationUuid = "uuid-1"
                name = "Test"
            }
        }

        val copied = original.copy().apply {
            enabled = false
            weekDays?.add(5)
        }

        assertNotSame(original, copied)
        assertEquals(true, original.enabled)
        assertEquals(false, copied.enabled)
        assertEquals(listOf(1, 3), original.weekDays)
        assertEquals(listOf(1, 3, 5), copied.weekDays)
    }
}
