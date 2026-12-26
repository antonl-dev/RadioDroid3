package io.github.antonldev.radiodroid3.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.bumptech.glide.request.target.AppWidgetTarget
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.service.PauseReason
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil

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
        when (intent.action) {
            ACTION_PLAY_PAUSE -> handlePlayPause(context)
            ACTION_PREVIOUS -> {
                PlayerServiceUtil.bindService(context.applicationContext)
                PlayerServiceUtil.skipToPrevious()
            }
            ACTION_NEXT -> {
                PlayerServiceUtil.bindService(context.applicationContext)
                PlayerServiceUtil.skipToNext()
            }
            else -> return
        }
        updateAllWidgets(context)
    }

    private fun handlePlayPause(context: Context) {
        PlayerServiceUtil.bindService(context.applicationContext)
        if (PlayerServiceUtil.isPlaying()) {
            PlayerServiceUtil.pause(PauseReason.USER)
            return
        }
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

    companion object {
        private const val ACTION_PLAY_PAUSE =
            "io.github.antonldev.radiodroid3.widget.ACTION_PLAY_PAUSE"
        private const val ACTION_PREVIOUS =
            "io.github.antonldev.radiodroid3.widget.ACTION_PREVIOUS"
        private const val ACTION_NEXT =
            "io.github.antonldev.radiodroid3.widget.ACTION_NEXT"
        private const val ICON_SIZE_DP = 36
        private const val ICON_CORNER_DP = 8
        private const val REQ_OPEN_APP = 0
        private const val REQ_PLAY_PAUSE = 1
        private const val REQ_PREVIOUS = 2
        private const val REQ_NEXT = 3

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, RadioWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val app = context.applicationContext as? RadioDroidApp
            val currentStation = PlayerServiceUtil.getCurrentStation() ?: app?.historyManager?.getFirst()
            val playerState = PlayerServiceUtil.getPlayerState()
            val isBuffering = playerState == PlayState.PrePlaying
            val isPlaying = playerState == PlayState.Playing
            val meta = PlayerServiceUtil.getMetadataLive()

            val stationName = currentStation?.name ?: context.getString(R.string.app_name)
            val trackSubtitle = when {
                isBuffering -> context.getString(R.string.progress_loading)
                isPlaying && meta.title.isNotBlank() -> meta.title
                currentStation != null -> if (isPlaying) "Playing" else "Tap play to listen"
                else -> "Tap to open RadioDroid"
            }

            val views = RemoteViews(context.packageName, R.layout.widget_player).apply {
                setTextViewText(R.id.widget_station_name, stationName)
                setTextViewText(R.id.widget_track_info, trackSubtitle)
                setViewVisibility(R.id.widget_loading, if (isBuffering) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.widget_play_pause, if (isBuffering) View.GONE else View.VISIBLE)
                setImageViewResource(
                    R.id.widget_play_pause,
                    if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                )
                setImageViewResource(R.id.widget_icon, R.mipmap.ic_launcher)
                bindClickIntents(context, this)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)

            val iconUrl = currentStation?.takeIf { it.hasIcon() }?.iconUrl
            if (iconUrl != null && Utils.shouldLoadIcons(context)) {
                loadStationIcon(context.applicationContext, views, appWidgetId, iconUrl)
            }
        }

        private fun bindClickIntents(context: Context, views: RemoteViews) {
            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val openAppIntent = Intent(context, ActivityMain::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(context, REQ_OPEN_APP, openAppIntent, pendingFlags)
            )
            views.setOnClickPendingIntent(
                R.id.widget_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE, pendingFlags)
            )
            views.setOnClickPendingIntent(
                R.id.widget_prev,
                actionPendingIntent(context, ACTION_PREVIOUS, REQ_PREVIOUS, pendingFlags)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next,
                actionPendingIntent(context, ACTION_NEXT, REQ_NEXT, pendingFlags)
            )
        }

        private fun actionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int,
            flags: Int
        ): PendingIntent {
            val intent = Intent(context, RadioWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(context, requestCode, intent, flags)
        }

        private fun loadStationIcon(
            appContext: Context,
            views: RemoteViews,
            appWidgetId: Int,
            iconUrl: String
        ) {
            val density = appContext.resources.displayMetrics.density
            val iconPx = (ICON_SIZE_DP * density).toInt().coerceAtLeast(1)
            val cornerPx = (ICON_CORNER_DP * density).toInt().coerceAtLeast(1)
            Handler(Looper.getMainLooper()).post {
                val target = AppWidgetTarget(appContext, R.id.widget_icon, views, appWidgetId)
                Glide.with(appContext)
                    .asBitmap()
                    .load(iconUrl)
                    .override(iconPx, iconPx)
                    .transform(RoundedCorners(cornerPx))
                    .error(R.mipmap.ic_launcher)
                    .into(target)
            }
        }
    }
}
