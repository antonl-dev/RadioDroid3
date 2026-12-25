package io.github.antonldev.radiodroid3

import android.content.ContextWrapper
import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class StationStoreTest {

    private fun station(uuid: String) = DataRadioStation().apply {
        this.stationUuid = uuid
        this.name = "Station $uuid"
    }

    private fun uuids(stations: List<DataRadioStation>?) = stations?.map { it.stationUuid }

    @Test
    fun manager_startsWithTheStoredStationsAsTheirQueue() {
        val store = InMemoryStationStore(listOf(station("a"), station("b")))

        val manager = StationSaveManager(ContextWrapper(null), store)

        assertEquals(listOf("a", "b"), uuids(manager.getList()))
        assertEquals(listOf("a", "b"), uuids(manager.stationsFlow.value))
        manager.getList().forEach { assertSame(manager, it.queue) }
    }

    @Test
    fun manager_savesEveryChangeToItsStore() {
        val store = InMemoryStationStore()
        val manager = StationSaveManager(ContextWrapper(null), store)

        manager.add(station("a"))
        manager.addFront(station("b"))
        assertEquals(listOf("b", "a"), uuids(store.load()))

        manager.remove("b")
        assertEquals(listOf("a"), uuids(store.load()))

        manager.clear()
        assertEquals(emptyList<String>(), uuids(store.load()))
    }

    @Test
    fun addMultiple_queuesStationsThatHaveNoQueueYet() {
        val other = StationSaveManager(ContextWrapper(null), InMemoryStationStore())
        val queued = station("a").apply { queue = other }
        val fresh = station("b")
        val manager = StationSaveManager(ContextWrapper(null), InMemoryStationStore())

        manager.addMultiple(listOf(queued, fresh))

        assertSame(other, queued.queue)
        assertSame(manager, fresh.queue)
        assertEquals(listOf("a", "b"), uuids(manager.stationsFlow.value))
    }

    @Test
    fun inMemoryStore_isEmptyUntilSaved() {
        val store = InMemoryStationStore()

        assertEquals(null, store.load())
        store.save(listOf(station("a")))
        assertEquals(listOf("a"), uuids(store.load()))
    }
}
