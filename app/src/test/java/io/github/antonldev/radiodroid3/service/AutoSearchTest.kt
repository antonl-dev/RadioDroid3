package io.github.antonldev.radiodroid3.service

import android.content.ContextWrapper
import io.github.antonldev.radiodroid3.StationSaveManager
import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class AutoSearchTest {

    private class InMemoryStationSaveManager : StationSaveManager(ContextWrapper(null)) {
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

    private fun names(stations: List<DataRadioStation>) = stations.map { it.Name }

    @Test
    fun combine_putsMatchingFavouritesAndHistoryBeforeRemoteResults() {
        val favourites = listOf(station("f1", "Jazz FM"), station("f2", "Rock Antenne"))
        val history = listOf(station("h1", "Radio Swiss Jazz"))
        val remote = listOf(station("r1", "JAZZ.FM91"), station("h1", "Radio Swiss Jazz"))

        val result = AutoSearch.combine("jazz", favourites, history, remote, limit = 10)

        assertEquals(listOf("Jazz FM", "Radio Swiss Jazz", "JAZZ.FM91"), names(result))
    }

    @Test
    fun combine_respectsTheLimit() {
        val remote = (1..30).map { station("r$it", "Jazz $it") }

        val result = AutoSearch.combine("jazz", emptyList(), emptyList(), remote, limit = 5)

        assertEquals(5, result.size)
    }

    @Test
    fun combine_blankQueryFindsNothingLocally() {
        val favourites = listOf(station("f1", "Jazz FM"))

        assertEquals(emptyList<String>(), names(AutoSearch.combine(" ", favourites, emptyList(), emptyList(), 10)))
    }

    @Test
    fun remotePath_encodesTheQueryAsAPathSegment() {
        assertEquals("json/stations/byname/fip%20rock", AutoSearch.remotePath("fip rock"))
        assertEquals("json/stations/byname/caf%C3%A9%2Fbar", AutoSearch.remotePath("café/bar"))
    }

    @Test
    fun searchResultMediaId_resolvesFromTheLatestResults() {
        val found = station("r1", "JAZZ.FM91")
        val mediaId = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_SEARCH, "r1")
        val favourites = InMemoryStationSaveManager()
        val history = InMemoryStationSaveManager()

        assertSame(found, RadioDroidBrowser.findStation(mediaId, favourites, history, mapOf("r1" to found)))
        assertNull(RadioDroidBrowser.findStation(mediaId, favourites, history, emptyMap()))
    }
}
