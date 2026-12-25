package io.github.antonldev.radiodroid3.station

import android.util.Log
import java.io.BufferedReader
import java.io.IOException
import java.io.Reader

/**
 * Turns an M3U playlist into stations. Entries carrying a radio-browser UUID are replaced by
 * the server's current copy, found through [lookupByUuid] in a single request; the other
 * entries become custom stations built from their stream URL.
 */
class M3uImporter(
    private val lookupByUuid: (List<String>) -> List<DataRadioStation>?
) {

    /** Reads and closes [reader]; returns null when it cannot be read. */
    fun import(reader: Reader): List<DataRadioStation>? {
        val entries = readEntries(reader) ?: return null

        val radioBrowserUuids = entries.mapNotNull { entry ->
            entry.uuid?.takeIf { !it.startsWith(DataRadioStation.CUSTOM_UUID_PREFIX) }
        }.distinct()

        val serverStationsByUuid = if (radioBrowserUuids.isEmpty()) {
            emptyMap()
        } else {
            lookupByUuid(radioBrowserUuids)?.associateBy { it.stationUuid }.orEmpty()
        }

        val imported = entries.mapNotNull { resolve(it, serverStationsByUuid) }
        if (imported.isEmpty() && radioBrowserUuids.isNotEmpty()) {
            Log.w(TAG, "No stations loaded from M3U file")
        }
        return imported
    }

    private fun readEntries(reader: Reader): List<M3uParser.Entry>? = try {
        BufferedReader(reader).use { M3uParser.parse(it.lineSequence()) }
    } catch (e: IOException) {
        Log.e(TAG, "File read failed: $e")
        null
    } catch (e: SecurityException) {
        Log.e(TAG, "File read failed: $e")
        null
    }

    private fun resolve(
        entry: M3uParser.Entry,
        serverStationsByUuid: Map<String, DataRadioStation>
    ): DataRadioStation? {
        val serverStation = entry.uuid?.let { serverStationsByUuid[it] }
        if (serverStation != null) return serverStation
        val streamUrl = entry.streamUrl?.trim().orEmpty()
        return if (streamUrl.isEmpty()) {
            null
        } else {
            DataRadioStation.createCustom(name = entry.name ?: streamUrl, streamUrl = streamUrl)
        }
    }

    private companion object {
        const val TAG = "LOAD"
    }
}
