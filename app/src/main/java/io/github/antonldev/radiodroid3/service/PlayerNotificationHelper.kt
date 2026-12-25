package io.github.antonldev.radiodroid3.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.support.v4.media.session.MediaSessionCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.players.PlayState

/**
 * Builds media playback notifications for [PlayerService].
 */
internal object PlayerNotificationHelper {
    data class PlaybackNotificationSpec(
        val channelId: String,
        val pendingIntentFlag: Int,
        val stationUuid: String,
        val title: String?,
        val message: String?,
        val ticker: String?,
        val largeIcon: Bitmap?,
        val playState: PlayState,
        val isHls: Boolean,
        val mediaSessionToken: MediaSessionCompat.Token?
    )

    fun buildPlaybackNotification(
        context: Context,
        spec: PlaybackNotificationSpec
    ): Notification {
        val notificationIntent = Intent(context, ActivityMain::class.java).apply {
            putExtra("stationid", spec.stationUuid)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val stopIntent = Intent(context, PlayerService::class.java).apply { action = PlayerService.ACTION_STOP }
        val pendingIntentStop = PendingIntent.getService(context, 0, stopIntent, spec.pendingIntentFlag)

        val nextIntent = Intent(context, PlayerService::class.java).apply { action = PlayerService.ACTION_SKIP_TO_NEXT }
        val pendingIntentNext = PendingIntent.getService(context, 0, nextIntent, spec.pendingIntentFlag)

        val previousIntent = Intent(context, PlayerService::class.java).apply {
            action = PlayerService.ACTION_SKIP_TO_PREVIOUS
        }
        val pendingIntentPrevious = PendingIntent.getService(context, 0, previousIntent, spec.pendingIntentFlag)

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or spec.pendingIntentFlag
        )

        val notificationBuilder = NotificationCompat.Builder(context, spec.channelId)
            .setContentIntent(contentIntent)
            .setContentTitle(spec.title)
            .setContentText(spec.message)
            .setWhen(System.currentTimeMillis())
            .setTicker(spec.ticker)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSmallIcon(R.drawable.ic_play_arrow_white_24dp)
            .setLargeIcon(spec.largeIcon)
            .addAction(R.drawable.ic_stop_white_24dp, context.getString(R.string.action_stop), pendingIntentStop)
            .addAction(
                R.drawable.ic_skip_previous_24dp,
                context.getString(R.string.action_skip_to_previous),
                pendingIntentPrevious
            )

        var actionIndex = 2

        val rewindAvailable = spec.playState == PlayState.Playing && !spec.isHls
        if (rewindAvailable) {
            val rewindIntent = Intent(context, PlayerService::class.java).apply { action = PlayerService.ACTION_REWIND }
            val pendingIntentRewind = PendingIntent.getService(context, 0, rewindIntent, spec.pendingIntentFlag)
            notificationBuilder.addAction(
                R.drawable.ic_replay_15_white_24dp,
                context.getString(R.string.description_btn_rewind),
                pendingIntentRewind
            )
            actionIndex++
        }

        val playPauseIndex = actionIndex
        if (spec.playState == PlayState.Playing || spec.playState == PlayState.PrePlaying) {
            val pauseIntent = Intent(context, PlayerService::class.java).apply { action = PlayerService.ACTION_PAUSE }
            val pendingIntentPause = PendingIntent.getService(context, 0, pauseIntent, spec.pendingIntentFlag)
            notificationBuilder.addAction(
                R.drawable.ic_pause_white_24dp,
                context.getString(R.string.action_pause),
                pendingIntentPause
            )
            notificationBuilder.setUsesChronometer(true).setOngoing(true)
        } else if (spec.playState == PlayState.Paused || spec.playState == PlayState.Idle) {
            val resumeIntent = Intent(context, PlayerService::class.java).apply { action = PlayerService.ACTION_RESUME }
            val pendingIntentResume = PendingIntent.getService(context, 0, resumeIntent, spec.pendingIntentFlag)
            notificationBuilder.addAction(
                R.drawable.ic_play_arrow_white_24dp,
                context.getString(R.string.action_resume),
                pendingIntentResume
            )
            notificationBuilder.setUsesChronometer(false)
                .setDeleteIntent(pendingIntentStop)
                .setOngoing(false)
        }
        val nextIndex = playPauseIndex + 1

        notificationBuilder
            .addAction(
                R.drawable.ic_skip_next_24dp,
                context.getString(R.string.action_skip_to_next),
                pendingIntentNext
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(spec.mediaSessionToken)
                    .setShowActionsInCompactView(playPauseIndex - 1, playPauseIndex, nextIndex)
                    .setCancelButtonIntent(pendingIntentStop)
                    .setShowCancelButton(true)
            )

        return notificationBuilder.build()
    }
}
