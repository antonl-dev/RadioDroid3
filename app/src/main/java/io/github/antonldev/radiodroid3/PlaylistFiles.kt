package io.github.antonldev.radiodroid3

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.M3uImporter
import io.github.antonldev.radiodroid3.station.M3uWriter
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FileReader
import java.io.FileWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.Writer

/**
 * Where M3U playlists picked by path live: the app-specific directory in debug builds (no
 * storage permission needed), Downloads through MediaStore on Android 10+, the path itself
 * before that. Calls block; run them off the main thread.
 */
class PlaylistFiles(
    private val context: Context,
    private val importer: M3uImporter
) {

    /** Writes [stations] to [writer] and closes it; returns false when writing failed. */
    fun write(stations: List<DataRadioStation>, writer: Writer): Boolean = try {
        writer.use { M3uWriter.write(stations, it) }
        true
    } catch (e: IOException) {
        Log.e(TAG_SAVE, "File write failed: $e")
        false
    } catch (e: SecurityException) {
        Log.e(TAG_SAVE, "File write failed: $e")
        false
    }

    fun write(stations: List<DataRadioStation>, filePath: String?, fileName: String): Boolean = try {
        when {
            BuildConfig.DEBUG -> {
                val privateFile = File(context.getExternalFilesDir(null), fileName)
                Log.d(TAG_SAVE, "Saving to app-specific directory: ${privateFile.absolutePath}")
                write(stations, BufferedWriter(FileWriter(privateFile, false)))
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> writeToMediaStore(stations, fileName)
            else -> {
                val file = File(filePath, fileName)
                val saved = write(stations, BufferedWriter(FileWriter(file, false)))
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
                saved
            }
        }
    } catch (e: IOException) {
        Log.e(TAG_SAVE, "File write failed: $e")
        false
    } catch (e: SecurityException) {
        Log.e(TAG_SAVE, "File write failed: $e")
        false
    }

    /** Returns the stations of the playlist, or null when it cannot be found or read. */
    fun read(filePath: String?, fileName: String): List<DataRadioStation>? {
        val debugCopy = if (BuildConfig.DEBUG) readDebugCopy(filePath, fileName) else null
        val file = File(filePath, fileName)
        return when {
            debugCopy != null -> debugCopy
            !file.exists() -> {
                Log.e(TAG_LOAD, "File does not exist: ${file.absolutePath}")
                null
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> readFromMediaStore(fileName) ?: readFile(file)
            else -> readFile(file)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeToMediaStore(stations: List<DataRadioStation>, fileName: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "audio/x-mpegurl")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val contentUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val fileUri = resolver.insert(contentUri, values) ?: return false
        val saved = resolver.openOutputStream(fileUri)?.let { write(stations, OutputStreamWriter(it)) }
        if (saved != null) {
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(fileUri, values, null, null)
        }
        return saved == true
    }

    private fun readFile(file: File): List<DataRadioStation>? = try {
        importer.import(FileReader(file))
    } catch (e: IOException) {
        Log.e(TAG_LOAD, "Direct file access failed: $e")
        null
    } catch (e: SecurityException) {
        Log.e(TAG_LOAD, "Direct file access failed: $e")
        null
    }

    /** Debug builds read a copy in the app-specific directory, made on first import. */
    private fun readDebugCopy(filePath: String?, fileName: String): List<DataRadioStation>? {
        val privateFile = File(context.getExternalFilesDir(null), fileName)
        val externalFile = File(filePath, fileName)
        return when {
            privateFile.exists() && privateFile.canRead() -> {
                Log.d(TAG_LOAD, "Loading from app-specific directory: ${privateFile.absolutePath}")
                readFile(privateFile)
            }
            !externalFile.exists() -> null
            else -> copyThenRead(externalFile, privateFile)
        }
    }

    private fun copyThenRead(source: File, copy: File): List<DataRadioStation>? = try {
        FileInputStream(source).use { input ->
            FileOutputStream(copy).use { output -> input.copyTo(output) }
        }
        Log.d(TAG_LOAD, "Copied test file to app-specific directory: ${copy.absolutePath}")
        readFile(copy)
    } catch (e: IOException) {
        Log.w(TAG_LOAD, "Failed to copy file: ${e.message}")
        null
    } catch (e: SecurityException) {
        Log.w(TAG_LOAD, "Failed to copy file: ${e.message}")
        null
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun readFromMediaStore(fileName: String): List<DataRadioStation>? = try {
        val resolver = context.contentResolver
        val contentUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME}=?"
        val id = resolver.query(contentUri, null, selection, arrayOf(fileName), null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)) else null
        }
        id?.let { resolver.openInputStream(ContentUris.withAppendedId(contentUri, it)) }
            ?.let { importer.import(InputStreamReader(it)) }
    } catch (e: IOException) {
        Log.w(TAG_LOAD, "MediaStore approach failed: $e, falling back to direct file access")
        null
    } catch (e: SecurityException) {
        Log.w(TAG_LOAD, "MediaStore approach failed: $e, falling back to direct file access")
        null
    } catch (e: IllegalArgumentException) {
        Log.w(TAG_LOAD, "MediaStore approach failed: $e, falling back to direct file access")
        null
    }

    private companion object {
        const val TAG_SAVE = "SAVE"
        const val TAG_LOAD = "LOAD"
    }
}
