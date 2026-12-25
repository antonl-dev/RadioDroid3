package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class StationAggregatorTest {

    private fun station(
        uuid: String,
        name: String,
        bitrate: Int,
        codec: String = "MP3",
        countryCode: String = "US",
        working: Boolean = true,
        streamUrl: String = ""
    ) = DataRadioStation().apply {
        this.stationUuid = uuid
        this.name = name
        this.bitrate = bitrate
        this.codec = codec
        this.countryCode = countryCode
        this.working = working
        this.streamUrl = streamUrl
    }

    @Test
    fun groupStationsMergesBitrateVariantsWithinSameCountry() {
        val s64 = station("1", "Jazz Radio 64 kbps", 64, "AAC")
        val s320 = station("2", "Jazz Radio 320k MP3", 320, "MP3")
        val sDe = station("3", "Jazz Radio", 128, "MP3", countryCode = "DE")

        val groups = StationAggregator.groupStations(listOf(s64, s320, sDe))

        assertEquals(2, groups.size)
        assertEquals("2", groups[0].primary.stationUuid)
        assertEquals(2, groups[0].variants.size)
        assertEquals("3", groups[1].primary.stationUuid)
    }

    @Test
    fun selectVariantForLimitPicksHighestWithinLimit() {
        val s64 = station("1", "Test", 64, "AAC")
        val s128 = station("2", "Test", 128, "MP3")
        val s320 = station("3", "Test", 320, "MP3")

        val picked = StationAggregator.selectVariantForLimit(listOf(s64, s128, s320), 128)
        assertEquals("2", picked?.stationUuid)

        val none = StationAggregator.selectVariantForLimit(listOf(s320), 128)
        assertNull(none)
    }

    @Test
    fun groupStationsDeduplicatesIdenticalStreamUrls() {
        val dup1 = station("1", "Jazz Radio", 192, "MP3", streamUrl = "https://example.com/jazz.mp3")
        val dup2 = station("2", "Jazz Radio 192k", 192, "MP3", streamUrl = "https://example.com/jazz.mp3")
        val mirror = station("3", "Jazz Radio", 192, "MP3", streamUrl = "https://mirror.example.com/jazz.mp3")

        val groups = StationAggregator.groupStations(listOf(dup1, dup2, mirror))

        assertEquals(1, groups.size)
        assertEquals(2, groups[0].variants.size)
        assertEquals(listOf("1", "3"), groups[0].variants.map { it.stationUuid })
    }
}
