package io.github.antonldev.radiodroid3.service

import android.content.ContextWrapper
import io.github.antonldev.radiodroid3.StationSaveManager
import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class RadioDroidBrowserStationLookupTest {

    private class InMemoryStationSaveManager : StationSaveManager(ContextWrapper(null)) {
        override fun Load() {
            // No-op for pure JVM unit test
        }

        override fun Save() {
            // No-op for pure JVM unit test
        }
    }

    private fun station(uuid: String) = DataRadioStation().apply {
        StationUuid = uuid
        Name = "Station $uuid"
    }

    private val favourites = InMemoryStationSaveManager()
    private val history = InMemoryStationSaveManager()

    @Test
    fun favouriteMediaId_resolvesStationOnlyInFavourites() {
        val onlyFavourite = station("fav")
        favourites.add(onlyFavourite)
        history.add(station("hist"))

        val mediaId = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_MUSICS_FAVORITE, "fav")

        assertSame(onlyFavourite, RadioDroidBrowser.findStation(mediaId, favourites, history))
    }

    @Test
    fun historyMediaId_resolvesStationOnlyInHistory() {
        favourites.add(station("fav"))
        val onlyHistory = station("hist")
        history.add(onlyHistory)

        val mediaId = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_MUSICS_HISTORY, "hist")

        assertSame(onlyHistory, RadioDroidBrowser.findStation(mediaId, favourites, history))
    }

    @Test
    fun stationInBothLists_resolvesFromTheListItWasPickedIn() {
        val inFavourites = station("both")
        val inHistory = station("both")
        favourites.add(inFavourites)
        history.add(inHistory)

        val fromHistory = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_MUSICS_HISTORY, "both")
        val fromFavourites = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_MUSICS_FAVORITE, "both")

        // The resolved instance carries its list as queue, so next/previous stay in that list.
        assertSame(inHistory, RadioDroidBrowser.findStation(fromHistory, favourites, history))
        assertSame(history, RadioDroidBrowser.findStation(fromHistory, favourites, history)?.queue)
        assertSame(inFavourites, RadioDroidBrowser.findStation(fromFavourites, favourites, history))
    }

    @Test
    fun bareStationId_searchesFavouritesThenHistory() {
        val inHistory = station("hist")
        history.add(inHistory)

        assertSame(inHistory, RadioDroidBrowser.findStation("hist", favourites, history))
    }

    @Test
    fun unknownStation_resolvesToNull() {
        favourites.add(station("fav"))

        val mediaId = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_MUSICS_FAVORITE, "gone")

        assertNull(RadioDroidBrowser.findStation(mediaId, favourites, history))
    }

    @Test
    fun stationIdFromMediaId_stripsTheListPrefix() {
        val mediaId = RadioDroidBrowser.mediaIdFor(RadioDroidBrowser.MEDIA_ID_MUSICS_HISTORY, "abc")

        assertEquals("abc", RadioDroidBrowser.stationIdFromMediaId(mediaId))
        assertEquals("abc", RadioDroidBrowser.stationIdFromMediaId("abc"))
        assertEquals("", RadioDroidBrowser.stationIdFromMediaId(null))
    }
}
