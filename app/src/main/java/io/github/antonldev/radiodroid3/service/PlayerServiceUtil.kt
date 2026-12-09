package io.github.antonldev.radiodroid3.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import android.widget.ImageView
import androidx.appcompat.content.res.AppCompatResources
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.IPlayerService
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import io.github.antonldev.radiodroid3.utils.ImageLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PlayerServiceUtil {

    private val _currentStationUuidFlow = MutableStateFlow<String?>(null)
    val currentStationUuidFlow: StateFlow<String?> = _currentStationUuidFlow.asStateFlow()

    internal fun updateCurrentStationUuid(uuid: String?) {
        _currentStationUuidFlow.value = uuid
    }

    private var mainContext: Context? = null
    private var mBound = false
    private var serviceConnection: ServiceConnection? = null
    private var itsPlayerService: IPlayerService? = null

    private inline fun callService(block: (IPlayerService) -> Unit) {
        val service = itsPlayerService ?: return
        try {
            block(service)
        } catch (e: RemoteException) {
            Log.e("", "$e")
        }
    }

    private inline fun <T> queryService(defaultValue: T, block: (IPlayerService) -> T): T {
        val service = itsPlayerService ?: return defaultValue
        return try {
            block(service)
        } catch (e: RemoteException) {
            Log.e("", "$e")
            defaultValue
        }
    }

    @JvmStatic
    fun startService(context: Context) {
        if (mBound) return

        val anIntent = Intent(context, PlayerService::class.java).apply {
            putExtra(PlayerService.PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, true)
        }
        mainContext = context
        val conn = createServiceConnection()
        serviceConnection = conn
        context.bindService(anIntent, conn, Context.BIND_AUTO_CREATE)
        mBound = true
    }

    @JvmStatic
    fun bindService(context: Context) {
        if (mBound) return

        mainContext = context
        val conn = createServiceConnection()
        serviceConnection = conn
        val anIntent = Intent(context, PlayerService::class.java)
        context.bindService(anIntent, conn, Context.BIND_AUTO_CREATE)
        mBound = true
    }

    private fun unBind(context: Context?) {
        val conn = serviceConnection
        if (context != null && conn != null) {
            try {
                context.unbindService(conn)
            } catch (_: Exception) {
            }
        }
        serviceConnection = null
        mBound = false
    }

    @JvmStatic
    fun shutdownService() {
        val ctx = mainContext ?: return
        try {
            if (BuildConfig.DEBUG) {
                Log.d("PlayerServiceUtil", "PlayerServiceUtil: shutdownService")
            }

            val anIntent = Intent(ctx, PlayerService::class.java)
            unBind(ctx)
            ctx.stopService(anIntent)
            itsPlayerService = null
            serviceConnection = null
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.d("PlayerServiceUtil", "PlayerServiceUtil: shutdownService E001:${e.message}")
            }
        }
    }

    private fun createServiceConnection(): ServiceConnection {
        return object : ServiceConnection {
            override fun onServiceConnected(className: ComponentName, binder: IBinder) {
                if (BuildConfig.DEBUG) {
                    Log.d("PLAYER", "Service came online")
                }
                itsPlayerService = IPlayerService.Stub.asInterface(binder)
                _currentStationUuidFlow.value = getStationId()

                mainContext?.let { ctx ->
                    val local = Intent().apply {
                        action = PlayerService.PLAYER_SERVICE_BOUND
                    }
                    LocalBroadcastManager.getInstance(ctx).sendBroadcast(local)
                }
            }

            override fun onServiceDisconnected(className: ComponentName) {
                if (BuildConfig.DEBUG) {
                    Log.d("PLAYER", "Service offline")
                }
                unBind(mainContext)
                itsPlayerService = null
            }
        }
    }

    @JvmStatic
    fun isServiceBound(): Boolean = itsPlayerService != null

    @JvmStatic
    fun isPlaying(): Boolean = queryService(false) { it.isPlaying }

    @JvmStatic
    fun getPlayerState(): PlayState = queryService(PlayState.Idle) { it.playerState }

    @JvmStatic
    fun stop() = callService { it.Stop() }

    @JvmStatic
    fun play(station: DataRadioStation?) = callService {
        it.SetStation(station)
        it.Play(false)
    }

    @JvmStatic
    fun setStation(station: DataRadioStation?) = callService { it.SetStation(station) }

    @JvmStatic
    fun skipToNext() = callService { it.SkipToNext() }

    @JvmStatic
    fun skipToPrevious() = callService { it.SkipToPrevious() }

    @JvmStatic
    fun seekBackward(ms: Long) = callService { it.SeekBackward(ms) }

    @JvmStatic
    fun canSeekBackward(): Boolean = queryService(false) { it.canSeekBackward() }

    @JvmStatic
    fun seekToLive() = callService { it.SeekToLive() }

    @JvmStatic
    fun isBehindLive(): Boolean = queryService(false) { it.isBehindLive }

    @JvmStatic
    fun pause(pauseReason: PauseReason) = callService { it.Pause(pauseReason) }

    @JvmStatic
    fun resume() = callService { it.Resume() }

    @JvmStatic
    fun clearTimer() = callService { it.clearTimer() }

    @JvmStatic
    fun addTimer(secondsAdd: Int) = callService { it.addTimer(secondsAdd) }

    @JvmStatic
    fun getTimerSeconds(): Long = queryService(0L) { it.timerSeconds }

    @JvmStatic
    fun getMetadataLive(): StreamLiveInfo =
        queryService(StreamLiveInfo(null)) { it.metadataLive ?: StreamLiveInfo(null) }

    @JvmStatic
    fun getStationId(): String? = queryService(null) { it.currentStationID }

    @JvmStatic
    fun getCurrentStation(): DataRadioStation? = queryService(null) { it.currentStation }

    @JvmStatic
    fun getStationIcon(holder: ImageView, fromUrl: String?) {
        if (fromUrl == null || fromUrl.trim().isEmpty()) {
            return
        }

        val stationImagePlaceholder =
            AppCompatResources.getDrawable(holder.context, R.drawable.ic_photo_24dp)
        ImageLoader.loadStationIconOfflineFirst(
            holder.context,
            fromUrl,
            holder,
            stationImagePlaceholder
        )
    }

    @JvmStatic
    fun getShoutcastInfo(): ShoutcastInfo? = queryService(null) { it.shoutcastInfo }

    @JvmStatic
    fun startRecording() = callService { it.startRecording() }

    @JvmStatic
    fun stopRecording() = callService { it.stopRecording() }

    @JvmStatic
    fun isRecording(): Boolean = queryService(false) { it.isRecording }

    @JvmStatic
    fun getCurrentRecordFileName(): String? = queryService(null) { it.currentRecordFileName }

    @JvmStatic
    fun getIsHls(): Boolean = queryService(false) { it.isHls }

    @JvmStatic
    fun getTransferredBytes(): Long = queryService(0L) { it.transferredBytes }

    @JvmStatic
    fun getBufferedSeconds(): Long = queryService(0L) { it.bufferedSeconds }

    @JvmStatic
    fun getLastPlayStartTime(): Long = queryService(0L) { it.lastPlayStartTime }

    @JvmStatic
    fun getPauseReason(): PauseReason = queryService(PauseReason.NONE) { it.pauseReason }

    @JvmStatic
    fun enableMPD(hostname: String?, port: Int) = callService { it.enableMPD(hostname, port) }

    @JvmStatic
    fun disableMPD() = callService { it.disableMPD() }

    @JvmStatic
    fun warnAboutMeteredConnection(playerType: PlayerType) =
        callService { it.warnAboutMeteredConnection(playerType) }

    @JvmStatic
    fun isNotificationActive(): Boolean = queryService(false) { it.isNotificationActive }
}
