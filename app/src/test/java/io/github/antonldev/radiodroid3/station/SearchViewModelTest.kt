package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SearchViewModelTest {

    @Test
    fun initialState_isEmptyAndNotSearched() {
        val vm = SearchViewModel()
        assertEquals("", vm.query)
        assertFalse(vm.hasSearched)
        assertTrue(vm.stations.isEmpty())
        assertFalse(vm.hasError)
    }

    @Test
    fun updateResults_preservesQueryStyleAndStations() {
        val vm = SearchViewModel()
        val station = DataRadioStation().apply {
            this.stationUuid = "uuid-1"
            this.name = "1.FM Deep House"
        }

        vm.updateResults(
            query = "tag:house 1.fm",
            searchStyle = StationsFilter.SearchStyle.ByTagExact,
            hasSearched = true,
            stations = listOf(station),
            hasError = false
        )

        assertEquals("tag:house 1.fm", vm.query)
        assertEquals(StationsFilter.SearchStyle.ByTagExact, vm.searchStyle)
        assertTrue(vm.hasSearched)
        assertEquals(1, vm.stations.size)
        assertEquals("uuid-1", vm.stations.first().stationUuid)
        assertFalse(vm.hasError)
    }

    @Test
    fun updateQuery_withBlankString_clearsPreviousSearchResults() {
        val vm = SearchViewModel()
        val station = DataRadioStation().apply {
            this.stationUuid = "uuid-1"
            this.name = "1.FM Deep House"
        }
        vm.updateResults(
            query = "house",
            searchStyle = StationsFilter.SearchStyle.ByName,
            hasSearched = true,
            stations = listOf(station),
            hasError = true
        )

        vm.updateQuery("   ")

        assertEquals("   ", vm.query)
        assertFalse(vm.hasSearched)
        assertTrue(vm.stations.isEmpty())
        assertFalse(vm.hasError)
    }
}
