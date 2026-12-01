package io.github.antonldev.radiodroid3.station

import androidx.lifecycle.ViewModel

/**
 * Activity-scoped session state for the Search tab so queries and results
 * survive tab switches and top-level navigation during the same app session.
 */
class SearchViewModel : ViewModel() {
    var selectedTabIndex: Int = -1
    var query: String = ""
        private set
    var searchStyle: StationsFilter.SearchStyle = StationsFilter.SearchStyle.ByName
        private set
    var hasSearched: Boolean = false
        private set
    var stations: List<DataRadioStation> = emptyList()
        private set
    var hasError: Boolean = false
        private set

    fun updateQuery(newQuery: String) {
        query = newQuery
        if (newQuery.isBlank()) {
            hasSearched = false
            stations = emptyList()
            hasError = false
        }
    }

    fun updateResults(
        query: String,
        searchStyle: StationsFilter.SearchStyle,
        hasSearched: Boolean,
        stations: List<DataRadioStation>,
        hasError: Boolean
    ) {
        this.query = query
        this.searchStyle = searchStyle
        this.hasSearched = hasSearched
        this.stations = stations
        this.hasError = hasError
    }
}
