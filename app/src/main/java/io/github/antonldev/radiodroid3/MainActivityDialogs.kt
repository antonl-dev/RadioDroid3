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
        val radioDroidApp = activity.application as RadioDroidApp
        val favouriteManager = radioDroidApp.favouriteManager
        val historyManager = radioDroidApp.historyManager
        try {
            activity.contentResolver.openOutputStream(uri)?.let { os ->
                val writer = OutputStreamWriter(os)
                if (selectedMenuItem == R.id.nav_item_starred) {
                    favouriteManager.SaveM3UWriter(writer)
                } else if (selectedMenuItem == R.id.nav_item_history) {
                    historyManager.SaveM3UWriter(writer)
                }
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
        val radioDroidApp = activity.application as RadioDroidApp
        val favouriteManager = radioDroidApp.favouriteManager
        try {
            activity.contentResolver.openInputStream(uri)?.let { isStream ->
                val reader = InputStreamReader(isStream)
                val displayName = resolveDisplayName(activity, uri)
                favouriteManager.LoadM3USimple(reader, displayName)
            }
        } catch (e: IOException) {
            Log.e(TAG, "Unable to load from file $e")
        } catch (e: SecurityException) {
            Log.e(TAG, "Unable to load from file $e")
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
            val radioDroidApp = activity.application as RadioDroidApp
            val favouriteManager = radioDroidApp.favouriteManager
            val historyManager = radioDroidApp.historyManager

            val parentPath = file.parent ?: ""
            if (dialog is SaveFileDialog) {
                if (selectedMenuItem == R.id.nav_item_starred) {
                    favouriteManager.SaveM3U(parentPath, file.name)
                } else if (selectedMenuItem == R.id.nav_item_history) {
                    historyManager.SaveM3U(parentPath, file.name)
                }
            } else if (dialog is OpenFileDialog) {
                favouriteManager.LoadM3U(parentPath, file.name)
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
