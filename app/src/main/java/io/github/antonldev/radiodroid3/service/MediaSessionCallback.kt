package io.github.antonldev.radiodroid3.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.os.RemoteException
import android.support.v4.media.session.MediaSessionCompat
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.IPlayerService
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.utils.GetRealLinkAndPlayTask

class MediaSessionCallback(
    private val context: Context,
    private val playerService: IPlayerService,
    private val onPlayRequestFailed: (messageId: Int) -> Unit = {}
) : MediaSessionCompat.Callback() {

    private var playTask: GetRealLinkAndPlayTask? = null

    override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
        val event = IntentCompat.getParcelableExtra(
            mediaButtonEvent,
            Intent.EXTRA_KEY_EVENT,
            KeyEvent::class.java
        )
        if (event == null || event.keyCode != KeyEvent.KEYCODE_HEADSETHOOK) {
            return super.onMediaButtonEvent(mediaButtonEvent)
        }
        if (event.action == KeyEvent.ACTION_UP && !event.isLongPress) {
            togglePlayPauseFromHook(playerService)
        }
        return true
    }

    override fun onPause() {
        try {
            playerService.Pause(PauseReason.USER)
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onPause", e)
        }
    }

    override fun onPlay() {
        try {
            playerService.Resume()
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onPlay", e)
        }
    }

    override fun onSkipToNext() {
        if (shouldIgnoreSkipWhenLocked(context)) return
        try {
            playerService.SkipToNext()
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onSkipToNext", e)
        }
    }

    override fun onSkipToPrevious() {
        if (shouldIgnoreSkipWhenLocked(context)) return
        try {
            playerService.SkipToPrevious()
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onSkipToPrevious", e)
        }
    }

    override fun onStop() {
        try {
            playerService.Stop()
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onStop", e)
        }
    }

    override fun onRewind() {
        // Rewind feature: -15s from the system media controls / lock screen.
        try {
            playerService.SeekBackward(REWIND_STEP_MS)
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onRewind", e)
        }
    }

    override fun onCustomAction(action: String?, extras: Bundle?) {
        // Rewind feature: Android 13+ renders the notification's -15s button as a custom
        // action, which arrives here.
        try {
            when (action) {
                PlayerService.CUSTOM_ACTION_REWIND -> playerService.SeekBackward(REWIND_STEP_MS)
                PlayerService.CUSTOM_ACTION_GO_LIVE -> playerService.SeekToLive()
            }
        } catch (e: RemoteException) {
            Log.e(TAG, "RemoteException in onCustomAction", e)
        }
    }

    override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
        if (mediaId.isNullOrEmpty()) return
        val app = context.applicationContext as RadioDroidApp
        val station = RadioDroidBrowser.findStation(
            mediaId,
            app.favouriteManager,
            app.historyManager,
            AutoSearch.latestResults
        )
        if (station != null) {
            playTask?.cancel()
            playTask = startStationPlayback(context, station, playerService, onPlayRequestFailed)
        } else {
            onPlayRequestFailed(R.string.error_station_not_found)
        }
    }

    override fun onPlayFromSearch(query: String?, extras: Bundle?) {
        // remove voice search residues like " with radiodroid"
        val cleanQuery = (query ?: "").replace("(?i) \\w+ radio\\s*droid.*".toRegex(), "")
        val app = context.applicationContext as RadioDroidApp

        val station = app.favouriteManager.getBestNameMatch(cleanQuery)
            ?: app.historyManager.getBestNameMatch(cleanQuery)
            ?: app.fallbackStationsManager.getBestNameMatch(cleanQuery)

        if (station != null) {
            playTask?.cancel()
            playTask = startStationPlayback(context, station, playerService, onPlayRequestFailed)
        } else {
            onPlayRequestFailed(R.string.error_station_not_found)
        }
    }

    companion object {
        private const val REWIND_STEP_MS = 15000L
        const val BROADCAST_PLAY_STATION_BY_ID = "PLAY_STATION_BY_ID"
        const val EXTRA_STATION_ID = "STATION_ID"
        const val ACTION_PLAY_STATION_BY_UUID = "PLAY_STATION_BY_UUID"
        const val EXTRA_STATION_UUID = "STATION_UUID"
    }
}

private const val TAG = "MediaSessionCallback"

private fun togglePlayPauseFromHook(playerService: IPlayerService) {
    try {
        if (playerService.isPlaying) {
            playerService.Pause(PauseReason.USER)
        } else {
            playerService.Resume()
        }
    } catch (e: RemoteException) {
        Log.e(TAG, "RemoteException handling media button event", e)
    }
}

private fun shouldIgnoreSkipWhenLocked(context: Context): Boolean {
    val disable = PreferenceManager.getDefaultSharedPreferences(context)
        .getBoolean("disable_lockscreen_skip", false)
    if (!disable) return false
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return pm != null && !pm.isInteractive
}

private fun startStationPlayback(
    context: Context,
    station: DataRadioStation,
    playerService: IPlayerService,
    onPlayRequestFailed: (Int) -> Unit
): GetRealLinkAndPlayTask = GetRealLinkAndPlayTask(context, station, playerService) {
    onPlayRequestFailed(R.string.error_station_load)
}.also { it.execute() }
