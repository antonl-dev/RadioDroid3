package io.github.antonldev.radiodroid3.station

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.preference.PreferenceManager
import me.xdrop.fuzzywuzzy.FuzzySearch
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.database.StationDirectoryDatabase
import io.github.antonldev.radiodroid3.database.StationDirectorySyncManager
import io.github.antonldev.radiodroid3.utils.CustomFilter
import org.json.JSONException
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
    private var unfilteredRemoteStations: List<DataRadioStation> = emptyList()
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

    private fun searchLocalDirectory(
        style: SearchStyle,
        query: String,
        localFilter: String
    ): List<DataRadioStation> {
        val showBroken = PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean("show_broken", false)
        val dao = StationDirectoryDatabase.getDatabase(context).stationDirectoryDao()
        val entities = when (style) {
            SearchStyle.ByName -> dao.searchByName(query, showBroken, StationFilterHelpers.SEARCH_RESULT_LIMIT)
            SearchStyle.ByTagExact ->
                dao.searchByTag(query, localFilter, showBroken, StationFilterHelpers.SEARCH_RESULT_LIMIT)
            SearchStyle.ByCountryCodeExact ->
                dao.searchByCountry(query, localFilter, showBroken, StationFilterHelpers.SEARCH_RESULT_LIMIT)
            SearchStyle.ByLanguageExact ->
                dao.searchByLanguage(query, localFilter, showBroken, StationFilterHelpers.SEARCH_RESULT_LIMIT)
        }
        return entities.map { it.toDataRadioStation() }
    }

    private fun searchGlobal(query: String): List<DataRadioStation> {
        Log.d("FILTER", "searchGlobal 1:$query")
        val radioDroidApp = context.applicationContext as RadioDroidApp
        // NOTE: uses shared app httpClient timeouts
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
            } catch (e: JSONException) {
                Log.e(TAG, "Error decoding search results: ${e.message}")
                lastRemoteSearchStatus = SearchStatus.ERROR
                ArrayList()
            } catch (e: IllegalArgumentException) {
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
        unfilteredRemoteStations = emptyList()
    }

    override fun performFiltering(constraint: CharSequence?): FilterResults {
        val rawQuery = constraint?.toString() ?: ""
        val parsed = SearchQueryParser.parse(rawQuery)
        val effectiveStyle = when (parsed.mode) {
            SearchQueryParser.SearchMode.BY_TAG -> SearchStyle.ByTagExact
            SearchQueryParser.SearchMode.BY_COUNTRY -> SearchStyle.ByCountryCodeExact
            SearchQueryParser.SearchMode.BY_LANGUAGE -> SearchStyle.ByLanguageExact
            SearchQueryParser.SearchMode.BY_NAME -> searchStyle
        }
        searchStyle = effectiveStyle

        val query = parsed.remoteQuery.lowercase(Locale.getDefault())
        val localFilter = parsed.localNameFilter.lowercase(Locale.getDefault())
        Log.d("FILTER", "performFiltering() style=$effectiveStyle remote='$query' local='$localFilter'")

        val isTooShortGlobalQuery = query.length < 2 && filterType == FilterType.GLOBAL
        if (effectiveStyle == SearchStyle.ByName && (query.isEmpty() || isTooShortGlobalQuery)) {
            Log.d("FILTER", "performFiltering() 2 $query")
            filteredStationsList = dataProvider.originalStationList
            lastRemoteQuery = ""
            unfilteredRemoteStations = emptyList()
        } else {
            Log.d("FILTER", "performFiltering() 3 $query")
            val baseStations: List<DataRadioStation>
            var filterQuery = query
            var needsFiltering = false

            val canReuseNonNameRemote = effectiveStyle != SearchStyle.ByName &&
                lastRemoteQuery == query &&
                lastRemoteSearchStyle == effectiveStyle
            if (canReuseNonNameRemote && lastRemoteSearchStatus != SearchStatus.ERROR) {
                // Same tag/country/language query: reuse unfiltered remote list and apply localFilter if any.
                baseStations = unfilteredRemoteStations
                if (localFilter.isNotEmpty()) {
                    filterQuery = localFilter
                    needsFiltering = true
                }
            } else if (effectiveStyle == SearchStyle.ByName &&
                StationFilterHelpers.shouldReuseRemoteResults(
                    lastRemoteQuery = lastRemoteQuery,
                    newQuery = query,
                    lastSearchSucceeded = lastRemoteSearchStatus != SearchStatus.ERROR,
                    sameSearchStyle = lastRemoteSearchStyle == effectiveStyle,
                    lastResultCount = lastRemoteResultCount
                )
            ) {
                Log.d("FILTER", "performFiltering() 3a $query lastRemoteQuery=$lastRemoteQuery")
                baseStations = filteredStationsList
                needsFiltering = true
            } else {
                Log.d("FILTER", "performFiltering() 3b $query")
                when (filterType) {
                    FilterType.LOCAL -> {
                        if (parsed.mode == SearchQueryParser.SearchMode.BY_NAME) {
                            baseStations = dataProvider.originalStationList
                            needsFiltering = true
                        } else {
                            baseStations = StationFilterHelpers.filterLocalStations(
                                dataProvider.originalStationList,
                                rawQuery
                            )
                            needsFiltering = false
                        }
                    }

                    FilterType.GLOBAL -> {
                        if (StationDirectorySyncManager.isDirectoryEnabled(context) &&
                            StationDirectorySyncManager.hasSyncedData(context)
                        ) {
                            baseStations = searchLocalDirectory(effectiveStyle, query, localFilter)
                            lastRemoteQuery = query
                            lastRemoteSearchStyle = effectiveStyle
                            lastRemoteResultCount = baseStations.size
                            unfilteredRemoteStations = baseStations
                            lastRemoteSearchStatus = SearchStatus.SUCCESS
                        } else {
                            baseStations = searchGlobal(query)
                            lastRemoteQuery = query
                            lastRemoteSearchStyle = effectiveStyle
                            lastRemoteResultCount = baseStations.size
                            unfilteredRemoteStations = baseStations
                            if (localFilter.isNotEmpty()) {
                                filterQuery = localFilter
                                needsFiltering = true
                            }
                        }
                    }
                }
            }

            val stationsToFilter = if (
                parsed.extraTags.isNotEmpty() ||
                parsed.extraCountries.isNotEmpty() ||
                parsed.extraLanguages.isNotEmpty()
            ) {
                baseStations.filter { StationFilterHelpers.matchesExtraFilters(it, parsed) }
            } else {
                baseStations
            }

            if (needsFiltering) {
                Log.d("FILTER", "performFiltering() 4a $filterQuery")
                val filteredStations = ArrayList<WeightedStation>()

                for (station in stationsToFilter) {
                    val nameLower = station.Name.lowercase(Locale.getDefault())
                    val weight = if (nameLower.contains(filterQuery)) {
                        100
                    } else {
                        FuzzySearch.partialRatio(filterQuery, nameLower)
                    }
                    if (weight > FUZZY_SEARCH_THRESHOLD) {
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
