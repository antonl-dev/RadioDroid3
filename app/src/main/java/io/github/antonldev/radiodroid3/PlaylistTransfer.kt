package io.github.antonldev.radiodroid3

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import io.github.antonldev.radiodroid3.station.M3uImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Reader
import java.io.Writer

/**
 * Exports a station list to an M3U playlist and imports playlists into one, reporting progress
 * and outcome as toasts. File work runs off the main thread; imported stations are added
 * on the main thread.
 */
class PlaylistTransfer(
    private val context: Context,
    private val importer: M3uImporter = M3uImporter { uuids ->
        val app = context.applicationContext as RadioDroidApp
        Utils.getStationsByUuid(app.httpClient, context, uuids)
    },
    private val files: PlaylistFiles = PlaylistFiles(context, importer),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) {

    /** Writes [stations] to [writer] and closes it; returns false when writing failed. */
    fun export(stations: StationSaveManager, writer: Writer): Boolean = files.write(stations.getList(), writer)

    fun export(stations: StationSaveManager, filePath: String, fileName: String) {
        toast(R.string.notify_save_playlist_now, filePath, fileName)
        val snapshot = stations.getList().toList()
        scope.launch {
            val saved = withContext(Dispatchers.IO) { files.write(snapshot, filePath, fileName) }
            Log.i(TAG, if (saved) "Saved playlist" else "Saving playlist failed")
            val outcome = if (saved) R.string.notify_save_playlist_ok else R.string.notify_save_playlist_nok
            toast(outcome, filePath, fileName)
        }
    }

    /** Imports the playlist read from [reader] into [stations]; [displayName] names it in toasts. */
    fun import(stations: StationSaveManager, reader: Reader, displayName: String) {
        toast(R.string.notify_load_playlist_now_saf, displayName)
        scope.launch {
            val imported = withContext(Dispatchers.IO) { importer.import(reader) }
            if (imported != null) {
                Log.i(TAG, "Loaded ${imported.size} stations")
                toast(R.string.notify_load_playlist_ok_nf, imported.size)
                stations.addMultiple(imported)
            } else {
                Log.e(TAG, "Loading playlist failed")
                toast(R.string.notify_load_playlist_nok, displayName, "")
            }
        }
    }

    fun import(stations: StationSaveManager, filePath: String, fileName: String) {
        toast(R.string.notify_load_playlist_now, filePath, fileName)
        scope.launch {
            val imported = withContext(Dispatchers.IO) { files.read(filePath, fileName) }
            if (imported != null) {
                Log.i(TAG, "Loaded ${imported.size} stations")
                stations.addMultiple(imported)
                toast(R.string.notify_load_playlist_ok, imported.size, filePath, fileName)
            } else {
                Log.e(TAG, "Loading playlist failed")
                toast(R.string.notify_load_playlist_nok, filePath, fileName)
            }
        }
    }

    private fun toast(@StringRes message: Int, vararg args: Any) {
        Toast.makeText(context, context.resources.getString(message, *args), Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val TAG = "PlaylistTransfer"
    }
}
