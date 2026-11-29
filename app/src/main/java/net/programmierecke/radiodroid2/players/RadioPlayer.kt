package net.programmierecke.radiodroid2.players

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.preference.PreferenceManager
import net.programmierecke.radiodroid2.BuildConfig
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.players.exoplayer.ExoPlayerWrapper
import net.programmierecke.radiodroid2.recording.Recordable
import net.programmierecke.radiodroid2.recording.RecordableListener
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.live.ShoutcastInfo
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo
import java.util.concurrent.TimeUnit

@UnstableApi
class RadioPlayer(private val mainContext: Context) :
    PlayerWrapper.PlayListener,
    Recordable {

    interface PlayerListener {
        fun onStateChanged(status: PlayState, audioSessionId: Int)
        fun onPlayerWarning(messageId: Int)
        fun onPlayerError(messageId: Int)
        fun onBufferedTimeUpdate(bufferedMs: Long)
        fun foundShoutcastStream(bitrate: ShoutcastInfo?, isHls: Boolean)
        fun foundLiveStreamInfo(liveInfo: StreamLiveInfo?)
    }

    private val playerThreadHandler: Handler = Handler(Looper.getMainLooper())
    private val currentPlayer: PlayerWrapper = ExoPlayerWrapper()

    private var streamName: String? = null
    private var playerListener: PlayerListener? = null
    private var playState = PlayState.Idle
    private var lastLiveInfo: StreamLiveInfo? = null
    private var playStationTask: PlayStationTask? = null

    private val bufferCheckRunnable = object : Runnable {
        override fun run() {
            val bufferTimeMs = currentPlayer.getBufferedMs()
            playerListener?.onBufferedTimeUpdate(bufferTimeMs)
            if (BuildConfig.DEBUG) Log.d(TAG, String.format("buffered %d ms.", bufferTimeMs))
            playerThreadHandler.postDelayed(this, 2000)
        }
    }

    init {
        currentPlayer.setStateListener(this)
    }

    fun play(stationURL: String, streamName: String?, isAlarm: Boolean) {
        setState(PlayState.PrePlaying, -1)
        this.streamName = streamName

        val prefs = PreferenceManager.getDefaultSharedPreferences(mainContext.applicationContext)
        val connectTimeout = prefs.getInt("stream_connect_timeout", 4)
        val readTimeout = prefs.getInt("stream_read_timeout", 10)

        val radioDroidApp = mainContext.applicationContext as RadioDroidApp
        val customizedHttpClient = radioDroidApp.newHttpClient()
            .connectTimeout(connectTimeout.toLong(), TimeUnit.SECONDS)
            .readTimeout(readTimeout.toLong(), TimeUnit.SECONDS)
            .build()

        playerThreadHandler.post {
            currentPlayer.playRemote(customizedHttpClient, stationURL, mainContext, isAlarm)
        }
    }

    fun play(station: DataRadioStation, isAlarm: Boolean) {
        setState(PlayState.PrePlaying, -1)

        val task = PlayStationTask(
            station,
            mainContext,
            { _ -> play(station.playableUrl ?: station.StreamUrl, station.Name, isAlarm) },
            { executionResult ->
                playStationTask = null
                if (executionResult == PlayStationTask.ExecutionResult.FAILURE) {
                    onPlayerError(R.string.error_station_load)
                }
            }
        )
        playStationTask = task
        task.execute()
    }

    private fun cancelStationLinkRetrieval() {
        playStationTask?.cancel(true)
        playStationTask = null
    }

    // Rewind feature: jump back within the retained time-shift buffer.
    fun seekBackward(ms: Long) {
        playerThreadHandler.post { currentPlayer.seekBackward(ms) }
    }

    // Rewind feature: whether rewind is possible for the current stream.
    fun canSeekBackward(): Boolean {
        return (currentPlayer as? ExoPlayerWrapper)?.isRewindPossible() ?: false
    }

    // Rewind feature: jump forward to the live edge (undo a rewind).
    fun seekToLive() {
        playerThreadHandler.post {
            (currentPlayer as? ExoPlayerWrapper)?.seekToLive()
        }
    }

    // Rewind feature: whether playback is currently behind the live edge (rewound).
    fun isBehindLive(): Boolean {
        return (currentPlayer as? ExoPlayerWrapper)?.isBehindLive() ?: false
    }

    fun pause() {
        cancelStationLinkRetrieval()

        playerThreadHandler.post {
            if (playState == PlayState.Idle || playState == PlayState.Paused) {
                return@post
            }

            val audioSessionId = getAudioSessionId()
            currentPlayer.pause()

            if (BuildConfig.DEBUG) {
                playerThreadHandler.removeCallbacks(bufferCheckRunnable)
            }

            setState(PlayState.Paused, audioSessionId)
        }
    }

    fun stop() {
        if (playState == PlayState.Idle) {
            return
        }

        cancelStationLinkRetrieval()

        playerThreadHandler.post {
            val audioSessionId = getAudioSessionId()
            currentPlayer.stop()

            if (BuildConfig.DEBUG) {
                playerThreadHandler.removeCallbacks(bufferCheckRunnable)
            }

            setState(PlayState.Idle, audioSessionId)
        }
    }

    fun destroy() {
        stop()
    }

    fun isPlaying(): Boolean = playState == PlayState.PrePlaying || playState == PlayState.Playing

    fun getAudioSessionId(): Int = currentPlayer.getAudioSessionId()

    fun setVolume(volume: Float) {
        currentPlayer.setVolume(volume)
    }

    override fun canRecord(): Boolean = currentPlayer.canRecord()

    override fun startRecording(recordableListener: RecordableListener) {
        currentPlayer.startRecording(recordableListener)
    }

    override fun stopRecording() {
        currentPlayer.stopRecording()
    }

    override fun isRecording(): Boolean = currentPlayer.isRecording()

    override fun getRecordNameFormattingArgs(): Map<String, String> {
        val args = HashMap<String, String>()
        args["station"] = Utils.sanitizeName(streamName ?: "")

        val info = lastLiveInfo
        if (info != null) {
            args["artist"] = Utils.sanitizeName(info.artist)
            args["track"] = Utils.sanitizeName(info.track)
        } else {
            args["artist"] = "-"
            args["track"] = "-"
        }

        return args
    }

    override fun getExtension(): String? = currentPlayer.getExtension()

    fun runInPlayerThread(runnable: Runnable) {
        playerThreadHandler.post(runnable)
    }

    fun setPlayerListener(listener: PlayerListener?) {
        playerListener = listener
    }

    fun getPlayState(): PlayState = playState

    private fun setState(state: PlayState, audioSessionId: Int) {
        if (BuildConfig.DEBUG) Log.d(TAG, String.format("set state '%s'", state.name))

        if (playState == state) {
            return
        }

        if (BuildConfig.DEBUG) {
            if (state == PlayState.Playing) {
                playerThreadHandler.removeCallbacks(bufferCheckRunnable)
                playerThreadHandler.post(bufferCheckRunnable)
            } else {
                playerThreadHandler.removeCallbacks(bufferCheckRunnable)
            }
        }

        playState = state
        playerListener?.onStateChanged(state, audioSessionId)
    }

    fun getTotalTransferredBytes(): Long = currentPlayer.getTotalTransferredBytes()

    fun getCurrentPlaybackTransferredBytes(): Long = currentPlayer.getCurrentPlaybackTransferredBytes()

    fun getBufferedSeconds(): Long = currentPlayer.getBufferedMs() / 1000

    fun isLocal(): Boolean = currentPlayer.isLocal()

    override fun onStateChanged(state: PlayState) {
        setState(state, getAudioSessionId())
    }

    override fun onPlayerWarning(messageId: Int) {
        playerThreadHandler.post { playerListener?.onPlayerWarning(messageId) }
    }

    override fun onPlayerError(messageId: Int) {
        pause()
        playerThreadHandler.post { playerListener?.onPlayerError(messageId) }
    }

    override fun onDataSourceShoutcastInfo(shoutcastInfo: ShoutcastInfo?, isHls: Boolean) {
        playerListener?.foundShoutcastStream(shoutcastInfo, isHls)
    }

    override fun onDataSourceStreamLiveInfo(liveInfo: StreamLiveInfo?) {
        lastLiveInfo = liveInfo
        playerListener?.foundLiveStreamInfo(liveInfo)
    }

    companion object {
        private const val TAG = "RadioPlayer"
    }
}
