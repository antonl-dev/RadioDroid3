package io.github.antonldev.radiodroid3.recording

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.Utils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Collections
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/* NOTE: Store recording metadata in the database and match with files on disk for richer info. */
class RecordingsManager(private val context: Context) {
    private val dateFormatter: DateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormatter: DateFormat = SimpleDateFormat("HH-mm", Locale.US)

    private val _savedRecordingsFlow = MutableStateFlow<List<DataRecording>>(emptyList())
    val savedRecordingsFlow: StateFlow<List<DataRecording>> = _savedRecordingsFlow.asStateFlow()

    private inner class RunningRecordableListener(
        private val runningRecordingInfo: RunningRecordingInfo
    ) : RecordableListener {
        private var ended = false

        override fun onBytesAvailable(buffer: ByteArray, offset: Int, length: Int) {
            try {
                runningRecordingInfo.outputStream?.write(buffer, offset, length)
                runningRecordingInfo.bytesWritten += length
            } catch (e: IOException) {
                Log.e(TAG, "Error writing recording bytes", e)
                runningRecordingInfo.recordable?.stopRecording()
            }
        }

        override fun onRecordingEnded() {
            if (ended) {
                return
            }

            ended = true

            try {
                runningRecordingInfo.outputStream?.close()
            } catch (e: IOException) {
                Log.e(TAG, "Error closing recording output stream", e)
            }

            runningRecordingInfo.recordable?.let { stopRecording(it) }
        }
    }

    private val runningRecordingsMap = HashMap<Recordable, RunningRecordingInfo>()
    private val savedRecordingsList = ArrayList<DataRecording>()

    fun record(context: Context, recordable: Recordable) {
        if (!recordable.canRecord()) {
            return
        }

        if (!runningRecordingsMap.containsKey(recordable)) {
            val info = RunningRecordingInfo()
            info.recordable = recordable

            val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            val fileNameFormat = prefs.getString(
                "record_name_formatting",
                context.getString(R.string.settings_record_name_formatting_default)
            ) ?: context.getString(R.string.settings_record_name_formatting_default)

            val formattingArgs = HashMap(recordable.getRecordNameFormattingArgs() ?: emptyMap())

            val calendar = Calendar.getInstance()
            calendar.timeInMillis = System.currentTimeMillis()
            val currentTime = calendar.time

            formattingArgs["date"] = dateFormatter.format(currentTime)
            formattingArgs["time"] = timeFormatter.format(currentTime)

            val recordNum = prefs.getInt("record_num", 1)
            formattingArgs["index"] = recordNum.toString()

            val extension = recordable.getExtension().orEmpty()
            val recordTitle = Utils.formatStringWithNamedArgs(fileNameFormat, formattingArgs)
            info.title = recordTitle
            info.fileName = "$recordTitle.$extension"

            // NOTE: check available disk space here if needed before opening stream
            val outputStream: OutputStream?
            try {
                outputStream = createOutputStream(info, extension)
                info.outputStream = outputStream
            } catch (e: IOException) {
                Log.e(TAG, "Failed to create output stream for recording: ${info.fileName}", e)
                return
            }

            recordable.startRecording(RunningRecordableListener(info))
            runningRecordingsMap[recordable] = info
            prefs.edit().putInt("record_num", recordNum + 1).apply()
        }
    }

    fun stopRecording(recordable: Recordable) {
        recordable.stopRecording()

        val info = runningRecordingsMap.remove(recordable)

        // Finalize MediaStore entry if using modern storage API
        if (info != null && info.mediaStoreUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            finalizeMediaStoreEntry(info)
        }

        updateRecordingsList()
    }

    fun getRecordingInfo(recordable: Recordable): RunningRecordingInfo? =
        runningRecordingsMap[recordable]

    val runningRecordings: Map<Recordable, RunningRecordingInfo>
        get() = Collections.unmodifiableMap(runningRecordingsMap)

    val savedRecordings: List<DataRecording>
        get() = ArrayList(savedRecordingsList)

    /**
     * Creates an OutputStream for recording files.
     * Uses MediaStore API for Android 10+ and legacy file API for older versions.
     */
    @Throws(IOException::class)
    private fun createOutputStream(info: RunningRecordingInfo, extension: String): OutputStream? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            createOutputStreamWithMediaStore(info, extension)
        } else {
            createOutputStreamLegacy(info.fileName)
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    @Throws(IOException::class)
    private fun createOutputStreamWithMediaStore(
        info: RunningRecordingInfo,
        extension: String
    ): OutputStream? {
        val resolver = context.contentResolver

        val contentValues = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, info.fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, getMimeTypeForExtension(extension))
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Recordings")
            put(MediaStore.Audio.Media.IS_PENDING, 1) // Mark as pending during recording
        }

        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: throw IOException("Failed to create MediaStore entry for recording")

        // Store the URI so we can finalize it later
        info.mediaStoreUri = uri

        return resolver.openOutputStream(uri)
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    private fun finalizeMediaStoreEntry(info: RunningRecordingInfo) {
        try {
            val resolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0) // Mark as completed
            }

            val uri = info.mediaStoreUri ?: return
            val updated = resolver.update(uri, contentValues, null, null)
            if (updated > 0) {
                Log.d(TAG, "Successfully finalized MediaStore entry for: ${info.fileName}")
                // Schedule a delayed update to ensure the MediaStore change is visible
                Handler(Looper.getMainLooper()).postDelayed(::updateRecordingsList, MEDIA_STORE_REFRESH_DELAY_MS)
            } else {
                Log.w(TAG, "Failed to finalize MediaStore entry for: ${info.fileName}")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Error finalizing MediaStore entry for: ${info.fileName}", e)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Error finalizing MediaStore entry for: ${info.fileName}", e)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Error finalizing MediaStore entry for: ${info.fileName}", e)
        }
    }

    @Throws(IOException::class)
    private fun createOutputStreamLegacy(fileName: String?): OutputStream {
        val pathRecordings = getRecordDirLegacy()
        val filePath = "$pathRecordings/$fileName"
        return FileOutputStream(filePath)
    }

    private fun getMimeTypeForExtension(extension: String): String {
        return when (extension.lowercase(Locale.ROOT)) {
            "mp3" -> "audio/mpeg"
            "aac" -> "audio/aac"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            else -> "audio/mpeg"
        }
    }

    fun updateRecordingsList() {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Updating recordings list")
        }

        savedRecordingsList.clear()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            updateRecordingsListFromMediaStore()
        } else {
            updateRecordingsListFromFiles()
        }

        savedRecordingsList.sortWith { o1, o2 ->
            (o2.Time?.time ?: 0L).compareTo(o1.Time?.time ?: 0L)
        }
        _savedRecordingsFlow.value = savedRecordingsList.toList()
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    private fun updateRecordingsListFromMediaStore() {
        try {
            val resolver = context.contentResolver

            val projection = arrayOf(
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DATE_MODIFIED,
                MediaStore.Audio.Media.RELATIVE_PATH
            )

            val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf("%${Environment.DIRECTORY_MUSIC}/Recordings%")
            val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"

            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor -> readRecordingsFromCursor(cursor) }
        } catch (e: SecurityException) {
            Log.e(TAG, "Error querying MediaStore for recordings", e)
            updateRecordingsListFromFiles()
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Error querying MediaStore for recordings", e)
            updateRecordingsListFromFiles()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Error querying MediaStore for recordings", e)
            updateRecordingsListFromFiles()
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.Q)
    private fun readRecordingsFromCursor(cursor: android.database.Cursor) {
        val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
        val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

        while (cursor.moveToNext()) {
            val fileName = cursor.getString(nameColumn)
            val dateModified = cursor.getLong(dateColumn) * MS_PER_SECOND // Convert to milliseconds

            val dr = DataRecording().apply {
                Name = fileName
                Time = Date(dateModified)
            }
            savedRecordingsList.add(dr)

            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Found MediaStore recording: $fileName")
            }
        }
    }

    private fun updateRecordingsListFromFiles() {
        val path = getRecordDir()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Updating recordings from $path")
        }

        val folder = File(path)
        val files = folder.listFiles()
        if (files != null) {
            for (f in files) {
                val dr = DataRecording().apply {
                    Name = f.name
                    Time = Date(f.lastModified())
                }
                savedRecordingsList.add(dr)
            }
        } else {
            Log.e(TAG, "Could not enumerate files in recordings directory")
        }
    }

    /**
     * Checks if the app has permission to record audio to storage.
     * @return true if recording is allowed, false otherwise
     */
    fun hasRecordingPermission(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                Utils.hasPermission(context, Manifest.permission.READ_MEDIA_AUDIO)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> true
            else -> {
                Utils.hasPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    /**
     * Gets the permissions needed for recording based on Android version.
     * @return array of permission strings needed
     */
    fun getRequiredPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> emptyArray()
            else -> arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    companion object {
        private const val TAG = "Recordings"
        private const val MEDIA_STORE_REFRESH_DELAY_MS = 1200L
        private const val MS_PER_SECOND = 1000L

        @JvmStatic
        fun getRecordDir(): String = getRecordDirLegacy()

        private fun getRecordDirLegacy(): String {
            val pathRecordings =
                "${Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)}/Recordings"
            val folder = File(pathRecordings)
            if (!folder.exists() && !folder.mkdirs()) {
                Log.e(TAG, "could not create dir:$pathRecordings")
            }
            return pathRecordings
        }
    }
}
