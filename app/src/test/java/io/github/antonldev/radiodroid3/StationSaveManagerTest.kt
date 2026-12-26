package io.github.antonldev.radiodroid3

import android.content.ContextWrapper
import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationSaveManagerTest {

    private fun station(uuid: String, name: String) = DataRadioStation().apply {
        this.stationUuid = uuid
        this.name = name
    }

    @Test
    fun removeMissingStation_returnsMinusOne() {
        val manager = StationSaveManager(ContextWrapper(null), InMemoryStationStore())
        manager.add(station("a", "Station A"))

        assertEquals(-1, manager.remove("non-existent"))
        assertEquals(1, manager.size())
    }

    @Test
    fun restoreWithNegativeIndex_clampsToZeroWithoutCrashing() {
        val manager = StationSaveManager(ContextWrapper(null), InMemoryStationStore())
        manager.add(station("a", "Station A"))
        val restored = station("b", "Station B")

        manager.restore(restored, -1)

        assertEquals(2, manager.size())
        assertEquals("b", manager.getList()[0].stationUuid)
        assertTrue(manager.has("b"))
    }

    @Test
    fun restoreWithTooLargeIndex_clampsToEndWithoutCrashing() {
        val manager = StationSaveManager(ContextWrapper(null), InMemoryStationStore())
        manager.add(station("a", "Station A"))
        val restored = station("b", "Station B")

        manager.restore(restored, 999)

        assertEquals(2, manager.size())
        assertEquals("b", manager.getList()[1].stationUuid)
    }

    @Test
    fun removeAndRestore_restoresStationAtOriginalPosition() {
        val manager = StationSaveManager(ContextWrapper(null), InMemoryStationStore())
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
        assertEquals(listOf("a", "b", "c"), manager.getList().map { it.stationUuid })
    }

    @Test
    fun favouriteManagerAddMultipleAndLoad_deduplicateStationUuids() {
        val store = InMemoryStationStore(
            listOf(station("a", "A1"), station("a", "A2"), station("b", "B"))
        )
        val manager = FavouriteManager(ContextWrapper(null), store)
        assertEquals(listOf("a", "b"), manager.getList().map { it.stationUuid })

        manager.addMultiple(
            listOf(station("b", "B dup"), station("c", "C1"), station("c", "C2"))
        )
        assertEquals(listOf("a", "b", "c"), manager.getList().map { it.stationUuid })
    }

    @Test
    fun updateStationIcon_emitsNewStationInstanceAndPersistsToStore() {
        val store = InMemoryStationStore()
        val manager = StationSaveManager(ContextWrapper(null), store)
        val original = station("a", "Station A")
        manager.add(original)

        val beforeFlowList = manager.stationsFlow.value
        assertTrue(manager.updateStationIcon("a", "  https://example.com/icon.webp  "))

        val afterFlowList = manager.stationsFlow.value
        assertNotSame(beforeFlowList[0], afterFlowList[0])
        assertEquals("https://example.com/icon.webp", afterFlowList[0].iconUrl)
        assertEquals("https://example.com/icon.webp", store.load()?.first()?.iconUrl)
    }

    @Test
    fun replaceList_preservesExistingCustomIconUrl() {
        val store = InMemoryStationStore()
        val manager = StationSaveManager(ContextWrapper(null), store)
        manager.add(station("a", "Station A").apply { iconUrl = "https://example.com/custom.webp" })
        manager.add(station("b", "Station B"))

        manager.replaceList(
            listOf(
                station("a", "Station A").apply { iconUrl = "" },
                station("b", "Station B").apply { iconUrl = "https://server.example/b.png" }
            )
        )

        assertEquals("https://example.com/custom.webp", manager.getById("a")?.iconUrl)
        assertEquals("https://server.example/b.png", manager.getById("b")?.iconUrl)
    }

    @Test
    fun move_reordersStationsAndPersistsToStore() {
        val store = InMemoryStationStore()
        val manager = StationSaveManager(ContextWrapper(null), store)
        manager.add(station("a", "A"))
        manager.add(station("b", "B"))
        manager.add(station("c", "C"))

        manager.move(2, 0)

        assertEquals(listOf("c", "a", "b"), manager.getList().map { it.stationUuid })
        assertEquals(listOf("c", "a", "b"), store.load()?.map { it.stationUuid })
    }
}
