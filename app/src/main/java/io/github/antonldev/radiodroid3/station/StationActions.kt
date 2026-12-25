package io.github.antonldev.radiodroid3.station

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.TextUtils
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import io.github.antonldev.radiodroid3.utils.LoadingState
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.alarm.TimePickerFragment
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.views.ItemListDialog
import java.lang.ref.WeakReference

object StationActions {
    private const val TAG = "StationActions"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private const val KEY_STATION_ACTION = "station_action"
    private const val SNACKBAR_UNDO_DURATION_MS = 6000

    @JvmStatic
    fun setAsAlarm(activity: FragmentActivity, station: DataRadioStation) {
        val radioDroidApp = activity.applicationContext as RadioDroidApp

        val newFragment = TimePickerFragment()
        newFragment.setCallback { _, hourOfDay, minute ->
            Log.i(TAG, "Alarm time picked $hourOfDay:$minute")
            radioDroidApp.alarmManager.add(station, hourOfDay, minute)
        }
        newFragment.show(activity.supportFragmentManager, "timePicker")
    }

    @JvmStatic
    fun showWebLinks(activity: FragmentActivity, station: DataRadioStation) {
        ItemListDialog.create(
            activity,
            intArrayOf(
                R.string.action_station_visit_website,
                R.string.action_station_copy_stream_url,
                R.string.action_station_share
            )
        ) { resourceId ->
            when (resourceId) {
                R.string.action_station_visit_website -> openStationHomeUrl(activity, station)
                R.string.action_station_copy_stream_url -> retrieveAndCopyStreamUrlToClipboard(activity, station)
                R.string.action_station_share -> share(activity, station)
            }
        }.show()
    }

    @JvmStatic
    fun openStationHomeUrl(activity: FragmentActivity, station: DataRadioStation) {
        if (!TextUtils.isEmpty(station.HomePageUrl)) {
            val stationUrl = Uri.parse(station.HomePageUrl)
            if (stationUrl != null) {
                val newIntent = Intent(Intent.ACTION_VIEW, stationUrl)
                activity.startActivity(newIntent)
            }
        }
    }

    private fun retrieveAndCopyStreamUrlToClipboard(context: Context, station: DataRadioStation) {
        LoadingState.setActive(KEY_STATION_ACTION, true)
        val contextRef = WeakReference(context)

        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val ctx = contextRef.get() ?: return@withContext null
                    val radioDroidApp = ctx.applicationContext as RadioDroidApp
                    val httpClient = radioDroidApp.httpClient
                    Utils.resolvePlayableStreamUrl(httpClient, radioDroidApp, station)
                }
            } finally {
                LoadingState.setActive(KEY_STATION_ACTION, false)
            }

            val ctx = contextRef.get() ?: return@launch

            if (result != null) {
                val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard != null) {
                    val clip = ClipData.newPlainText("Stream Url", result)
                    clipboard.setPrimaryClip(clip)

                    val toastText = ctx.resources.getText(R.string.notify_stream_url_copied)
                    Toast.makeText(ctx.applicationContext, toastText, Toast.LENGTH_SHORT).show()
                } else {
                    Log.e(TAG, "Clipboard is NULL!")
                }
            } else {
                val toastText = ctx.resources.getText(R.string.error_station_load)
                Toast.makeText(ctx.applicationContext, toastText, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JvmStatic
    fun markAsFavourite(context: Context, station: DataRadioStation) {
        val radioDroidApp = context.applicationContext as RadioDroidApp
        radioDroidApp.favouriteManager.add(station)

        Toast.makeText(context, context.getString(R.string.notify_starred), Toast.LENGTH_SHORT).show()

        vote(context, station)
    }

    @JvmStatic
    fun removeFromFavourites(context: Context, view: View?, station: DataRadioStation) {
        val radioDroidApp = context.applicationContext as RadioDroidApp
        val favouriteManager = radioDroidApp.favouriteManager
        val removedIdx = favouriteManager.remove(station.StationUuid)
        if (removedIdx < 0) {
            return
        }

        if (view != null) {
            val viewAttachTo = view.rootView.findViewById<View>(R.id.fragment_player_small)

            val snackbar = Snackbar.make(
                viewAttachTo,
                R.string.notify_station_removed_from_list,
                SNACKBAR_UNDO_DURATION_MS
            )
            snackbar.setAnchorView(viewAttachTo)
            snackbar.setAction(R.string.action_station_removed_from_list_undo) {
                favouriteManager.restore(station, removedIdx)
            }
            snackbar.show()
        }
    }

    @JvmStatic
    fun share(context: Context, station: DataRadioStation) {
        LoadingState.setActive(KEY_STATION_ACTION, true)
        val contextRef = WeakReference(context)

        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    val ctx = contextRef.get() ?: return@withContext null
                    val radioDroidApp = ctx.applicationContext as RadioDroidApp
                    val httpClient = radioDroidApp.httpClient
                    Utils.resolvePlayableStreamUrl(httpClient, radioDroidApp, station)
                }
            } finally {
                LoadingState.setActive(KEY_STATION_ACTION, false)
            }

            val ctx = contextRef.get() ?: return@launch

            if (result != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, station.Name)
                    putExtra(Intent.EXTRA_TEXT, result)
                }
                val title = ctx.resources.getString(R.string.share_action)
                val chooser = Intent.createChooser(shareIntent, title)
                ctx.startActivity(chooser)
            } else {
                Toast.makeText(
                    ctx.applicationContext,
                    ctx.resources.getText(R.string.error_station_load),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    @JvmStatic
    fun playInRadioDroid(context: Context, station: DataRadioStation) {
        val radioDroidApp = context.applicationContext as RadioDroidApp
        Utils.playAndWarnIfMetered(radioDroidApp, station, PlayerType.RADIODROID) {
            Utils.play(radioDroidApp, station)
        }
    }

    private fun vote(context: Context, station: DataRadioStation) {
        val contextRef = WeakReference(context)
        scope.launch(Dispatchers.IO) {
            val ctx = contextRef.get() ?: return@launch
            val radioDroidApp = ctx.applicationContext as RadioDroidApp
            val httpClient = radioDroidApp.httpClient
            Utils.downloadFeedRelative(httpClient, ctx, "json/vote/${station.StationUuid}", true, null)
        }
    }
}
