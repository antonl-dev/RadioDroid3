package io.github.antonldev.radiodroid3.service

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.support.v4.media.session.PlaybackStateCompat
import io.github.antonldev.radiodroid3.players.selector.PlayerType

/**
 * Monitors connectivity for metered networks during playback and plays the audible warning tone
 * when a stream switches onto or starts on a metered connection while the setting is enabled.
 */
internal class MeteredConnectionHandler(
    private val context: Context,
    private val handler: Handler,
    private val sharedPref: SharedPreferences,
    private val onPauseForMetered: () -> Unit,
    private val onPlaybackState: (Int) -> Unit,
    private val onNotificationPaused: () -> Unit
) {
    private val connectivityChecker = ConnectivityChecker()
    private var toneGenerator: ToneGenerator? = null
    private var toneGeneratorStopRunnable: Runnable? = null

    private val connectivityCallback =
        ConnectivityChecker.ConnectivityCallback { _, connectionType ->
            if (connectionType == ConnectivityChecker.ConnectionType.METERED &&
                sharedPref.getBoolean(PlayerService.METERED_CONNECTION_WARNING_KEY, false)
            ) {
                warn(PlayerType.RADIODROID)
            }
        }

    fun warn(playerType: PlayerType) {
        stopListening()
        onPauseForMetered()

        handler.post {
            onPlaybackState(PlaybackStateCompat.STATE_PLAYING)
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME_PERCENT)
            toneGenerator = tg
            tg.startTone(ToneGenerator.TONE_SUP_RADIO_NOTAVAIL, AUDIO_WARNING_DURATION_MS)
        }

        val stopRunnable = Runnable {
            toneGenerator?.let {
                it.stopTone()
                it.release()
                toneGenerator = null
            }
            toneGeneratorStopRunnable = null
            onPlaybackState(PlaybackStateCompat.STATE_ERROR)
        }
        toneGeneratorStopRunnable = stopRunnable
        handler.postDelayed(stopRunnable, AUDIO_WARNING_DURATION_MS.toLong())

        PlayerEvents.notifyMeteredConnection(playerType)
        onNotificationPaused()
    }

    fun forceStopAudioWarning() {
        if (toneGenerator != null) {
            toneGeneratorStopRunnable?.let { handler.removeCallbacks(it) }
            toneGeneratorStopRunnable = null

            handler.post {
                toneGenerator?.let {
                    it.stopTone()
                    it.release()
                    toneGenerator = null
                }
            }
        }
    }

    fun startListening() {
        if (sharedPref.getBoolean(PlayerService.METERED_CONNECTION_WARNING_KEY, false)) {
            connectivityChecker.startListening(context, connectivityCallback)
        }
    }

    fun stopListening() {
        connectivityChecker.stopListening(context)
    }

    private companion object {
        const val AUDIO_WARNING_DURATION_MS = 2000
        const val TONE_VOLUME_PERCENT = 100
    }
}
