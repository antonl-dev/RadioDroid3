package io.github.antonldev.radiodroid3

import android.content.ContextWrapper
import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationSaveManagerTest {

    private class InMemoryStationSaveManager : StationSaveManager(ContextWrapper(null)) {
        fun stations(): List<DataRadioStation> = listStations

        override fun Load() {
            // No-op for pure JVM unit test
        }

        override fun Save() {
            // No-op for pure JVM unit test
        }
    }

    private fun station(uuid: String, name: String) = DataRadioStation().apply {
        StationUuid = uuid
        Name = name
    }

    @Test
    fun removeMissingStation_returnsMinusOne() {
        val manager = InMemoryStationSaveManager()
        manager.add(station("a", "Station A"))

        assertEquals(-1, manager.remove("non-existent"))
        assertEquals(1, manager.size())
    }

    @Test
    fun restoreWithNegativeIndex_clampsToZeroWithoutCrashing() {
        val manager = InMemoryStationSaveManager()
        manager.add(station("a", "Station A"))
        val restored = station("b", "Station B")

        manager.restore(restored, -1)

        assertEquals(2, manager.size())
        assertEquals("b", manager.stations()[0].StationUuid)
        assertTrue(manager.has("b"))
    }

    @Test
    fun restoreWithTooLargeIndex_clampsToEndWithoutCrashing() {
        val manager = InMemoryStationSaveManager()
        manager.add(station("a", "Station A"))
        val restored = station("b", "Station B")

        manager.restore(restored, 999)

        assertEquals(2, manager.size())
        assertEquals("b", manager.stations()[1].StationUuid)
    }

    @Test
    fun removeAndRestore_restoresStationAtOriginalPosition() {
        val manager = InMemoryStationSaveManager()
        val first = station("a", "Station A")
        val second = station("b", "Station B")
        val third = station("c", "Station C")
        manager.add(first)
        manager.add(second)
        manager.add(third)

        val removedIdx = manager.remove("b")
        assertEquals(1, removedIdx)
        assertFalse(manager.has("b"))

        manager.restore(second, removedIdx)
        assertEquals(3, manager.size())
        assertEquals(listOf("a", "b", "c"), manager.stations().map { it.StationUuid })
    }
}
