package io.github.antonldev.radiodroid3.service

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.RadioPlayer
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo

/**
 * Helper for building MediaSession [PlaybackStateCompat] and [MediaMetadataCompat]
 * extracted from [PlayerService].
 */
internal object PlayerMediaSessionHelper {
    private const val TAG = "PlayerMediaSessionHelper"

    fun buildPlaybackState(
        context: Context,
        state: Int,
        player: RadioPlayer?,
        pauseReason: PauseReason,
        lastErrorFromPlayer: Int,
        playRequestError: Int = -1
    ): PlaybackStateCompat {
        var actions = PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_STOP or
            PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
            PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH or
            PlaybackStateCompat.ACTION_PLAY_PAUSE

        actions = if (state == PlaybackStateCompat.STATE_BUFFERING ||
            state == PlaybackStateCompat.STATE_PLAYING
        ) {
            actions or PlaybackStateCompat.ACTION_PAUSE
        } else {
            actions or PlaybackStateCompat.ACTION_PLAY
        }

        val playbackStateBuilder = PlaybackStateCompat.Builder().setActions(actions)

        val rewindAvailable = player != null && (player.canSeekBackward() || player.isBehindLive())
        if (rewindAvailable &&
            (state == PlaybackStateCompat.STATE_PLAYING || state == PlaybackStateCompat.STATE_BUFFERING)
        ) {
            if (player.isBehindLive()) {
                playbackStateBuilder.addCustomAction(
                    PlaybackStateCompat.CustomAction.Builder(
                        PlayerService.CUSTOM_ACTION_GO_LIVE,
                        context.getString(R.string.description_btn_go_live),
                        R.drawable.ic_skip_to_live_white_24dp
                    ).build()
                )
            } else {
                playbackStateBuilder.addCustomAction(
                    PlaybackStateCompat.CustomAction.Builder(
                        PlayerService.CUSTOM_ACTION_REWIND,
                        context.getString(R.string.description_btn_rewind),
                        R.drawable.ic_replay_15_white_24dp
                    ).build()
                )
            }
        }

        if (state == PlaybackStateCompat.STATE_ERROR) {
            var error = ""
            val currentPlayerState = player?.getPlayState()
            if ((currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) &&
                pauseReason == PauseReason.METERED_CONNECTION
            ) {
                error = context.resources.getString(R.string.notify_metered_connection)
            } else {
                try {
                    error = context.resources.getString(lastErrorFromPlayer)
                } catch (ex: Resources.NotFoundException) {
                    Log.e(TAG, "Unknown play error: $lastErrorFromPlayer", ex)
                }
            }
            playbackStateBuilder.setErrorMessage(PlaybackStateCompat.ERROR_CODE_ACTION_ABORTED, error)
        } else if (playRequestError != -1) {
            // Non-fatal: the current state is kept and media controllers show the reason.
            playbackStateBuilder.setErrorMessage(
                PlaybackStateCompat.ERROR_CODE_ACTION_ABORTED,
                context.resources.getString(playRequestError)
            )
        }

        playbackStateBuilder.setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
        return playbackStateBuilder.build()
    }

    fun buildMediaMetadata(
        station: DataRadioStation,
        liveInfo: StreamLiveInfo,
        iconBitmap: Bitmap?
    ): MediaMetadataCompat {
        val builder = MediaMetadataCompat.Builder()
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, -1)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, station.Name)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_DESCRIPTION, station.Name)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, iconBitmap)
            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, iconBitmap)

        if (liveInfo.hasArtistAndTrack()) {
            builder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, liveInfo.artist)
            builder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, liveInfo.track)
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, liveInfo.track)
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, liveInfo.artist)
        } else {
            val titleText = liveInfo.title.takeIf { it.isNotBlank() } ?: station.Name
            builder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, titleText)
            builder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, station.Name)
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, titleText)
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, station.Name)
        }
        return builder.build()
    }
}
