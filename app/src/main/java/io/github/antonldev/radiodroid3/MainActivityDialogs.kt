package io.github.antonldev.radiodroid3

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.rustamg.filedialogs.FileDialog
import com.rustamg.filedialogs.OpenFileDialog
import com.rustamg.filedialogs.SaveFileDialog
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.ui.components.showMaterialSleepTimerDialog
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Helper dialogs and M3U import/export handlers extracted from [ActivityMain].
 */
internal object MainActivityDialogs {
    private const val TAG = "MainActivityDialogs"

    fun handleBackupActivityResult(
        activity: ActivityMain,
        requestCode: Int,
        resultCode: Int,
        resultData: Intent?,
        selectedMenuItem: Int
    ) {
        if (requestCode == ActivityMain.ACTION_SAVE_FILE && resultCode == Activity.RESULT_OK) {
            val uri = resultData?.data ?: return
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
            } catch (e: Exception) {
                Log.e(TAG, "Unable to write to file $e")
            }
        }
        if (requestCode == ActivityMain.ACTION_LOAD_FILE && resultCode == Activity.RESULT_OK) {
            val uri = resultData?.data ?: return
            Log.d(TAG, "Chosen load path: $uri")
            val radioDroidApp = activity.application as RadioDroidApp
            val favouriteManager = radioDroidApp.favouriteManager
            try {
                activity.contentResolver.openInputStream(uri)?.let { isStream ->
                    val reader = InputStreamReader(isStream)
                    var displayName = ""
                    try {
                        activity.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (nameIndex >= 0) {
                                    displayName = cursor.getString(nameIndex) ?: ""
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Unable to get display name from SAF Uri", e)
                    }
                    favouriteManager.LoadM3USimple(reader, displayName)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Unable to load from file $e")
            }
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
        } catch (e: Exception) {
            Log.e("MAIN", e.toString())
        }
    }

    fun confirmDeleteHistory(activity: ActivityMain) {
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.alert_delete_history))
            .setCancelable(true)
            .setPositiveButton(activity.getString(R.string.yes)) { _, _ ->
                val radioDroidApp = activity.application as RadioDroidApp
                radioDroidApp.historyManager.clear()
                Toast.makeText(
                    activity.applicationContext,
                    activity.getString(R.string.notify_deleted_history),
                    Toast.LENGTH_SHORT
                ).show()
                activity.recreate()
            }
            .setNegativeButton(activity.getString(R.string.no), null)
            .show()
    }

    fun confirmDeleteFavorites(activity: ActivityMain) {
        AlertDialog.Builder(activity)
            .setMessage(activity.getString(R.string.alert_delete_favorites))
            .setCancelable(true)
            .setPositiveButton(activity.getString(R.string.yes)) { _, _ ->
                val radioDroidApp = activity.application as RadioDroidApp
                radioDroidApp.favouriteManager.clear()
                Toast.makeText(
                    activity.applicationContext,
                    activity.getString(R.string.notify_deleted_favorites),
                    Toast.LENGTH_SHORT
                ).show()
                activity.recreate()
            }
            .setNegativeButton(activity.getString(R.string.no), null)
            .show()
    }

    fun showSleepTimerDialog(activity: ActivityMain, sharedPref: SharedPreferences) {
        val currentTimerSeconds = PlayerServiceUtil.getTimerSeconds()
        val currentTimerMinutes = when {
            currentTimerSeconds <= 0 -> sharedPref.getInt("sleep_timer_default_minutes", 10)
            currentTimerSeconds < 60 -> 1
            else -> (currentTimerSeconds / 60).toInt()
        }

        showMaterialSleepTimerDialog(
            context = activity,
            initialMinutes = currentTimerMinutes,
            onApply = { minutes ->
                PlayerServiceUtil.clearTimer()
                PlayerServiceUtil.addTimer(minutes * 60)
                sharedPref.edit().putInt("sleep_timer_default_minutes", minutes).apply()
            },
            onClear = {
                PlayerServiceUtil.clearTimer()
            }
        )
    }
}
