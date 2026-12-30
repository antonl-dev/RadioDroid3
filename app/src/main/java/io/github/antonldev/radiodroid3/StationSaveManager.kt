package io.github.antonldev.radiodroid3

import android.content.Context
import android.util.Log
import io.github.antonldev.radiodroid3.utils.LoadingState
import info.debatty.java.stringsimilarity.Cosine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.station.DataRadioStation
import java.util.Collections
import kotlin.math.max
import kotlin.math.min

/**
 * An ordered list of stations, saved to [store] on every change. Subclasses add the rules of
 * a particular list (favourites, history); [queue][DataRadioStation.queue] of each station
 * points back here for next/previous.
 */
open class StationSaveManager(
    @JvmField protected val context: Context,
    private val store: StationStore
) {

    protected fun interface StationStatusListener {
        fun onStationStatusChanged(station: DataRadioStation, favourite: Boolean)
    }

    @JvmField
    protected var listStations: MutableList<DataRadioStation> = ArrayList()

    @JvmField
    protected var stationStatusListener: StationStatusListener? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _stationsFlow = MutableStateFlow<List<DataRadioStation>>(emptyList())
    val stationsFlow: StateFlow<List<DataRadioStation>> = _stationsFlow.asStateFlow()

    private val _stationUuidsFlow = MutableStateFlow<Set<String>>(emptySet())
    val stationUuidsFlow: StateFlow<Set<String>> = _stationUuidsFlow.asStateFlow()

    @Volatile
    private var stationByUuid: Map<String, DataRadioStation> = emptyMap()

    init {
        load()
    }

    protected fun setStationStatusListener(stationStatusListener: StationStatusListener?) {
        this.stationStatusListener = stationStatusListener
    }

    open fun add(station: DataRadioStation) {
        if (station.queue == null) {
            station.queue = this
        }
        listStations.add(station)
        save()
        notifyStationsChanged()
        stationStatusListener?.onStationStatusChanged(station, true)
    }

    open fun addMultiple(stations: List<DataRadioStation>) {
        for (station in stations) {
            if (station.queue == null) {
                station.queue = this
            }
        }
        listStations.addAll(stations)
        save()
        notifyStationsChanged()
    }

    fun updateStationIcon(stationUuid: String, iconUrl: String): Boolean {
        val idx = listStations.indexOfFirst { it.stationUuid == stationUuid }
        if (idx < 0) return false
        listStations[idx] = listStations[idx].copyWithIconUrl(iconUrl)
        save()
        notifyStationsChanged()
        return true
    }

    fun replaceList(stationsNew: List<DataRadioStation>) {
        val indexByUuid = HashMap<String, Int>(listStations.size)
        for (i in listStations.indices) {
            val uuid = listStations[i].stationUuid
            if (!indexByUuid.containsKey(uuid)) {
                indexByUuid[uuid] = i
            }
        }
        for (stationNew in stationsNew) {
            val idx = indexByUuid[stationNew.stationUuid] ?: continue
            val existingIcon = listStations[idx].iconUrl
            listStations[idx] = if (existingIcon.isNotBlank() && existingIcon != stationNew.iconUrl) {
                stationNew.copyWithIconUrl(existingIcon)
            } else {
                stationNew
            }
        }
        save()
        notifyStationsChanged()
    }

    fun addFront(station: DataRadioStation) {
        if (station.queue == null) {
            station.queue = this
        }
        listStations.add(0, station)
        save()
        notifyStationsChanged()
        stationStatusListener?.onStationStatusChanged(station, true)
    }

    fun addAll(stations: List<DataRadioStation>?) {
        if (stations == null) return
        for (station in stations) {
            station.queue = this
        }
        listStations.addAll(stations)
    }

    fun getLast(): DataRadioStation? =
        if (listStations.isNotEmpty()) listStations[listStations.size - 1] else null

    fun getFirst(): DataRadioStation? =
        if (listStations.isNotEmpty()) listStations[0] else null

    fun getById(id: String): DataRadioStation? = stationByUuid[id]

    fun getNextById(id: String): DataRadioStation? {
        if (listStations.isEmpty()) return null
        val idx = (0 until listStations.size - 1).firstOrNull { listStations[it].stationUuid == id }
        val nextIdx = if (idx != null) idx + 1 else 0
        return listStations[nextIdx]
    }

    fun getPreviousById(id: String): DataRadioStation? {
        if (listStations.isEmpty()) return null
        val idx = (1 until listStations.size).firstOrNull { listStations[it].stationUuid == id }
        val prevIdx = if (idx != null) idx - 1 else listStations.size - 1
        return listStations[prevIdx]
    }

    fun moveWithoutNotify(fromPos: Int, toPos: Int) {
        Collections.rotate(
            listStations.subList(min(fromPos, toPos), max(fromPos, toPos) + 1),
            Integer.signum(fromPos - toPos)
        )
    }

    fun move(fromPos: Int, toPos: Int) {
        if (fromPos !in listStations.indices || toPos !in listStations.indices || fromPos == toPos) {
            return
        }
        moveWithoutNotify(fromPos, toPos)
        save()
        notifyStationsChanged()
    }

    fun getBestNameMatch(query: String): DataRadioStation? {
        var bestStation: DataRadioStation? = null
        val upperQuery = query.uppercase()
        var smallestDistance = Double.MAX_VALUE

        val distMeasure = Cosine() // must be in the loop for some measures (e.g. Sift4)
        for (station in listStations) {
            val distance = distMeasure.distance(station.name.uppercase(), upperQuery)
            if (distance < smallestDistance) {
                bestStation = station
                smallestDistance = distance
            }
        }

        return bestStation
    }

    fun remove(id: String): Int {
        for (i in listStations.indices) {
            val station = listStations[i]
            if (station.stationUuid == id) {
                listStations.removeAt(i)
                save()
                notifyStationsChanged()
                stationStatusListener?.onStationStatusChanged(station, false)
                return i
            }
        }
        return -1
    }

    open fun restore(station: DataRadioStation, pos: Int) {
        station.queue = this
        val safePos = pos.coerceIn(0, listStations.size)
        listStations.add(safePos, station)
        save()
        notifyStationsChanged()
        stationStatusListener?.onStationStatusChanged(station, false)
    }

    fun clear() {
        val oldStations = listStations
        listStations = ArrayList()
        save()
        notifyStationsChanged()
        stationStatusListener?.let { listener ->
            for (station in oldStations) {
                listener.onStationStatusChanged(station, false)
            }
        }
    }

    protected fun notifyStationsChanged() {
        val snapshot = listStations.toList()
        val byUuid = HashMap<String, DataRadioStation>(snapshot.size)
        val uuids = HashSet<String>(snapshot.size)
        for (station in snapshot) {
            if (!byUuid.containsKey(station.stationUuid)) {
                byUuid[station.stationUuid] = station
            }
            uuids.add(station.stationUuid)
        }
        stationByUuid = byUuid
        _stationsFlow.value = snapshot
        _stationUuidsFlow.value = uuids
    }

    fun size(): Int = listStations.size

    fun isEmpty(): Boolean = listStations.isEmpty()

    fun has(id: String): Boolean = getById(id) != null

    private fun hasInvalidUuids(): Boolean = listStations.any { !it.hasValidUuid() }

    fun getList(): List<DataRadioStation> = Collections.unmodifiableList(listStations)

    private fun refreshStationsFromServer() {
        val radioDroidApp = context.applicationContext as RadioDroidApp
        val httpClient = radioDroidApp.httpClient
        LoadingState.setActive(KEY_REFRESH_SAVED, true)

        val savedStations = ArrayList(listStations)
        scope.launch {
            try {
                val stationsToRemove = withContext(Dispatchers.IO) {
                    savedStations.filter { station ->
                        !station.refresh(httpClient, context) &&
                            !station.hasValidUuid() &&
                            station.refreshRetryCount > DataRadioStation.MAX_REFRESH_RETRIES
                    }
                }

                listStations.removeAll(stationsToRemove.toSet())
                save()
                notifyStationsChanged()
            } finally {
                LoadingState.setActive(KEY_REFRESH_SAVED, false)
            }
        }
    }

    open fun load() {
        listStations.clear()

        val stored = store.load()
        if (stored != null) {
            for (station in stored) {
                station.queue = this
            }
            listStations.addAll(stored)
            if (hasInvalidUuids() && Utils.hasAnyConnection(context)) {
                refreshStationsFromServer()
            }
        } else {
            Log.w("SAVE", "load() no stations to load")
        }
        notifyStationsChanged()
    }

    open fun save() {
        store.save(listStations)
    }

    companion object {
        private const val KEY_REFRESH_SAVED = "station_save_manager_refresh"
    }
}
