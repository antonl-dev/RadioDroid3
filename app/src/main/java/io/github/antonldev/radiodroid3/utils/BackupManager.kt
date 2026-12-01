package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.net.Uri
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    private const val KEY_VERSION = "version"
    private const val KEY_FAVORITES = "favorites"
    private const val KEY_HISTORY = "history"

    fun exportBackup(context: Context, uri: Uri): Result<Pair<Int, Int>> = runCatching {
        val app = context.applicationContext as RadioDroidApp
        val favorites = app.favouriteManager.getList()
        val history = app.historyManager.getList()

        val root = JSONObject().apply {
            put(KEY_VERSION, 1)
            put(KEY_FAVORITES, encodeStations(favorites))
            put(KEY_HISTORY, encodeStations(history))
        }

        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open output stream")

        favorites.size to history.size
    }

    fun importBackup(context: Context, uri: Uri): Result<Pair<Int, Int>> = runCatching {
        val app = context.applicationContext as RadioDroidApp
        val jsonText = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Unable to open backup file")

        val root = JSONObject(jsonText)
        val favArray = root.optJSONArray(KEY_FAVORITES) ?: JSONArray()
        val histArray = root.optJSONArray(KEY_HISTORY) ?: JSONArray()

        val importedFavs = DataRadioStation.DecodeJson(favArray.toString())
            .filter { !app.favouriteManager.has(it.StationUuid) }
        val importedHist = DataRadioStation.DecodeJson(histArray.toString())
            .filter { !app.historyManager.has(it.StationUuid) }

        if (importedFavs.isNotEmpty()) {
            app.favouriteManager.addMultiple(importedFavs)
        }
        if (importedHist.isNotEmpty()) {
            app.historyManager.addMultiple(importedHist)
        }

        importedFavs.size to importedHist.size
    }

    private fun encodeStations(stations: List<DataRadioStation>): JSONArray {
        val array = JSONArray()
        for (station in stations) {
            station.toJson()?.let { array.put(it) }
        }
        return array
    }
}
