package io.github.antonldev.radiodroid3.database

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DirectoryStationEntityTest {

    private fun entity(
        streamUrl: String = "https://stream.example/live",
        streamUrlResolved: String = "https://cdn.example/live.mp3"
    ) = DirectoryStationEntity(
        stationUuid = "uuid-1",
        changeUuid = "change-1",
        name = "Example Radio 7",
        streamUrl = streamUrl,
        streamUrlResolved = streamUrlResolved,
        homePageUrl = "https://example.org",
        iconUrl = "https://example.org/icon.png",
        country = "Exampleland",
        countryCode = "EX",
        state = "North",
        tagsAll = "pop,rock",
        language = "english",
        votes = 42,
        clickCount = 1234,
        clickTrend = 5,
        bitrate = 128,
        codec = "MP3",
        working = false,
        sslError = true,
        hls = true
    )

    @Test
    fun toDataRadioStation_copiesEveryField() {
        val station = entity().toDataRadioStation()

        assertEquals("uuid-1", station.stationUuid)
        assertEquals("change-1", station.changeUuid)
        assertEquals("Example Radio 7", station.name)
        assertEquals("https://stream.example/live", station.streamUrl)
        assertEquals("https://cdn.example/live.mp3", station.streamUrlResolved)
        assertEquals("https://example.org", station.homePageUrl)
        assertEquals("https://example.org/icon.png", station.iconUrl)
        assertEquals("Exampleland", station.country)
        assertEquals("EX", station.countryCode)
        assertEquals("North", station.state)
        assertEquals("pop,rock", station.tagsAll)
        assertEquals("english", station.language)
        assertEquals(42, station.votes)
        assertEquals(1234, station.clickCount)
        assertEquals(5, station.clickTrend)
        assertEquals(128, station.bitrate)
        assertEquals("MP3", station.codec)
        assertFalse(station.working)
        assertTrue(station.sslError)
        assertTrue(station.hls)
    }

    @Test
    fun toDataRadioStation_fallsBackToResolvedUrlWhenStreamUrlIsBlank() {
        val station = entity(streamUrl = "").toDataRadioStation()

        assertEquals("https://cdn.example/live.mp3", station.streamUrl)
    }
}
