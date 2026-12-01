package io.github.antonldev.radiodroid3.players

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.mpd.MPDClient
import io.github.antonldev.radiodroid3.players.mpd.MPDServerData
import io.github.antonldev.radiodroid3.players.mpd.tasks.MPDPlayTask
import io.github.antonldev.radiodroid3.station.DataRadioStation
import java.lang.ref.WeakReference

class PlayStationTask(
    private val stationToPlay: DataRadioStation,
    ctx: Context,
    private val playFunc: PlayFunc,
    private val postExecuteTask: PostExecuteTask?
) {
    fun interface PlayFunc {
        fun play(url: String)
    }

    enum class ExecutionResult {
        FAILURE,
        SUCCESS
    }

    fun interface PostExecuteTask {
        fun onPostExecute(executionResult: ExecutionResult)
    }

    private val contextWeakReference = WeakReference(ctx)
    private var job: Job? = null

    fun execute() {
        job?.cancel()
        val ctx = contextWeakReference.get() ?: return

        LocalBroadcastManager.getInstance(ctx).sendBroadcast(Intent(ActivityMain.ACTION_SHOW_LOADING))

        val radioDroidApp = ctx.applicationContext as RadioDroidApp
        val historyManager = radioDroidApp.historyManager
        historyManager.add(stationToPlay)

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        val autoFavorite = sharedPref.getBoolean("auto_favorite", false)

        if (autoFavorite) {
            val favouriteManager = radioDroidApp.favouriteManager
            if (!favouriteManager.has(stationToPlay.StationUuid)) {
                favouriteManager.add(stationToPlay)
                Toast.makeText(ctx, ctx.getString(R.string.notify_autostarred), Toast.LENGTH_SHORT).show()
            }
        }

        job = CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                val bgCtx = contextWeakReference.get() ?: return@withContext null
                val app = bgCtx.applicationContext as RadioDroidApp

                if (!stationToPlay.hasValidUuid()) {
                    if (!stationToPlay.refresh(app.httpClient, bgCtx)) {
                        return@withContext null
                    }
                }

                if (!isActive) {
                    return@withContext null
                }

                Utils.getRealStationLink(app.httpClient, bgCtx.applicationContext, stationToPlay.StationUuid)
            }

            if (!isActive) return@launch

            val postCtx = contextWeakReference.get() ?: return@launch
            LocalBroadcastManager.getInstance(postCtx).sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))

            if (result != null) {
                stationToPlay.playableUrl = result
                playFunc.play(result)
            } else {
                Toast.makeText(
                    postCtx.applicationContext,
                    postCtx.resources.getText(R.string.error_station_load),
                    Toast.LENGTH_SHORT
                ).show()
            }

            postExecuteTask?.onPostExecute(
                if (result != null) ExecutionResult.SUCCESS else ExecutionResult.FAILURE
            )
        }
    }

    fun cancel(@Suppress("UNUSED_PARAMETER") mayInterruptIfRunning: Boolean = false) {
        job?.cancel()
    }

    companion object {
        @JvmStatic
        fun playMPD(
            mpdClient: MPDClient,
            mpdServerData: MPDServerData,
            stationToPlay: DataRadioStation,
            ctx: Context
        ): PlayStationTask {
            return PlayStationTask(
                stationToPlay,
                ctx,
                { url -> mpdClient.enqueueTask(mpdServerData, MPDPlayTask(url, null)) },
                null
            )
        }

        @JvmStatic
        fun playExternal(stationToPlay: DataRadioStation, ctx: Context): PlayStationTask {
            return PlayStationTask(
                stationToPlay,
                ctx,
                { url ->
                    val share = Intent(Intent.ACTION_VIEW)
                    share.setDataAndType(Uri.parse(url), "audio/*")
                    ctx.startActivity(share)
                },
                null
            )
        }

        @JvmStatic
        fun playCAST(stationToPlay: DataRadioStation, ctx: Context): PlayStationTask {
            val radioDroidApp = ctx.applicationContext as RadioDroidApp
            val castHandler = radioDroidApp.castHandler
            return PlayStationTask(
                stationToPlay,
                ctx,
                { url -> castHandler.playRemote(stationToPlay.Name, url, stationToPlay.IconUrl) },
                null
            )
        }
    }
}
