package io.github.antonldev.radiodroid3.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import android.support.v4.media.MediaBrowserCompat
import androidx.media.MediaBrowserServiceCompat
import io.github.antonldev.radiodroid3.IPlayerService
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.utils.GetRealLinkAndPlayTask
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RadioDroidBrowserService : MediaBrowserServiceCompat() {
    private lateinit var radioDroidBrowser: RadioDroidBrowser
    private var playerServiceConnection: ServiceConnection? = null
    private var playerService: IPlayerService? = null
    private var playTask: GetRealLinkAndPlayTask? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun handlePlayStationById(stationId: String) {
        val station = radioDroidBrowser.getStationById(stationId) ?: return
        playTask?.cancel(false)
        val service = playerService ?: return
        playTask = GetRealLinkAndPlayTask(this, station, service).also {
            it.execute()
        }
    }

    override fun onCreate() {
        super.onCreate()

        radioDroidBrowser = RadioDroidBrowser(application as RadioDroidApp)

        val anIntent = Intent(this, PlayerService::class.java).apply {
            putExtra(PlayerService.PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, true)
        }

        val connection = object : ServiceConnection {
            override fun onServiceConnected(componentName: ComponentName, iBinder: IBinder) {
                val service = IPlayerService.Stub.asInterface(iBinder)
                playerService = service
                try {
                    sessionToken = service.mediaSessionToken
                } catch (e: RemoteException) {
                    Log.e("RadioDroidBrowserSvc", "Failed to read media session token", e)
                }
            }

            override fun onServiceDisconnected(componentName: ComponentName) {
                playerService = null
            }
        }
        playerServiceConnection = connection
        bindService(anIntent, connection, Context.BIND_AUTO_CREATE)

        serviceScope.launch {
            PlayerEvents.playStationFromId.collect { stationId ->
                handlePlayStationById(stationId)
            }
        }

        val app = application as RadioDroidApp
        serviceScope.launch {
            RadioDroidBrowser.browseTreeChanges(
                app.favouriteManager.stationsFlow,
                app.historyManager.stationsFlow
            ).collect { parentId -> notifyChildrenChanged(parentId) }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        playerServiceConnection?.let { unbindService(it) }
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot? {
        return radioDroidBrowser.onGetRoot()
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<List<MediaBrowserCompat.MediaItem>>
    ) {
        radioDroidBrowser.onLoadChildren(parentId, result)
    }
}
