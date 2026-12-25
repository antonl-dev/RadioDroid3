package io.github.antonldev.radiodroid3

import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import io.github.antonldev.radiodroid3.ui.components.showMaterialConfirmDialog
import com.rustamg.filedialogs.FileDialog
import com.rustamg.filedialogs.OpenFileDialog
import com.rustamg.filedialogs.SaveFileDialog
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.ui.components.showMaterialSleepTimerDialog
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Helper dialogs and M3U import/export handlers extracted from [ActivityMain].
 */
internal object MainActivityDialogs {
    private const val TAG = "MainActivityDialogs"

    fun savePlaylistToUri(
        activity: ActivityMain,
        uri: Uri,
        selectedMenuItem: Int
    ) {
        Log.d(TAG, "Chosen save path: $uri")
        val stations = playlistSource(activity, selectedMenuItem) ?: return
        try {
            activity.contentResolver.openOutputStream(uri)?.let { os ->
                PlaylistTransfer(activity.applicationContext).export(stations, OutputStreamWriter(os))
            }
        } catch (e: IOException) {
            Log.e(TAG, "Unable to write to file $e")
        } catch (e: SecurityException) {
            Log.e(TAG, "Unable to write to file $e")
        }
    }

    fun loadPlaylistFromUri(
        activity: ActivityMain,
        uri: Uri
    ) {
        Log.d(TAG, "Chosen load path: $uri")
        val favouriteManager = (activity.application as RadioDroidApp).favouriteManager
        try {
            activity.contentResolver.openInputStream(uri)?.let { isStream ->
                val reader = InputStreamReader(isStream)
                val displayName = resolveDisplayName(activity, uri)
                PlaylistTransfer(activity.applicationContext).import(favouriteManager, reader, displayName)
            }
        } catch (e: IOException) {
            Log.e(TAG, "Unable to load from file $e")
        } catch (e: SecurityException) {
            Log.e(TAG, "Unable to load from file $e")
        }
    }

    /** The list shown under [selectedMenuItem] that can be exported, if any. */
    private fun playlistSource(activity: ActivityMain, selectedMenuItem: Int): StationSaveManager? {
        val radioDroidApp = activity.application as RadioDroidApp
        return when (selectedMenuItem) {
            R.id.nav_item_starred -> radioDroidApp.favouriteManager
            R.id.nav_item_history -> radioDroidApp.historyManager
            else -> null
        }
    }

    private fun resolveDisplayName(activity: ActivityMain, uri: Uri): String {
        return try {
            activity.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return ""
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) cursor.getString(nameIndex) ?: "" else ""
            } ?: ""
        } catch (e: SecurityException) {
            Log.e(TAG, "Unable to get display name from SAF Uri", e)
            ""
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Unable to get display name from SAF Uri", e)
            ""
        }
    }

    fun handleFileSelected(
        activity: ActivityMain,
        dialog: FileDialog,
        file: File,
        selectedMenuItem: Int
    ) {
        try {
            Log.i("MAIN", "save to ${file.parent}/${file.name}")
            val transfer = PlaylistTransfer(activity.applicationContext)
            val parentPath = file.parent ?: ""
            if (dialog is SaveFileDialog) {
                playlistSource(activity, selectedMenuItem)?.let { transfer.export(it, parentPath, file.name) }
            } else if (dialog is OpenFileDialog) {
                val favouriteManager = (activity.application as RadioDroidApp).favouriteManager
                transfer.import(favouriteManager, parentPath, file.name)
            }
        } catch (e: IOException) {
            Log.e("MAIN", e.toString())
        } catch (e: SecurityException) {
            Log.e("MAIN", e.toString())
        }
    }

    fun confirmDeleteHistory(activity: ActivityMain) {
        showMaterialConfirmDialog(
            context = activity,
            message = activity.getString(R.string.alert_delete_history),
            confirmText = activity.getString(R.string.yes),
            cancelText = activity.getString(R.string.no)
        ) {
            val radioDroidApp = activity.application as RadioDroidApp
            radioDroidApp.historyManager.clear()
            Toast.makeText(
                activity.applicationContext,
                activity.getString(R.string.notify_deleted_history),
                Toast.LENGTH_SHORT
            ).show()
            activity.recreate()
        }
    }

    fun confirmDeleteFavorites(activity: ActivityMain) {
        showMaterialConfirmDialog(
            context = activity,
            message = activity.getString(R.string.alert_delete_favorites),
            confirmText = activity.getString(R.string.yes),
            cancelText = activity.getString(R.string.no)
        ) {
            val radioDroidApp = activity.application as RadioDroidApp
            radioDroidApp.favouriteManager.clear()
            Toast.makeText(
                activity.applicationContext,
                activity.getString(R.string.notify_deleted_favorites),
                Toast.LENGTH_SHORT
            ).show()
            activity.recreate()
        }
    }

    private const val DEFAULT_SLEEP_TIMER_MINUTES = 10
    private const val SECONDS_PER_MINUTE = 60

    fun showSleepTimerDialog(activity: ActivityMain, sharedPref: SharedPreferences) {
        val currentTimerSeconds = PlayerServiceUtil.getTimerSeconds()
        val currentTimerMinutes = when {
            currentTimerSeconds <= 0 -> sharedPref.getInt("sleep_timer_default_minutes", DEFAULT_SLEEP_TIMER_MINUTES)
            currentTimerSeconds < SECONDS_PER_MINUTE -> 1
            else -> (currentTimerSeconds / SECONDS_PER_MINUTE).toInt()
        }

        showMaterialSleepTimerDialog(
            context = activity,
            initialMinutes = currentTimerMinutes,
            activeSeconds = currentTimerSeconds,
            onApply = { minutes ->
                PlayerServiceUtil.clearTimer()
                PlayerServiceUtil.addTimer(minutes * SECONDS_PER_MINUTE)
                sharedPref.edit().putInt("sleep_timer_default_minutes", minutes).apply()
            },
            onClear = {
                PlayerServiceUtil.clearTimer()
            }
        )
    }
}
