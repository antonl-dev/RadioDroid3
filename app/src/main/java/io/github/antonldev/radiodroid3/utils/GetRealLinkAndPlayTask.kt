package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.os.RemoteException
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.IPlayerService
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.station.DataRadioStation
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference

class GetRealLinkAndPlayTask(
    context: Context,
    private val station: DataRadioStation,
    playerService: IPlayerService?,
    private val onFailure: (() -> Unit)? = null
) {
    private val contextRef = WeakReference(context)
    private val playerServiceRef = WeakReference(playerService)
    private val httpClient: OkHttpClient = (context.applicationContext as RadioDroidApp).httpClient
    private var job: Job? = null

    fun execute() {
        job?.cancel()
        job = CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                val context = contextRef.get()
                if (context != null) {
                    Utils.resolvePlayableStreamUrl(httpClient, context.applicationContext, station)
                } else {
                    null
                }
            }

            val playerService = playerServiceRef.get()
            if (!isActive) return@launch
            if (result != null && playerService != null) {
                try {
                    station.playableUrl = result
                    playerService.SetStation(station)
                    playerService.Play(false)
                } catch (e: RemoteException) {
                    Log.e("GetRealLinkAndPlayTask", "Failed to start playback on service", e)
                    onFailure?.invoke()
                }
            } else {
                onFailure?.invoke()
            }
        }
    }

    fun cancel(@Suppress("UNUSED_PARAMETER") mayInterruptIfRunning: Boolean = false) {
        job?.cancel()
    }
}
