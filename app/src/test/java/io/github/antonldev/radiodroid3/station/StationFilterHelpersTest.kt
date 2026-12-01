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
        val s1 = DataRadioStation().apply { TagsAll = "house, deep house, music, #charts" }
        val s2 = DataRadioStation().apply { TagsAll = "house, techno, fm" }

        val genres = StationFilterHelpers.extractTopGenres(listOf(s1, s2))
        assertEquals("house", genres.first())
        assertFalse(genres.contains("music"))
        assertFalse(genres.contains("fm"))
        assertFalse(genres.contains("#charts"))
    }
}
