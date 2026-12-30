package io.github.antonldev.radiodroid3.database

import android.content.Context
import android.database.sqlite.SQLiteException
import android.os.Process
import android.util.Log
import androidx.preference.PreferenceManager
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import io.github.antonldev.radiodroid3.RadioBrowserServerManager
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.service.ConnectivityChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.Reader
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Downloads and stream-parses the Radio Browser directory (`/json/stations`) into Room
 * so Search queries run instantaneously offline/locally, with configurable sync frequency.
 */
object StationDirectorySyncManager {
    private const val TAG = "StationDirectorySync"
    const val PREF_SYNC_FREQUENCY = "directory_sync_frequency"
    const val PREF_SYNC_WIFI_ONLY = "directory_sync_wifi_only"
    const val PREF_LAST_SYNC_MS = "directory_last_sync_ms"
    const val PREF_STATION_COUNT = "directory_station_count"
    const val STARTUP_SYNC_DELAY_MS = 20_000L

    private const val BATCH_SIZE = 500
    private const val PAGE_LIMIT = 5_000
    private const val MAX_OFFSET = 200_000
    private const val STALE_INTERVAL_MULTIPLIER = 3
    private const val THREE_DAYS = 3L
    private const val SEVEN_DAYS = 7L
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 30L
    private val syncInProgress = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncProgressCount = MutableStateFlow(0)
    val syncProgressCount: StateFlow<Int> = _syncProgressCount.asStateFlow()

    fun isDirectoryEnabled(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getString(PREF_SYNC_FREQUENCY, "daily") != "off"
    }

    fun hasSyncedData(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val count = prefs.getInt(PREF_STATION_COUNT, 0)
        if (count <= 0) return false
        val lastSyncMs = prefs.getLong(PREF_LAST_SYNC_MS, 0L)
        val frequency = prefs.getString(PREF_SYNC_FREQUENCY, "daily")
        return isDirectoryFresh(lastSyncMs, System.currentTimeMillis(), frequency)
    }

    internal fun isDirectoryFresh(
        lastSyncMs: Long,
        nowMs: Long,
        frequency: String?
    ): Boolean {
        if (lastSyncMs <= 0L || frequency == "off") return false
        val maxAgeMs = maxOf(
            syncIntervalMs(frequency) * STALE_INTERVAL_MULTIPLIER,
            TimeUnit.DAYS.toMillis(SEVEN_DAYS)
        )
        return (nowMs - lastSyncMs) <= maxAgeMs
    }

    fun syncIntervalMs(frequency: String?): Long {
        return when (frequency) {
            "3days" -> TimeUnit.DAYS.toMillis(THREE_DAYS)
            "weekly" -> TimeUnit.DAYS.toMillis(SEVEN_DAYS)
            "off" -> Long.MAX_VALUE
            else -> TimeUnit.DAYS.toMillis(1)
        }
    }

    fun shouldSyncNow(context: Context, force: Boolean = false): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val frequency = prefs.getString(PREF_SYNC_FREQUENCY, "daily")
        val wifiOnly = prefs.getBoolean(PREF_SYNC_WIFI_ONLY, true)
        val isMetered =
            ConnectivityChecker.getCurrentConnectionType(context) == ConnectivityChecker.ConnectionType.METERED
        val blockedByPrefs = frequency == "off" || (wifiOnly && isMetered)
        if (!force && blockedByPrefs) {
            return false
        }

        val lastSyncMs = prefs.getLong(PREF_LAST_SYNC_MS, 0L)
        return force || lastSyncMs <= 0L || (System.currentTimeMillis() - lastSyncMs) >= syncIntervalMs(frequency)
    }

    fun syncIfNeededAsync(
        context: Context,
        force: Boolean = false,
        initialDelayMs: Long = 0L,
        onComplete: ((Boolean, Int) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        if (!shouldSyncNow(appContext, force)) {
            val savedCount = PreferenceManager.getDefaultSharedPreferences(appContext).getInt(PREF_STATION_COUNT, 0)
            onComplete?.invoke(false, savedCount)
            return
        }
        if (!syncInProgress.compareAndSet(false, true)) {
            return
        }

        scope.launch {
            var success = false
            var count = 0
            try {
                if (!force && initialDelayMs > 0L) {
                    delay(initialDelayMs)
                    if (!shouldSyncNow(appContext, false)) {
                        count = PreferenceManager.getDefaultSharedPreferences(appContext)
                            .getInt(PREF_STATION_COUNT, 0)
                        return@launch
                    }
                }
                _syncProgressCount.value = 0
                _isSyncing.value = true
                val previousPriority = Process.getThreadPriority(Process.myTid())
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                try {
                    count = performSync(appContext)
                    success = count > 0
                } finally {
                    Process.setThreadPriority(previousPriority)
                }
            } catch (e: IOException) {
                Log.w(TAG, "Directory sync failed: ${e.message}", e)
            } catch (e: SQLiteException) {
                Log.w(TAG, "Directory sync failed: ${e.message}", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Directory sync failed: ${e.message}", e)
            } finally {
                _isSyncing.value = false
                syncInProgress.set(false)
                onComplete?.invoke(success, count)
            }
        }
    }

    private fun performSync(context: Context): Int {
        val app = context.applicationContext as RadioDroidApp
        val syncClient = app.httpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val currentServer = RadioBrowserServerManager.getCurrentServer(syncClient, context) ?: return 0

        val db = StationDirectoryDatabase.getDatabase(context)
        val dao = db.stationDirectoryDao()
        var totalInserted = 0

        db.runInTransaction {
            dao.clearAll()
            var offset = 0
            while (offset <= MAX_OFFSET) {
                val url = RadioBrowserServerManager.constructEndpoint(
                    currentServer,
                    "json/stations?limit=$PAGE_LIMIT&offset=$offset"
                )
                val request = Request.Builder().url(url).build()
                var pageCount = 0
                syncClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Directory sync HTTP ${response.code} at offset=$offset")
                    }
                    response.body.charStream().use { stream ->
                        var pageInserted = 0
                        pageCount = streamStationsIntoBatches(stream) { batch ->
                            dao.insertBatch(batch)
                            pageInserted += batch.size
                            _syncProgressCount.value = totalInserted + pageInserted
                            Thread.yield()
                        }
                    }
                }
                totalInserted += pageCount
                if (pageCount < PAGE_LIMIT / 2) {
                    break
                }
                offset += PAGE_LIMIT
            }
        }

        if (totalInserted > 0) {
            PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putLong(PREF_LAST_SYNC_MS, System.currentTimeMillis())
                .putInt(PREF_STATION_COUNT, totalInserted)
                .apply()
        }
        Log.i(TAG, "Directory synced: $totalInserted stations")
        return totalInserted
    }

    internal fun streamStationsIntoBatches(
        reader: Reader,
        batchSize: Int = BATCH_SIZE,
        onBatch: (List<DirectoryStationEntity>) -> Unit
    ): Int {
        val jsonReader = JsonReader(reader)
        jsonReader.setStrictness(com.google.gson.Strictness.LENIENT)
        if (jsonReader.peek() != JsonToken.BEGIN_ARRAY) {
            return 0
        }

        var total = 0
        val batch = ArrayList<DirectoryStationEntity>(batchSize)
        jsonReader.beginArray()
        while (jsonReader.hasNext()) {
            val entity = readStationEntity(jsonReader)
            if (entity != null && entity.stationUuid.isNotBlank() && entity.name.isNotBlank()) {
                batch.add(entity)
                if (batch.size >= batchSize) {
                    onBatch(batch.toList())
                    total += batch.size
                    batch.clear()
                }
            }
        }
        jsonReader.endArray()

        if (batch.isNotEmpty()) {
            onBatch(batch.toList())
            total += batch.size
        }
        return total
    }

    private class StationEntityBuilder {
        var stationUuid = ""
        var changeUuid = ""
        var name = ""
        var url = ""
        var urlResolved = ""
        var homepage = ""
        var favicon = ""
        var country = ""
        var countryCode = ""
        var state = ""
        var tags = ""
        var language = ""
        var votes = 0
        var clickCount = 0
        var clickTrend = 0
        var bitrate = 0
        var codec = ""
        var working = true
        var sslError = false
        var hls = false

        fun build(): DirectoryStationEntity = DirectoryStationEntity(
            stationUuid = stationUuid,
            changeUuid = changeUuid,
            name = name.trim(),
            streamUrl = url,
            streamUrlResolved = urlResolved,
            homePageUrl = homepage,
            iconUrl = favicon,
            country = country,
            countryCode = countryCode,
            state = state,
            tagsAll = tags,
            language = language,
            votes = votes,
            clickCount = clickCount,
            clickTrend = clickTrend,
            bitrate = bitrate,
            codec = codec,
            working = working,
            sslError = sslError,
            hls = hls
        )
    }

    private val stationFieldReaders: Map<String, (StationEntityBuilder, JsonReader) -> Unit> = mapOf(
        "stationuuid" to { b, r -> b.stationUuid = r.nextString() },
        "changeuuid" to { b, r -> b.changeUuid = r.nextString() },
        "name" to { b, r -> b.name = r.nextString() },
        "url" to { b, r -> b.url = r.nextString() },
        "url_resolved" to { b, r -> b.urlResolved = r.nextString() },
        "homepage" to { b, r -> b.homepage = r.nextString() },
        "favicon" to { b, r -> b.favicon = r.nextString() },
        "country" to { b, r -> b.country = r.nextString() },
        "countrycode" to { b, r -> b.countryCode = r.nextString() },
        "state" to { b, r -> b.state = r.nextString() },
        "tags" to { b, r -> b.tags = r.nextString() },
        "language" to { b, r -> b.language = r.nextString() },
        "votes" to { b, r -> b.votes = runCatching { r.nextInt() }.getOrDefault(0) },
        "clickcount" to { b, r -> b.clickCount = runCatching { r.nextInt() }.getOrDefault(0) },
        "clicktrend" to { b, r -> b.clickTrend = runCatching { r.nextInt() }.getOrDefault(0) },
        "bitrate" to { b, r -> b.bitrate = runCatching { r.nextInt() }.getOrDefault(0) },
        "codec" to { b, r -> b.codec = r.nextString() },
        "lastcheckok" to { b, r -> b.working = runCatching { r.nextInt() != 0 }.getOrDefault(true) },
        "ssl_error" to { b, r -> b.sslError = runCatching { r.nextInt() != 0 }.getOrDefault(false) },
        "hls" to { b, r -> b.hls = runCatching { r.nextInt() != 0 }.getOrDefault(false) }
    )

    private fun readStationEntity(reader: JsonReader): DirectoryStationEntity? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        val builder = StationEntityBuilder()
        reader.beginObject()
        while (reader.hasNext()) {
            val fieldName = reader.nextName()
            if (reader.peek() == JsonToken.NULL) {
                reader.nextNull()
                continue
            }
            val fieldReader = stationFieldReaders[fieldName]
            if (fieldReader != null) {
                fieldReader(builder, reader)
            } else {
                reader.skipValue()
            }
        }
        reader.endObject()
        return builder.build()
    }
}
