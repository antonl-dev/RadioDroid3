package io.github.antonldev.radiodroid3.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.service.PauseReason
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation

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

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId)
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
            ACTION_PLAY_STATION -> handlePlayStation(context, intent.getStringExtra(EXTRA_STATION_UUID))
            else -> return
        }
        updateAllWidgets(context)
    }

    private fun handlePlayStation(context: Context, stationUuid: String?) {
        val app = context.applicationContext as? RadioDroidApp
        val station = if (!stationUuid.isNullOrBlank()) app?.favouriteManager?.getById(stationUuid) else null
        if (station == null || app == null) return
        PlayerServiceUtil.bindService(app)
        Utils.playAndWarnIfMetered(app, station, PlayerType.RADIODROID) {
            PlayerServiceUtil.play(station)
        }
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
        private const val ACTION_PLAY_STATION =
            "io.github.antonldev.radiodroid3.widget.ACTION_PLAY_STATION"
        private const val EXTRA_STATION_UUID = "station_uuid"

        private const val ICON_SIZE_DP = 48
        private const val ICON_CORNER_DP = 8
        private const val BITMAP_CACHE_SIZE = 16
        private const val COMPACT_WIDTH_DP = 180f
        private const val COMPACT_HEIGHT_DP = 56f
        private const val EXPANDED_HEIGHT_DP = 120f
        private const val LARGE_HEIGHT_DP = 190f
        private const val EXPANDED_MIN_HEIGHT_DP = 110
        private const val LARGE_MIN_HEIGHT_DP = 180
        private const val EXPANDED_MAX_SLOTS = 4
        private const val REQ_OPEN_APP = 0
        private const val REQ_PLAY_PAUSE = 1
        private const val REQ_PREVIOUS = 2
        private const val REQ_NEXT = 3
        private const val REQ_FAV_BASE = 10

        private val FAV_SLOT_IDS = intArrayOf(
            R.id.widget_fav_0,
            R.id.widget_fav_1,
            R.id.widget_fav_2,
            R.id.widget_fav_3,
            R.id.widget_fav_4,
            R.id.widget_fav_5,
            R.id.widget_fav_6,
            R.id.widget_fav_7
        )
        private val FAV_ICON_IDS = intArrayOf(
            R.id.widget_fav_icon_0,
            R.id.widget_fav_icon_1,
            R.id.widget_fav_icon_2,
            R.id.widget_fav_icon_3,
            R.id.widget_fav_icon_4,
            R.id.widget_fav_icon_5,
            R.id.widget_fav_icon_6,
            R.id.widget_fav_icon_7
        )
        private val FAV_NAME_IDS = intArrayOf(
            R.id.widget_fav_name_0,
            R.id.widget_fav_name_1,
            R.id.widget_fav_name_2,
            R.id.widget_fav_name_3,
            R.id.widget_fav_name_4,
            R.id.widget_fav_name_5,
            R.id.widget_fav_name_6,
            R.id.widget_fav_name_7
        )

        private val bitmapCache = LruCache<String, Bitmap>(BITMAP_CACHE_SIZE)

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
            val favorites = app?.favouriteManager?.getList().orEmpty().take(FAV_SLOT_IDS.size)

            val compactViews = RemoteViews(context.packageName, R.layout.widget_player).also {
                populatePlayerViews(context, it, currentStation)
            }
            val expandedViews = RemoteViews(context.packageName, R.layout.widget_player_expanded).also {
                populatePlayerViews(context, it, currentStation)
                populateFavorites(context, it, favorites, EXPANDED_MAX_SLOTS)
            }
            val largeViews = RemoteViews(context.packageName, R.layout.widget_player_large).also {
                populatePlayerViews(context, it, currentStation)
                populateFavorites(context, it, favorites, FAV_SLOT_IDS.size)
            }

            val tiers = listOf(compactViews, expandedViews, largeViews)
            val shouldLoad = Utils.shouldLoadIcons(context)
            val iconTargets = if (shouldLoad) {
                buildIconTargets(currentStation, favorites, tiers)
            } else {
                emptyList()
            }
            pushWidgetViews(appWidgetManager, appWidgetId, tiers)

            if (iconTargets.isNotEmpty()) {
                loadWidgetBitmaps(context.applicationContext, iconTargets) {
                    pushWidgetViews(appWidgetManager, appWidgetId, tiers)
                }
            }
        }

        private fun buildIconTargets(
            currentStation: DataRadioStation?,
            favorites: List<DataRadioStation>,
            tiers: List<RemoteViews>
        ): List<Pair<String, (Bitmap) -> Unit>> {
            val targets = mutableListOf<Pair<String, (Bitmap) -> Unit>>()
            currentStation?.takeIf { it.hasIcon() }?.iconUrl?.let { url ->
                val cached = bitmapCache.get(url)
                if (cached != null && !cached.isRecycled) {
                    tiers.forEach { it.setImageViewBitmap(R.id.widget_icon, cached) }
                } else {
                    targets.add(url to { bmp ->
                        tiers.forEach { it.setImageViewBitmap(R.id.widget_icon, bmp) }
                    })
                }
            }
            val expandedViews = tiers[1]
            val largeViews = tiers[2]
            favorites.forEachIndexed { index, station ->
                if (station.hasIcon()) {
                    val cached = bitmapCache.get(station.iconUrl)
                    if (cached != null && !cached.isRecycled) {
                        if (index < EXPANDED_MAX_SLOTS) {
                            expandedViews.setImageViewBitmap(FAV_ICON_IDS[index], cached)
                        }
                        largeViews.setImageViewBitmap(FAV_ICON_IDS[index], cached)
                    } else {
                        targets.add(station.iconUrl to { bmp ->
                            if (index < EXPANDED_MAX_SLOTS) {
                                expandedViews.setImageViewBitmap(FAV_ICON_IDS[index], bmp)
                            }
                            largeViews.setImageViewBitmap(FAV_ICON_IDS[index], bmp)
                        })
                    }
                }
            }
            return targets
        }

        private fun pushWidgetViews(
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            tiers: List<RemoteViews>
        ) {
            val compactViews = tiers[0]
            val expandedViews = tiers[1]
            val largeViews = tiers[2]
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val responsive = RemoteViews(
                    mapOf(
                        SizeF(COMPACT_WIDTH_DP, COMPACT_HEIGHT_DP) to compactViews,
                        SizeF(COMPACT_WIDTH_DP, EXPANDED_HEIGHT_DP) to expandedViews,
                        SizeF(COMPACT_WIDTH_DP, LARGE_HEIGHT_DP) to largeViews
                    )
                )
                appWidgetManager.updateAppWidget(appWidgetId, responsive)
            } else {
                val minHeight = appWidgetManager.getAppWidgetOptions(appWidgetId)
                    .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                val views = when {
                    minHeight >= LARGE_MIN_HEIGHT_DP -> largeViews
                    minHeight >= EXPANDED_MIN_HEIGHT_DP -> expandedViews
                    else -> compactViews
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun populatePlayerViews(
            context: Context,
            views: RemoteViews,
            currentStation: DataRadioStation?
        ) {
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

            views.setTextViewText(R.id.widget_station_name, stationName)
            views.setTextViewText(R.id.widget_track_info, trackSubtitle)
            views.setViewVisibility(R.id.widget_loading, if (isBuffering) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_play_pause, if (isBuffering) View.GONE else View.VISIBLE)
            views.setImageViewResource(
                R.id.widget_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(R.id.widget_icon, R.mipmap.ic_launcher)
            bindClickIntents(context, views)
        }

        private fun populateFavorites(
            context: Context,
            views: RemoteViews,
            favorites: List<DataRadioStation>,
            maxSlots: Int
        ) {
            val hasFavorites = favorites.isNotEmpty()
            views.setViewVisibility(R.id.widget_favorites_row, if (hasFavorites) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_favorites_empty, if (hasFavorites) View.GONE else View.VISIBLE)
            if (maxSlots > EXPANDED_MAX_SLOTS) {
                val hasSecondRow = favorites.size > EXPANDED_MAX_SLOTS
                views.setViewVisibility(
                    R.id.widget_favorites_row_2,
                    if (hasSecondRow) View.VISIBLE else View.GONE
                )
            }
            val flags = pendingIntentFlags()

            for (index in 0 until maxSlots) {
                val slotId = FAV_SLOT_IDS[index]
                val station = favorites.getOrNull(index)
                if (station == null) {
                    views.setViewVisibility(slotId, View.GONE)
                } else {
                    views.setViewVisibility(slotId, View.VISIBLE)
                    views.setTextViewText(FAV_NAME_IDS[index], station.name)
                    views.setImageViewResource(FAV_ICON_IDS[index], R.mipmap.ic_launcher)
                    val playIntent = Intent(context, RadioWidgetProvider::class.java).apply {
                        action = ACTION_PLAY_STATION
                        putExtra(EXTRA_STATION_UUID, station.stationUuid)
                    }
                    val pending = PendingIntent.getBroadcast(context, REQ_FAV_BASE + index, playIntent, flags)
                    views.setOnClickPendingIntent(slotId, pending)
                }
            }
        }

        private fun bindClickIntents(context: Context, views: RemoteViews) {
            val flags = pendingIntentFlags()
            val openAppIntent = Intent(context, ActivityMain::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(context, REQ_OPEN_APP, openAppIntent, flags)
            )
            views.setOnClickPendingIntent(
                R.id.widget_play_pause,
                actionPendingIntent(context, ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE, flags)
            )
            views.setOnClickPendingIntent(
                R.id.widget_prev,
                actionPendingIntent(context, ACTION_PREVIOUS, REQ_PREVIOUS, flags)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next,
                actionPendingIntent(context, ACTION_NEXT, REQ_NEXT, flags)
            )
        }

        private fun pendingIntentFlags(): Int =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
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

        private fun loadWidgetBitmaps(
            appContext: Context,
            targets: List<Pair<String, (Bitmap) -> Unit>>,
            onUpdated: () -> Unit
        ) {
            val density = appContext.resources.displayMetrics.density
            val iconPx = (ICON_SIZE_DP * density).toInt().coerceAtLeast(1)
            val cornerPx = (ICON_CORNER_DP * density).toInt().coerceAtLeast(1)
            Handler(Looper.getMainLooper()).post {
                for ((url, applyBitmap) in targets) {
                    Glide.with(appContext)
                        .asBitmap()
                        .load(url)
                        .override(iconPx, iconPx)
                        .transform(RoundedCorners(cornerPx))
                        .into(object : CustomTarget<Bitmap>() {
                            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                                bitmapCache.put(url, resource)
                                applyBitmap(resource)
                                onUpdated()
                            }

                            override fun onLoadCleared(placeholder: Drawable?) = Unit
                        })
                }
            }
        }
    }
}
