package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationFilterHelpersTest {

    @Test
    fun isTrashTagRejectsShortHashtagAndUrlSpam() {
        assertTrue(StationFilterHelpers.isTrashTag(""))
        assertTrue(StationFilterHelpers.isTrashTag("a"))
        assertTrue(StationFilterHelpers.isTrashTag("#charts"))
        assertTrue(StationFilterHelpers.isTrashTag("https://spam.example.com"))
        assertTrue(StationFilterHelpers.isTrashTag("myradio.com"))

        assertFalse(StationFilterHelpers.isTrashTag("house"))
        assertFalse(StationFilterHelpers.isTrashTag("deep house"))
    }

    @Test
    fun isTalkStationDetectsTalkNewsAndReligiousTags() {
        assertTrue(StationFilterHelpers.isTalkStation("news, talk"))
        assertTrue(StationFilterHelpers.isTalkStation("islam"))
        assertFalse(StationFilterHelpers.isTalkStation("house, deep house, electronic"))
    }

    @Test
    fun isArtistOnlyStationMatchesExclusivelyAndExclusiveRadio() {
        assertTrue(StationFilterHelpers.isArtistOnlyStation("Exclusively The Beatles"))
        assertTrue(StationFilterHelpers.isArtistOnlyStation("Exclusive Radio – Black Sabbath"))
        assertFalse(StationFilterHelpers.isArtistOnlyStation("Radio Mirchi Dubai"))
    }

    @Test
    fun extractTopGenresFiltersSpamAndRanksByFrequency() {
        val s1 = DataRadioStation().apply { tagsAll = "house, deep house, music, #charts" }
        val s2 = DataRadioStation().apply { tagsAll = "house, techno, fm" }

        val genres = StationFilterHelpers.extractTopGenres(listOf(s1, s2))
        assertEquals("house", genres.first())
        assertFalse(genres.contains("music"))
        assertFalse(genres.contains("fm"))
        assertFalse(genres.contains("#charts"))
    }

    @Test
    fun filterLocalStationsSupportsTagCountryLangAndName() {
        val houseDe = DataRadioStation().apply {
            this.name = "1.FM Deep House"
            this.tagsAll = "house, deep house"
            this.countryCode = "DE"
            this.country = "Germany"
            this.language = "english, german"
        }
        val jazzIn = DataRadioStation().apply {
            this.name = "Mumbai Jazz"
            this.tagsAll = "jazz, smooth jazz"
            this.countryCode = "IN"
            this.country = "India"
            this.language = "hindi, english"
        }
        val list = listOf(houseDe, jazzIn)

        assertEquals(listOf(houseDe), StationFilterHelpers.filterLocalStations(list, "tag:house"))
        assertEquals(listOf(houseDe), StationFilterHelpers.filterLocalStations(list, "tag:house 1.fm"))
        assertEquals(listOf(jazzIn), StationFilterHelpers.filterLocalStations(list, "country:IN"))
        assertEquals(listOf(jazzIn), StationFilterHelpers.filterLocalStations(list, "lang:hindi"))
        assertEquals(listOf(houseDe, jazzIn), StationFilterHelpers.filterLocalStations(list, "lang:english"))
        assertEquals(listOf(jazzIn), StationFilterHelpers.filterLocalStations(list, "mumbai"))
    }
}
