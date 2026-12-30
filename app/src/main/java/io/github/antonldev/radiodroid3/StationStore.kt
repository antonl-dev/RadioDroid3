package io.github.antonldev.radiodroid3

import android.content.Context
import android.util.Log
import androidx.annotation.RawRes
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.station.DataRadioStation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray

/** Where a [StationSaveManager] keeps its stations between runs. */
interface StationStore {
    /** The saved stations, or null when nothing was saved yet. */
    fun load(): List<DataRadioStation>?

    fun save(stations: List<DataRadioStation>)
}

/** Stations as a JSON array under [key] in the default shared preferences. */
@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesStationStore(private val context: Context, private val key: String) : StationStore {

    private val appContext = context.applicationContext ?: context
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    override fun load(): List<DataRadioStation>? =
        PreferenceManager.getDefaultSharedPreferences(appContext).getString(key, null)
            ?.let { DataRadioStation.decodeJson(it) }

    override fun save(stations: List<DataRadioStation>) {
        // Snapshot synchronously on the caller thread, then serialize and commit off the main thread.
        val snapshot = stations.toList()
        saveScope.launch {
            val json = JSONArray()
            for (station in snapshot) {
                json.put(station.toJson())
            }
            val str = json.toString()
            if (BuildConfig.DEBUG) {
                Log.d("SAVE", "wrote ${snapshot.size} stations for $key")
            }
            PreferenceManager.getDefaultSharedPreferences(appContext)
                .edit()
                .putString(key, str)
                .commit()
        }
    }
}

/** Read-only stations bundled as a JSON raw resource. */
class RawResourceStationStore(private val context: Context, @RawRes private val resId: Int) : StationStore {

    override fun load(): List<DataRadioStation> =
        context.resources.openRawResource(resId).bufferedReader().use { DataRadioStation.decodeJson(it.readText()) }

    override fun save(stations: List<DataRadioStation>) {
        // Bundled stations are not modified.
    }
}

/** Stations kept only for the lifetime of the store, e.g. the queue of a station list. */
class InMemoryStationStore(initial: List<DataRadioStation>? = null) : StationStore {
    private var stations: List<DataRadioStation>? = initial?.toList()

    override fun load(): List<DataRadioStation>? = stations

    override fun save(stations: List<DataRadioStation>) {
        this.stations = stations.toList()
    }
}
