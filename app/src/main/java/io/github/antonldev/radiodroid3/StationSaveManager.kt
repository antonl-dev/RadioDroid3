package io.github.antonldev.radiodroid3

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.utils.LoadingState
import info.debatty.java.stringsimilarity.Cosine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.M3uParser
import org.json.JSONArray
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FileReader
import java.io.FileWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Reader
import java.io.Writer
import java.util.Collections
import kotlin.math.max
import kotlin.math.min

open class StationSaveManager(@JvmField protected val context: Context) {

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

    protected val M3U_PREFIX = "#RADIOBROWSERUUID:"

    init {
        Load()
    }

    protected open fun getSaveId(): String = "default"

    protected fun setStationStatusListener(stationStatusListener: StationStatusListener?) {
        this.stationStatusListener = stationStatusListener
    }

    open fun add(station: DataRadioStation) {
        if (station.queue == null) {
            station.queue = this
        }
        listStations.add(station)
        Save()
        notifyStationsChanged()
        stationStatusListener?.onStationStatusChanged(station, true)
    }

    fun addMultiple(stations: List<DataRadioStation>) {
        listStations.addAll(stations)
        Save()
        notifyStationsChanged()
    }

    fun updateStationIcon(stationUuid: String, iconUrl: String): Boolean {
        val target = listStations.firstOrNull { it.StationUuid == stationUuid } ?: return false
        target.IconUrl = iconUrl.trim()
        Save()
        notifyStationsChanged()
        return true
    }

    fun replaceList(stationsNew: List<DataRadioStation>) {
        for (stationNew in stationsNew) {
            for (i in listStations.indices) {
                if (listStations[i].StationUuid == stationNew.StationUuid) {
                    listStations[i] = stationNew
                    break
                }
            }
        }
        Save()
        notifyStationsChanged()
    }

    fun addFront(station: DataRadioStation) {
        if (station.queue == null) {
            station.queue = this
        }
        listStations.add(0, station)
        Save()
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

    fun getById(id: String): DataRadioStation? =
        listStations.firstOrNull { id == it.StationUuid }

    fun getNextById(id: String): DataRadioStation? {
        if (listStations.isEmpty()) return null
        for (i in 0 until listStations.size - 1) {
            if (listStations[i].StationUuid == id) {
                return listStations[i + 1]
            }
        }
        return listStations[0]
    }

    fun getPreviousById(id: String): DataRadioStation? {
        if (listStations.isEmpty()) return null
        for (i in 1 until listStations.size) {
            if (listStations[i].StationUuid == id) {
                return listStations[i - 1]
            }
        }
        return listStations[listStations.size - 1]
    }

    fun moveWithoutNotify(fromPos: Int, toPos: Int) {
        Collections.rotate(
            listStations.subList(min(fromPos, toPos), max(fromPos, toPos) + 1),
            Integer.signum(fromPos - toPos)
        )
    }

    fun move(fromPos: Int, toPos: Int) {
        moveWithoutNotify(fromPos, toPos)
        notifyStationsChanged()
    }

    fun getBestNameMatch(query: String): DataRadioStation? {
        var bestStation: DataRadioStation? = null
        val upperQuery = query.uppercase()
        var smallestDistance = Double.MAX_VALUE

        val distMeasure = Cosine() // must be in the loop for some measures (e.g. Sift4)
        for (station in listStations) {
            val distance = distMeasure.distance(station.Name.uppercase(), upperQuery)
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
            if (station.StationUuid == id) {
                listStations.removeAt(i)
                Save()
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
        Save()
        notifyStationsChanged()
        stationStatusListener?.onStationStatusChanged(station, false)
    }

    fun clear() {
        val oldStations = listStations
        listStations = ArrayList()
        Save()
        notifyStationsChanged()
        stationStatusListener?.let { listener ->
            for (station in oldStations) {
                listener.onStationStatusChanged(station, false)
            }
        }
    }

    protected fun notifyStationsChanged() {
        _stationsFlow.value = listStations.toList()
        _stationUuidsFlow.value = listStations.mapTo(HashSet()) { it.StationUuid }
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
                            station.RefreshRetryCount > DataRadioStation.MAX_REFRESH_RETRIES
                    }
                }

                listStations.removeAll(stationsToRemove.toSet())
                Save()
                notifyStationsChanged()
            } finally {
                LoadingState.setActive(KEY_REFRESH_SAVED, false)
            }
        }
    }

    open fun Load() {
        listStations.clear()

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        val str = sharedPref.getString(getSaveId(), null)
        if (str != null) {
            val arr = DataRadioStation.DecodeJson(str)
            for (station in arr) {
                station.queue = this
            }
            listStations.addAll(arr)
            if (hasInvalidUuids() && Utils.hasAnyConnection(context)) {
                refreshStationsFromServer()
            }
        } else {
            Log.w("SAVE", "Load() no stations to load")
        }
        notifyStationsChanged()
    }

    open fun Save() {
        val arr = JSONArray()
        for (station in listStations) {
            arr.put(station.toJson())
        }

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        val str = arr.toString()
        if (BuildConfig.DEBUG) {
            Log.d("SAVE", "wrote: $str")
        }
        sharedPref.edit().putString(getSaveId(), str).commit()
    }

    fun SaveM3U(filePath: String, fileName: String) {
        Toast.makeText(
            context,
            context.resources.getString(R.string.notify_save_playlist_now, filePath, fileName),
            Toast.LENGTH_LONG
        ).show()

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SaveM3UInternal(filePath, fileName)
            }
            if (result) {
                Log.i("SAVE", "OK")
                Toast.makeText(
                    context,
                    context.resources.getString(R.string.notify_save_playlist_ok, filePath, fileName),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Log.i("SAVE", "NOK")
                Toast.makeText(
                    context,
                    context.resources.getString(R.string.notify_save_playlist_nok, filePath, fileName),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun SaveM3USimple(filePath: String, fileName: String) {
        SaveM3U(filePath, fileName)
    }

    fun LoadM3U(filePath: String, fileName: String) {
        Toast.makeText(
            context,
            context.resources.getString(R.string.notify_load_playlist_now, filePath, fileName),
            Toast.LENGTH_LONG
        ).show()

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                LoadM3UInternal(filePath, fileName)
            }
            if (result != null) {
                Log.i("LOAD", "Loaded ${result.size}stations")
                addMultiple(result)
                Toast.makeText(
                    context,
                    context.resources.getString(R.string.notify_load_playlist_ok, result.size, filePath, fileName),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Log.e("LOAD", "Load failed")
                Toast.makeText(
                    context,
                    context.resources.getString(R.string.notify_load_playlist_nok, filePath, fileName),
                    Toast.LENGTH_LONG
                ).show()
            }
            notifyStationsChanged()
        }
    }

    fun LoadM3USimple(reader: Reader, displayName: String) {
        // Use SAF-specific string resource for import notification
        Toast.makeText(
            context,
            context.resources.getString(R.string.notify_load_playlist_now_saf, displayName),
            Toast.LENGTH_LONG
        ).show()

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                LoadM3UReader(reader)
            }
            if (result != null) {
                Log.i("LOAD", "Loaded ${result.size}stations")
                Toast.makeText(
                    context,
                    context.resources.getString(R.string.notify_load_playlist_ok_nf, result.size),
                    Toast.LENGTH_LONG
                ).show()
                addMultiple(result)
            } else {
                Log.e("LOAD", "Load failed")
                Toast.makeText(
                    context,
                    context.resources.getString(R.string.notify_load_playlist_nok, displayName, ""),
                    Toast.LENGTH_LONG
                ).show()
            }
            notifyStationsChanged()
        }
    }

    fun SaveM3UInternal(filePath: String?, fileName: String): Boolean {
        return try {
            // For tests, save to app-specific directory
            if (BuildConfig.DEBUG) {
                val privateFile = File(context.getExternalFilesDir(null), fileName)
                val bw = BufferedWriter(FileWriter(privateFile, false))
                val result = SaveM3UWriter(bw)
                Log.d("SAVE", "Saved to app-specific directory: ${privateFile.absolutePath}")
                return result
            }

            // For Android 10+ use MediaStore API
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return saveM3UUsingMediaStore(fileName)
            }

            // Legacy approach for older Android versions
            val f = File(filePath, fileName)
            val bw = BufferedWriter(FileWriter(f, false))
            val result = SaveM3UWriter(bw)
            MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), null, null)
            result
        } catch (e: IOException) {
            Log.e("SAVE", "File write failed: $e")
            false
        } catch (e: SecurityException) {
            Log.e("SAVE", "File write failed: $e")
            false
        }
    }

    private fun saveM3UUsingMediaStore(fileName: String): Boolean {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "audio/x-mpegurl")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val contentUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                return false
            }
            val fileUri = context.contentResolver.insert(contentUri, values) ?: return false

            context.contentResolver.openOutputStream(fileUri)?.use { os ->
                val writer = OutputStreamWriter(os)
                val result = SaveM3UWriter(writer)

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                context.contentResolver.update(fileUri, values, null, null)

                return result
            }
            false
        } catch (e: IOException) {
            Log.e("SAVE", "MediaStore save failed: $e")
            false
        } catch (e: SecurityException) {
            Log.e("SAVE", "MediaStore save failed: $e")
            false
        }
    }

    fun SaveM3UWriter(bw: Writer): Boolean {
        return try {
            bw.write("#EXTM3U\n")
            for (station in listStations) {
                if (!station.isCustomStation() && station.StationUuid.isNotBlank()) {
                    bw.write("$M3U_PREFIX${station.StationUuid}\n")
                }
                bw.write("#EXTINF:-1,${station.Name}\n")
                bw.write("${station.StreamUrl}\n\n")
            }
            bw.flush()
            bw.close()
            true
        } catch (e: IOException) {
            Log.e("Exception", "File write failed: $e")
            false
        } catch (e: SecurityException) {
            Log.e("Exception", "File write failed: $e")
            false
        }
    }

    fun LoadM3UInternal(filePath: String?, fileName: String): List<DataRadioStation>? {
        if (BuildConfig.DEBUG) {
            tryLoadDebugM3U(filePath, fileName)?.let { return it }
        }

        val f = File(filePath, fileName)
        if (!f.exists()) {
            Log.e("LOAD", "File does not exist: ${f.absolutePath}")
            return null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tryLoadFromMediaStore(fileName)?.let { return it }
        }

        return try {
            LoadM3UReader(FileReader(f))
        } catch (e: IOException) {
            Log.e("LOAD", "Direct file access failed: $e")
            null
        } catch (e: SecurityException) {
            Log.e("LOAD", "Direct file access failed: $e")
            null
        }
    }

    private fun tryLoadDebugM3U(filePath: String?, fileName: String): List<DataRadioStation>? {
        val privateFile = File(context.getExternalFilesDir(null), fileName)
        if (privateFile.exists() && privateFile.canRead()) {
            Log.d("LOAD", "Loading from app-specific directory: ${privateFile.absolutePath}")
            return LoadM3UReader(FileReader(privateFile))
        }
        val externalFile = File(filePath, fileName)
        if (!externalFile.exists()) {
            return null
        }
        return try {
            FileInputStream(externalFile).use { inStream ->
                FileOutputStream(privateFile).use { outStream ->
                    inStream.copyTo(outStream)
                }
            }
            Log.d("LOAD", "Copied test file to app-specific directory: ${privateFile.absolutePath}")
            LoadM3UReader(FileReader(privateFile))
        } catch (e: IOException) {
            Log.w("LOAD", "Failed to copy file: ${e.message}")
            null
        } catch (e: SecurityException) {
            Log.w("LOAD", "Failed to copy file: ${e.message}")
            null
        }
    }

    private fun tryLoadFromMediaStore(fileName: String): List<DataRadioStation>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        return try {
            val contentUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME}=?"
            val selectionArgs = arrayOf(fileName)
            context.contentResolver.query(contentUri, null, selection, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                    val id = cursor.getLong(idColumn)
                    val fileUri = ContentUris.withAppendedId(contentUri, id)
                    val stream = context.contentResolver.openInputStream(fileUri)
                    if (stream != null) {
                        return LoadM3UReader(InputStreamReader(stream))
                    }
                }
            }
            null
        } catch (e: IOException) {
            Log.w("LOAD", "MediaStore approach failed: $e, falling back to direct file access")
            null
        } catch (e: SecurityException) {
            Log.w("LOAD", "MediaStore approach failed: $e, falling back to direct file access")
            null
        } catch (e: IllegalArgumentException) {
            Log.w("LOAD", "MediaStore approach failed: $e, falling back to direct file access")
            null
        }
    }

    internal fun LoadM3UReader(reader: Reader): List<DataRadioStation>? {
        return try {
            val radioDroidApp = context.applicationContext as RadioDroidApp
            val httpClient = radioDroidApp.httpClient
            val entries = BufferedReader(reader).use { br ->
                M3uParser.parse(br.lineSequence())
            }

            val radioBrowserUuids = entries.mapNotNull { entry ->
                entry.uuid?.takeIf { !it.startsWith(DataRadioStation.CUSTOM_UUID_PREFIX) }
            }.distinct()

            val serverStationsByUuid = if (radioBrowserUuids.isNotEmpty()) {
                Utils.getStationsByUuid(httpClient, context, radioBrowserUuids)
                    ?.associateBy { it.StationUuid }
                    ?: emptyMap()
            } else {
                emptyMap()
            }

            val imported = ArrayList<DataRadioStation>()
            for (entry in entries) {
                val uuid = entry.uuid
                val serverStation = if (uuid != null) serverStationsByUuid[uuid] else null
                if (serverStation != null) {
                    serverStation.queue = this
                    imported.add(serverStation)
                } else {
                    val streamUrl = entry.streamUrl?.trim().orEmpty()
                    if (streamUrl.isNotEmpty()) {
                        val customStation = DataRadioStation.createCustom(
                            name = entry.name ?: streamUrl,
                            streamUrl = streamUrl
                        )
                        customStation.queue = this
                        imported.add(customStation)
                    }
                }
            }

            if (imported.isEmpty() && radioBrowserUuids.isNotEmpty()) {
                Log.w("LOAD", "No stations loaded from M3U file")
            }
            imported
        } catch (e: IOException) {
            Log.e("LOAD", "File read failed: $e")
            null
        } catch (e: SecurityException) {
            Log.e("LOAD", "File read failed: $e")
            null
        }
    }

    companion object {
        private const val KEY_REFRESH_SAVED = "station_save_manager_refresh"

        @JvmStatic
        fun getSaveDir(): String? {
            return if (BuildConfig.DEBUG || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                null
            } else {
                @Suppress("DEPRECATION")
                val path = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).toString()
                val folder = File(path)
                if (!folder.exists() && !folder.mkdirs()) {
                    Log.e("SAVE", "could not create dir:$path")
                }
                path
            }
        }
    }
}
