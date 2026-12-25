package io.github.antonldev.radiodroid3.station

import androidx.lifecycle.ViewModel

/**
 * Per-fragment ViewModel caching decoded & filtered URL feed results
 * so configuration changes don't re-decode raw station JSON.
 */
class StationsFeedViewModel : ViewModel() {
    data class ParsedFeed(
        val rawResult: String,
        val allStations: List<DataRadioStation>,
        val filteredStations: List<DataRadioStation>
    )

    private var cached: ParsedFeed? = null

    fun parseOrGetCached(rawResult: String, showBroken: Boolean): ParsedFeed {
        val current = cached
        if (current != null && current.rawResult === rawResult) {
            return current
        }
        val decoded = DataRadioStation.decodeJson(rawResult)
        val filtered = ArrayList<DataRadioStation>(decoded.size)
        for (station in decoded) {
            if (showBroken || (station.Working && !station.SslError)) {
                filtered.add(station)
            }
        }
        return ParsedFeed(rawResult, decoded, filtered).also { cached = it }
    }
}
