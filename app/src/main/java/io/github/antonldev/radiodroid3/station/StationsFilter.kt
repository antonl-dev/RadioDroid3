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

    private data class StationResolution(
        val baseStations: List<DataRadioStation>,
        val filterQuery: String,
        val needsFiltering: Boolean
    )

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
            return FilterResults().apply { values = filteredStationsList }
        }

        Log.d("FILTER", "performFiltering() 3 $query")
        val resolution = resolveBaseStations(rawQuery, parsed, effectiveStyle, query, localFilter)
        val hasExtraFilters = parsed.extraTags.isNotEmpty() ||
            parsed.extraCountries.isNotEmpty() ||
            parsed.extraLanguages.isNotEmpty()
        val stationsToFilter = if (hasExtraFilters) {
            resolution.baseStations.filter { StationFilterHelpers.matchesExtraFilters(it, parsed) }
        } else {
            resolution.baseStations
        }

        filteredStationsList = if (resolution.needsFiltering) {
            Log.d("FILTER", "performFiltering() 4a ${resolution.filterQuery}")
            applyFuzzyFilter(stationsToFilter, resolution.filterQuery)
        } else {
            Log.d("FILTER", "performFiltering() 4b $query")
            stationsToFilter
        }

        return FilterResults().apply {
            values = filteredStationsList
        }
    }

    private fun resolveBaseStations(
        rawQuery: String,
        parsed: SearchQueryParser.ParsedQuery,
        effectiveStyle: SearchStyle,
        query: String,
        localFilter: String
    ): StationResolution {
        val canReuseNonNameRemote = effectiveStyle != SearchStyle.ByName &&
            lastRemoteQuery == query &&
            lastRemoteSearchStyle == effectiveStyle &&
            lastRemoteSearchStatus != SearchStatus.ERROR
        val canReuseNameRemote = effectiveStyle == SearchStyle.ByName &&
            StationFilterHelpers.shouldReuseRemoteResults(
                lastRemoteQuery = lastRemoteQuery,
                newQuery = query,
                lastSearchSucceeded = lastRemoteSearchStatus != SearchStatus.ERROR,
                sameSearchStyle = lastRemoteSearchStyle == effectiveStyle,
                lastResultCount = lastRemoteResultCount
            )
        return when {
            canReuseNonNameRemote -> StationResolution(
                baseStations = unfilteredRemoteStations,
                filterQuery = if (localFilter.isNotEmpty()) localFilter else query,
                needsFiltering = localFilter.isNotEmpty()
            )
            canReuseNameRemote -> {
                Log.d("FILTER", "performFiltering() 3a $query lastRemoteQuery=$lastRemoteQuery")
                StationResolution(filteredStationsList, query, needsFiltering = true)
            }
            else -> {
                Log.d("FILTER", "performFiltering() 3b $query")
                when (filterType) {
                    FilterType.LOCAL -> resolveLocalStations(rawQuery, parsed, query)
                    FilterType.GLOBAL -> resolveGlobalStations(effectiveStyle, query, localFilter)
                }
            }
        }
    }

    private fun resolveLocalStations(
        rawQuery: String,
        parsed: SearchQueryParser.ParsedQuery,
        query: String
    ): StationResolution {
        if (parsed.mode == SearchQueryParser.SearchMode.BY_NAME) {
            return StationResolution(dataProvider.originalStationList, query, needsFiltering = true)
        }
        val filtered = StationFilterHelpers.filterLocalStations(dataProvider.originalStationList, rawQuery)
        return StationResolution(filtered, query, needsFiltering = false)
    }

    private fun resolveGlobalStations(
        effectiveStyle: SearchStyle,
        query: String,
        localFilter: String
    ): StationResolution {
        val useDirectory = StationDirectorySyncManager.isDirectoryEnabled(context) &&
            StationDirectorySyncManager.hasSyncedData(context)
        val baseStations = if (useDirectory) {
            searchLocalDirectory(effectiveStyle, query, localFilter).also {
                lastRemoteSearchStatus = SearchStatus.SUCCESS
            }
        } else {
            searchGlobal(query)
        }
        lastRemoteQuery = query
        lastRemoteSearchStyle = effectiveStyle
        lastRemoteResultCount = baseStations.size
        unfilteredRemoteStations = baseStations
        val filterLocal = !useDirectory && localFilter.isNotEmpty()
        return StationResolution(
            baseStations = baseStations,
            filterQuery = if (filterLocal) localFilter else query,
            needsFiltering = filterLocal
        )
    }

    private fun applyFuzzyFilter(
        stationsToFilter: List<DataRadioStation>,
        filterQuery: String
    ): List<DataRadioStation> {
        val filteredStations = ArrayList<WeightedStation>()
        for (station in stationsToFilter) {
            val nameLower = station.Name.lowercase(Locale.getDefault())
            val weight = if (nameLower.contains(filterQuery)) {
                EXACT_SUBSTRING_WEIGHT
            } else {
                FuzzySearch.partialRatio(filterQuery, nameLower)
            }
            if (weight > FUZZY_SEARCH_THRESHOLD) {
                filteredStations.add(WeightedStation(station, weight / WEIGHT_BUCKET_DIVISOR))
            }
        }
        filteredStations.sortWith { x, y ->
            if (x.weight == y.weight) {
                -x.station.ClickCount.compareTo(y.station.ClickCount)
            } else {
                -x.weight.compareTo(y.weight)
            }
        }
        return filteredStations.map { it.station }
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
        private const val EXACT_SUBSTRING_WEIGHT = 100
        private const val WEIGHT_BUCKET_DIVISOR = 4
    }
}
