package io.github.antonldev.radiodroid3.service

import android.util.Log
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.station.DataRadioStation
import java.net.URLEncoder

/** Station search for media browsers such as Android Auto. */
internal object AutoSearch {
    private const val TAG = "AutoSearch"
    const val RESULT_LIMIT = 50

    /** Stations of the latest search by UUID, so a picked result can be played. */
    @Volatile
    var latestResults: Map<String, DataRadioStation> = emptyMap()
        private set

    /**
     * Searches the user's favourites and history by name, then radio-browser.info. Blocking:
     * call it off the main thread. Remote failures leave only the local matches.
     */
    fun search(app: RadioDroidApp, query: String): List<DataRadioStation> {
        val showBroken = PreferenceManager.getDefaultSharedPreferences(app).getBoolean("show_broken", false)
        val params = mapOf(
            "order" to "clickcount",
            "reverse" to "true",
            "hidebroken" to (!showBroken).toString(),
            "limit" to RESULT_LIMIT.toString()
        )
        val remote = if (query.isBlank()) {
            emptyList()
        } else {
            val json = Utils.downloadFeedRelative(app.httpClient, app, remotePath(query), false, params)
            runCatching { DataRadioStation.decodeJson(json) }
                .onFailure { Log.e(TAG, "Could not decode search results", it) }
                .getOrDefault(emptyList())
        }
        val results = combine(
            query,
            app.favouriteManager.getList(),
            app.historyManager.getList(),
            remote,
            RESULT_LIMIT
        )
        latestResults = results.associateBy { it.StationUuid }
        return results
    }

    /**
     * Favourites, then history, whose name contains [query], then [remote] results; each station
     * once, at most [limit].
     */
    fun combine(
        query: String,
        favourites: List<DataRadioStation>,
        history: List<DataRadioStation>,
        remote: List<DataRadioStation>,
        limit: Int
    ): List<DataRadioStation> {
        val needle = query.trim()
        val local = if (needle.isEmpty()) {
            emptyList()
        } else {
            (favourites + history).filter { it.Name.contains(needle, ignoreCase = true) }
        }
        return (local + remote).distinctBy { it.StationUuid }.take(limit)
    }

    /** radio-browser.info path of a name search, with [query] encoded as one path segment. */
    fun remotePath(query: String): String =
        "json/stations/byname/" + URLEncoder.encode(query, "UTF-8").replace("+", "%20")
}
