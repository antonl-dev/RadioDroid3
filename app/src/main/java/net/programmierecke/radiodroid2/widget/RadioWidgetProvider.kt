package net.programmierecke.radiodroid2.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import net.programmierecke.radiodroid2.ActivityMain
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.players.selector.PlayerType
import net.programmierecke.radiodroid2.service.PauseReason
import net.programmierecke.radiodroid2.service.PlayerServiceUtil

class RadioWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (ACTION_PLAY_PAUSE == intent.action) {
            PlayerServiceUtil.bindService(context.applicationContext)
            if (PlayerServiceUtil.isPlaying()) {
                PlayerServiceUtil.pause(PauseReason.USER)
            } else {
                val app = context.applicationContext as? RadioDroidApp
                val station = PlayerServiceUtil.getCurrentStation() ?: app?.historyManager?.getFirst()
                if (station != null && app != null) {
                    Utils.playAndWarnIfMetered(app, station, PlayerType.RADIODROID) {
                        PlayerServiceUtil.play(station)
                    }
                } else if (station != null) {
                    PlayerServiceUtil.play(station)
                } else {
                    val launchIntent = Intent(context, ActivityMain::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    context.startActivity(launchIntent)
                }
            }
            updateAllWidgets(context)
        }
    }

    companion object {
        private const val ACTION_PLAY_PAUSE =
            "net.programmierecke.radiodroid2.widget.ACTION_PLAY_PAUSE"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, RadioWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateWidget(context, manager, id)
                }
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val app = context.applicationContext as? RadioDroidApp
            val currentStation = PlayerServiceUtil.getCurrentStation() ?: app?.historyManager?.getFirst()
            val isPlaying = PlayerServiceUtil.isPlaying()
            val meta = PlayerServiceUtil.getMetadataLive()

            val stationName = currentStation?.Name ?: context.getString(R.string.app_name)
            val trackSubtitle = when {
                isPlaying && !meta?.title.isNullOrBlank() -> meta!!.title
                currentStation != null -> if (isPlaying) "Playing" else "Tap play to listen"
                else -> "Tap to open RadioDroid"
            }

            val views = RemoteViews(context.packageName, R.layout.widget_player).apply {
                setTextViewText(R.id.widget_station_name, stationName)
                setTextViewText(R.id.widget_track_info, trackSubtitle)
                setImageViewResource(
                    R.id.widget_play_pause,
                    if (isPlaying) R.drawable.ic_pause_circle else R.drawable.ic_play_circle
                )

                val openAppIntent = Intent(context, ActivityMain::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val openPending = PendingIntent.getActivity(context, 0, openAppIntent, flags)
                setOnClickPendingIntent(R.id.widget_root, openPending)

                val toggleIntent = Intent(context, RadioWidgetProvider::class.java).apply {
                    action = ACTION_PLAY_PAUSE
                }
                val togglePending = PendingIntent.getBroadcast(context, 1, toggleIntent, flags)
                setOnClickPendingIntent(R.id.widget_play_pause, togglePending)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
