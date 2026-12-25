package io.github.antonldev.radiodroid3.service

import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StationDisplayTextTest {

    private fun station(name: String = "Rock Antenne", country: String = "", tags: String = "") =
        DataRadioStation().apply {
            this.name = name
            this.country = country
            this.tagsAll = tags
        }

    @Test
    fun subtitle_joinsCountryAndFirstTags() {
        val station = station(country = "Germany", tags = "rock,classic rock,metal,hard rock")

        val subtitle = StationDisplayText.subtitle(station)

        assertEquals("Germany · rock, classic rock, metal", subtitle)
    }

    @Test
    fun subtitle_skipsMissingParts() {
        assertEquals("rock", StationDisplayText.subtitle(station(tags = " rock ,, ")))
        assertEquals("Germany", StationDisplayText.subtitle(station(country = "Germany")))
        assertEquals("", StationDisplayText.subtitle(station()))
    }

    @Test
    fun nowPlaying_withoutLiveTitle_showsStationNameOnceWithItsSubtitle() {
        val text = StationDisplayText.nowPlaying(station(country = "Germany", tags = "rock"), liveTitle = "")

        assertEquals(StationDisplayText.NowPlaying("Rock Antenne", "Germany · rock"), text)
    }

    @Test
    fun nowPlaying_withLiveTitle_showsTitleThenStationName() {
        val text = StationDisplayText.nowPlaying(station(country = "Germany"), liveTitle = "Morning show")

        assertEquals(StationDisplayText.NowPlaying("Morning show", "Rock Antenne"), text)
    }

    @Test
    fun nowPlaying_liveTitleEqualToStationName_isNotRepeated() {
        val text = StationDisplayText.nowPlaying(station(tags = "rock"), liveTitle = "Rock Antenne")

        assertEquals(StationDisplayText.NowPlaying("Rock Antenne", "rock"), text)
    }
}
