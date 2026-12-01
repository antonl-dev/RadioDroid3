package io.github.antonldev.radiodroid3.station

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.preference.PreferenceManager
import me.xdrop.fuzzywuzzy.FuzzySearch
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.utils.CustomFilter
import java.io.UnsupportedEncodingException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

class StationsFilter(
    private val context: Context,
    private val filterType: FilterType,
    private val dataProvider: DataProvider
) : CustomFilter() {

    enum class FilterType {
        /**
         * Will perform search only in initially set list.
         */
        LOCAL,

        /**
         * Doesn't care about what is already in the list, will search in ALL stations.
         */
        GLOBAL
    }

    enum class SearchStatus {
        SUCCESS,
        ERROR
    }

    enum class SearchStyle {
        ByName,
        ByLanguageExact,
        ByCountryCodeExact,
        ByTagExact
    }

    interface DataProvider {
        val originalStationList: List<DataRadioStation>

        fun notifyFilteredStationsChanged(
            status: SearchStatus,
            filteredStations: List<DataRadioStation>?
        )
    }

    private var lastRemoteQuery = ""
    private var lastRemoteSearchStyle = SearchStyle.ByName
    private var lastRemoteResultCount = 0
    private var filteredStationsList: List<DataRadioStation> = emptyList()
    private var lastRemoteSearchStatus = SearchStatus.SUCCESS
    private var searchStyle = SearchStyle.ByName

    private class WeightedStation(
        val station: DataRadioStation,
        val weight: Int
    )

    fun setSearchStyle(searchStyle: SearchStyle) {
        Log.d("FILTER", "Changed search style:$searchStyle")
        this.searchStyle = searchStyle
    }

    private fun searchGlobal(query: String): List<DataRadioStation> {
        Log.d("FILTER", "searchGlobal 1:$query")
        val radioDroidApp = context.applicationContext as RadioDroidApp
        // TODO: use http client with custom timeouts
        val httpClient = radioDroidApp.httpClient

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        val showBroken = sharedPref.getBoolean("show_broken", false)

        val params = hashMapOf(
            "order" to "clickcount",
            "reverse" to "true",
            "hidebroken" to (!showBroken).toString(),
            "limit" to StationFilterHelpers.SEARCH_RESULT_LIMIT.toString()
        )

        var queryEncoded: String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            URLEncoder.encode(query, StandardCharsets.UTF_8)
        } else {
            try {
                @Suppress("DEPRECATION")
                URLEncoder.encode(query, "UTF-8")
            } catch (e: UnsupportedEncodingException) {
                Log.e(TAG, "Error encoding query: ${e.message}")
                lastRemoteSearchStatus = SearchStatus.ERROR
                return ArrayList()
            }
        }
        queryEncoded = queryEncoded.replace("+", "%20")

        val searchUrl = when (searchStyle) {
            SearchStyle.ByName -> "json/stations/byname/$queryEncoded"
            SearchStyle.ByCountryCodeExact -> "json/stations/bycountrycodeexact/$queryEncoded"
            SearchStyle.ByLanguageExact -> "json/stations/bylanguageexact/$queryEncoded"
            SearchStyle.ByTagExact -> "json/stations/bytagexact/$queryEncoded"
        }

        Log.d("FILTER", "searchGlobal 2:$query")

        val resultString = Utils.downloadFeedRelative(httpClient, radioDroidApp, searchUrl, false, params)
        return if (resultString != null) {
            Log.d("FILTER", "searchGlobal 3a:$query")
            try {
                val result = DataRadioStation.DecodeJson(resultString)
                lastRemoteSearchStatus = SearchStatus.SUCCESS
                result
            } catch (e: Exception) {
                Log.e(TAG, "Error decoding search results: ${e.message}")
                lastRemoteSearchStatus = SearchStatus.ERROR
                ArrayList()
            } catch (oom: OutOfMemoryError) {
                Log.e(TAG, "Out of memory decoding search results for query: $query", oom)
                lastRemoteSearchStatus = SearchStatus.ERROR
                ArrayList()
            }
        } else {
            Log.d("FILTER", "searchGlobal 3b:$query")
            lastRemoteSearchStatus = SearchStatus.ERROR
            ArrayList()
        }
    }

    fun clearList() {
        Log.d("FILTER", "forced refetch")
        lastRemoteQuery = ""
    }

    override fun performFiltering(constraint: CharSequence?): FilterResults {
        val query = (constraint?.toString() ?: "").lowercase(Locale.getDefault())
        Log.d("FILTER", "performFiltering() $query")

        if (searchStyle == SearchStyle.ByName &&
            (query.isEmpty() || (query.length < 2 && filterType == FilterType.GLOBAL))
        ) {
            Log.d("FILTER", "performFiltering() 2 $query")
            filteredStationsList = dataProvider.originalStationList
            lastRemoteQuery = ""
        } else {
            Log.d("FILTER", "performFiltering() 3 $query")
            val stationsToFilter: List<DataRadioStation>
            var needsFiltering = false

            if (StationFilterHelpers.shouldReuseRemoteResults(
                    lastRemoteQuery = lastRemoteQuery,
                    newQuery = query,
                    lastSearchSucceeded = lastRemoteSearchStatus != SearchStatus.ERROR,
                    sameSearchStyle = lastRemoteSearchStyle == searchStyle,
                    lastResultCount = lastRemoteResultCount
                )
            ) {
                Log.d("FILTER", "performFiltering() 3a $query lastRemoteQuery=$lastRemoteQuery")
                // We can filter already existing list without making costly http call.
                stationsToFilter = filteredStationsList
                needsFiltering = true
            } else {
                Log.d("FILTER", "performFiltering() 3b $query")
                when (filterType) {
                    FilterType.LOCAL -> {
                        stationsToFilter = dataProvider.originalStationList
                        needsFiltering = true
                    }

                    FilterType.GLOBAL -> {
                        stationsToFilter = searchGlobal(query)
                        needsFiltering = false
                        lastRemoteQuery = query
                        lastRemoteSearchStyle = searchStyle
                        lastRemoteResultCount = stationsToFilter.size
                    }
                }
            }

            if (needsFiltering) {
                Log.d("FILTER", "performFiltering() 4a $query")
                val filteredStations = ArrayList<WeightedStation>()

                for (station in stationsToFilter) {
                    val weight = FuzzySearch.partialRatio(
                        query,
                        station.Name.lowercase(Locale.getDefault())
                    )
                    if (weight > FUZZY_SEARCH_THRESHOLD) {
                        // We will sort stations with similar weight by other metric
                        val compressedWeight = weight / 4
                        filteredStations.add(WeightedStation(station, compressedWeight))
                    }
                }

                filteredStations.sortWith { x, y ->
                    if (x.weight == y.weight) {
                        -x.station.ClickCount.compareTo(y.station.ClickCount)
                    } else {
                        -x.weight.compareTo(y.weight)
                    }
                }

                filteredStationsList = filteredStations.map { it.station }
            } else {
                Log.d("FILTER", "performFiltering() 4b $query")
                filteredStationsList = stationsToFilter
            }
        }

        return FilterResults().apply {
            values = filteredStationsList
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
        dataProvider.notifyFilteredStationsChanged(
            lastRemoteSearchStatus,
            results?.values as? List<DataRadioStation>
        )
    }

    companion object {
        private const val TAG = "StationsFilter"
        private const val FUZZY_SEARCH_THRESHOLD = 55
    }
}
