package io.github.antonldev.radiodroid3.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import io.github.antonldev.radiodroid3.utils.ImageLoader

/**
 * Owns the foreground playback notification, notification channel, station artwork loading,
 * and media-session metadata/state sync for [PlayerService].
 */
internal class PlayerNotificationController(
    private val service: Service,
    private val pendingIntentFlag: Int,
    private val onPlaybackState: (Int) -> Unit
) {
    var isActive: Boolean = false
    var isForeground: Boolean = false
        private set

    private var radioIcon: BitmapDrawable? =
        ResourcesCompat.getDrawable(service.resources, R.drawable.ic_launcher, null) as? BitmapDrawable

    data class PlaybackContext(
        val station: DataRadioStation?,
        val playState: PlayState,
        val liveInfo: StreamLiveInfo,
        val pauseReason: PauseReason,
        val lastErrorFromPlayer: Int,
        val isHls: Boolean,
        val mediaSession: MediaSessionCompat?
    )

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notificationChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "RadioDroid2 Player",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Channel description"
                enableLights(false)
                enableVibration(false)
            }
            notificationManager.createNotificationChannel(notificationChannel)
        }
    }

    fun ensureNotificationForStart(currentStation: DataRadioStation?, onPausedWithStation: () -> Unit) {
        if (currentStation != null) {
            onPausedWithStation()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            service.stopSelf()
            return
        }
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Temporary",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        (service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(service, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(io.github.antonldev.radiodroid3.R.drawable.ic_play_arrow_white_24dp)
            .setContentTitle("")
            .setContentText("")
            .build()
        service.startForeground(PlayerService.NOTIFY_ID, notification)
        isForeground = false
        service.stopSelf()
    }

    fun update(ctx: PlaybackContext) {
        val station = ctx.station
        when (ctx.playState) {
            PlayState.Idle -> {
                NotificationManagerCompat.from(service).cancel(PlayerService.NOTIFY_ID)
                onPlaybackState(PlaybackStateCompat.STATE_NONE)
            }
            PlayState.PrePlaying -> {
                if (station != null) {
                    val prePlay = service.resources.getString(R.string.notify_pre_play)
                    sendMessage(ctx, station, station.name, prePlay, prePlay)
                }
                onPlaybackState(PlaybackStateCompat.STATE_BUFFERING)
            }
            PlayState.Playing -> {
                if (station != null) {
                    updatePlaying(ctx, station)
                }
                onPlaybackState(PlaybackStateCompat.STATE_PLAYING)
            }
            PlayState.Paused -> {
                if (station != null) {
                    sendMessage(
                        ctx,
                        station,
                        station.name,
                        service.resources.getString(R.string.notify_paused),
                        station.name
                    )
                }
                val nextState = if (ctx.lastErrorFromPlayer != -1) {
                    PlaybackStateCompat.STATE_ERROR
                } else {
                    PlaybackStateCompat.STATE_PAUSED
                }
                onPlaybackState(nextState)
            }
        }
    }

    fun downloadIcon(station: DataRadioStation?, onUpdated: () -> Unit) {
        if (station == null) return
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            ICON_NOTIFICATION_DP,
            service.resources.displayMetrics
        )

        if (!station.hasIcon()) {
            radioIcon =
                ResourcesCompat.getDrawable(service.resources, R.drawable.ic_launcher, null) as? BitmapDrawable
            onUpdated()
            return
        }

        ImageLoader.loadStationIconForBrowser(
            service,
            station.iconUrl,
            px.toInt(),
            Utils.useCircularIcons(service),
            object : ImageLoader.BitmapTarget {
                override fun onBitmapLoaded(bitmap: Bitmap) {
                    val useCircularIcons = Utils.useCircularIcons(service)
                    radioIcon = if (!useCircularIcons) {
                        BitmapDrawable(service.resources, bitmap)
                    } else {
                        val rb = RoundedBitmapDrawableFactory.create(service.resources, bitmap)
                        rb.isCircular = true
                        BitmapDrawable(service.resources, rb.bitmap)
                    }
                    onUpdated()
                }

                override fun onBitmapFailed(errorDrawable: Drawable?) {
                    // No-op
                }

                override fun onPrepareLoad(placeHolderDrawable: Drawable?) {
                    // No-op
                }
            }
        )
    }

    private fun updatePlaying(ctx: PlaybackContext, station: DataRadioStation) {
        val title = ctx.liveInfo.title
        if (!TextUtils.isEmpty(title)) {
            if (BuildConfig.DEBUG) Log.d(TAG, "update message:$title")
            sendMessage(ctx, station, station.name, title, title)
        } else {
            sendMessage(
                ctx,
                station,
                station.name,
                service.resources.getString(R.string.notify_play),
                station.name
            )
        }

        ctx.mediaSession?.setMetadata(
            PlayerMediaSessionHelper.buildMediaMetadata(
                station = station,
                liveInfo = ctx.liveInfo,
                iconBitmap = radioIcon?.bitmap
            )
        )
    }

    private fun sendMessage(
        ctx: PlaybackContext,
        station: DataRadioStation,
        theTitle: String?,
        initialMessage: String?,
        theTicker: String?
    ) {
        var theMessage = initialMessage
        val currentPlayerState = ctx.playState

        if ((currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) &&
            ctx.pauseReason == PauseReason.METERED_CONNECTION
        ) {
            theMessage = service.resources.getString(R.string.notify_metered_connection)
        } else if (ctx.lastErrorFromPlayer != -1) {
            try {
                theMessage = service.resources.getString(ctx.lastErrorFromPlayer)
            } catch (ex: Resources.NotFoundException) {
                Log.e(TAG, "Unknown play error: ${ctx.lastErrorFromPlayer}", ex)
            }
        }

        val notification = PlayerNotificationHelper.buildPlaybackNotification(
            context = service,
            spec = PlayerNotificationHelper.PlaybackNotificationSpec(
                channelId = NOTIFICATION_CHANNEL_ID,
                pendingIntentFlag = pendingIntentFlag,
                stationUuid = station.stationUuid,
                title = theTitle,
                message = theMessage,
                ticker = theTicker,
                largeIcon = radioIcon?.bitmap,
                playState = currentPlayerState,
                isHls = ctx.isHls,
                mediaSessionToken = ctx.mediaSession?.sessionToken
            )
        )
        service.startForeground(PlayerService.NOTIFY_ID, notification)
        isActive = true
        isForeground = true

        if (currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) {
            ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_DETACH)
            isForeground = false
        }
    }

    private companion object {
        const val TAG = "PlayerNotification"
        const val NOTIFICATION_CHANNEL_ID = "default"
        const val ICON_NOTIFICATION_DP = 70f
    }
}
