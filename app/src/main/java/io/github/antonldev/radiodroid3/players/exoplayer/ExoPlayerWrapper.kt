package io.github.antonldev.radiodroid3.players.exoplayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.metadata.icy.IcyHeaders
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.Id3Frame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.PlayerWrapper
import io.github.antonldev.radiodroid3.recording.RecordableListener
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import okhttp3.OkHttpClient
import kotlin.math.max

@UnstableApi
class ExoPlayerWrapper :
    PlayerWrapper,
    IcyDataSource.IcyDataSourceListener,
    Player.Listener {

    private var player: ExoPlayer? = null
    private var stateListener: PlayerWrapper.PlayListener? = null
    private var streamUrl: String? = null
    private var recordableListener: RecordableListener? = null

    private var totalTransferredBytes: Long = 0
    private var currentPlaybackTransferredBytes: Long = 0

    private var isHls = false
    private var isPlayingFlag = false

    private var playerThreadHandler: Handler? = null
    private var context: Context? = null
    private var audioSource: MediaSource? = null
    private var radioDataSourceFactory: RadioDataSourceFactory? = null
    private var rewindEnabled = false
    private var fullStopTask: Runnable? = null
    private val bufferingMonitor = BufferingMonitor()

    private val networkChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val currentPlayer = player
            val currentSource = audioSource
            val canResumePlayback = fullStopTask != null && currentPlayer != null && currentSource != null
            if (canResumePlayback && Utils.hasAnyConnection(context)) {
                Log.i(TAG, "Regained connection. Resuming playback.")
                cancelStopTask()
                currentPlayer.setMediaSource(currentSource)
                currentPlayer.prepare()
                currentPlayer.playWhenReady = true
            }
        }
    }

    override fun playRemote(
        httpClient: OkHttpClient,
        streamUrl: String,
        context: Context,
        isAlarm: Boolean
    ) {
        if (streamUrl != this.streamUrl) {
            currentPlaybackTransferredBytes = 0
        }

        this.context = context
        this.streamUrl = streamUrl

        cancelStopTask()
        bufferingMonitor.reset()
        stateListener?.onStateChanged(PlayState.PrePlaying)

        rewindEnabled = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            .getBoolean("enable_rewind", true)

        player?.stop()

        if (player == null) {
            val playerBuilder = ExoPlayer.Builder(context)
            if (rewindEnabled) {
                val loadControl: LoadControl = DefaultLoadControl.Builder()
                    .setBackBuffer(REWIND_BACK_BUFFER_MS, /* retainBackBufferFromKeyframe= */ true)
                    .build()
                playerBuilder.setLoadControl(loadControl)
            }
            val newPlayer = playerBuilder.build()
            newPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(if (isAlarm) C.USAGE_ALARM else C.USAGE_MEDIA)
                    .build(),
                false
            )
            newPlayer.addListener(this)
            newPlayer.addAnalyticsListener(AnalyticEventListener())
            player = newPlayer
        }

        if (playerThreadHandler == null) {
            playerThreadHandler = Handler(Looper.getMainLooper())
        }

        isHls = Utils.urlIndicatesHlsStream(streamUrl)

        val rewindBufferBytes = if (rewindEnabled && !isHls) REWIND_RING_BUFFER_BYTES else 0
        val factory = RadioDataSourceFactory(
            httpClient,
            DefaultBandwidthMeter.Builder(context).build(),
            this,
            rewindBufferBytes
        )
        radioDataSourceFactory = factory
        val dataSourceFactory: DataSource.Factory = factory

        val currentPlayer = player!!
        val mediaItem = MediaItem.fromUri(Uri.parse(streamUrl))
        val source: MediaSource = if (!isHls) {
            ProgressiveMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(CustomLoadErrorHandlingPolicy(context))
                .createMediaSource(mediaItem)
        } else {
            HlsMediaSource.Factory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(CustomLoadErrorHandlingPolicy(context))
                .createMediaSource(mediaItem)
        }
        audioSource = source
        currentPlayer.setMediaSource(source)
        currentPlayer.prepare()
        currentPlayer.playWhenReady = true

        @Suppress("DEPRECATION")
        context.registerReceiver(
            networkChangedReceiver,
            IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
        )
    }

    fun getRewindableMs(): Long {
        val ringBuffer = radioDataSourceFactory?.ringBuffer ?: return 0
        return ringBuffer.rewindableMs
    }

    fun isRewindPossible(): Boolean = radioDataSourceFactory?.ringBuffer != null

    private fun releaseRingBuffer() {
        radioDataSourceFactory?.ringBuffer?.release()
    }

    override fun pause() {
        Log.i(TAG, "Pause. Stopping exoplayer.")
        cancelStopTask()
        bufferingMonitor.reset()

        player?.let { currentPlayer ->
            context?.unregisterReceiver(networkChangedReceiver)
            currentPlayer.stop()
            currentPlayer.release()
            player = null
            releaseRingBuffer()
        }
    }

    override fun stop() {
        Log.i(TAG, "Stopping exoplayer.")
        cancelStopTask()
        bufferingMonitor.reset()

        player?.let { currentPlayer ->
            context?.unregisterReceiver(networkChangedReceiver)
            currentPlayer.stop()
            currentPlayer.release()
            player = null
            releaseRingBuffer()
        }

        stopRecording()
    }

    override fun isPlaying(): Boolean = player != null && isPlayingFlag

    override fun getBufferedMs(): Long {
        val currentPlayer = player ?: return 0
        return (currentPlayer.bufferedPosition - currentPlayer.currentPosition).toInt().toLong()
    }

    override fun seekBackward(ms: Long): Long {
        val currentPlayer = player
        val ringBuffer = radioDataSourceFactory?.ringBuffer
        var movedMs = 0L
        if (currentPlayer != null && ringBuffer != null) {
            movedMs = ringBuffer.rewindBy(ms)
            if (movedMs > 0) {
                currentPlayer.seekTo(0)
                currentPlayer.playWhenReady = true
            }
            Log.d(TAG, "seekBackward: requested=$ms movedMs=$movedMs")
        } else if (currentPlayer != null) {
            Log.w(TAG, "seekBackward: no ring buffer (HLS or disabled), cannot rewind")
        }
        return movedMs
    }

    fun seekToLive(): Long {
        val currentPlayer = player
        val ringBuffer = radioDataSourceFactory?.ringBuffer
        var movedMs = 0L
        if (currentPlayer != null && ringBuffer != null) {
            movedMs = ringBuffer.seekToLive()
            if (movedMs > 0) {
                currentPlayer.seekTo(0)
                currentPlayer.playWhenReady = true
            }
            Log.d(TAG, "seekToLive: movedMs=$movedMs")
        }
        return movedMs
    }

    fun isBehindLive(): Boolean {
        val ringBuffer = radioDataSourceFactory?.ringBuffer
        return ringBuffer != null && ringBuffer.isBehindLive
    }

    override fun getAudioSessionId(): Int = player?.audioSessionId ?: 0

    override fun getTotalTransferredBytes(): Long = totalTransferredBytes

    override fun getCurrentPlaybackTransferredBytes(): Long = currentPlaybackTransferredBytes

    override fun isLocal(): Boolean = true

    override fun setVolume(newVolume: Float) {
        player?.volume = newVolume
    }

    override fun setStateListener(listener: PlayerWrapper.PlayListener?) {
        stateListener = listener
    }

    override fun onDataSourceConnected() {
        // No-op
    }

    override fun onDataSourceConnectionLost() {
        // No-op
    }

    override fun onMetadata(metadata: Metadata) {
        if (BuildConfig.DEBUG) Log.d(TAG, "META: $metadata")
        val length = metadata.length()
        for (i in 0 until length) {
            when (val entry = metadata[i]) {
                is IcyInfo -> {
                    Log.d(TAG, "IcyInfo: $entry")
                    entry.title?.let { title ->
                        val rawMetadata = hashMapOf("StreamTitle" to title)
                        onDataSourceStreamLiveInfo(StreamLiveInfo(rawMetadata))
                    }
                }
                is IcyHeaders -> {
                    Log.d(TAG, "IcyHeaders: $entry")
                    onDataSourceShoutcastInfo(ShoutcastInfo(entry))
                }
                is Id3Frame -> {
                    if (BuildConfig.DEBUG) Log.d(TAG, "id3 metadata: $entry")
                }
            }
        }
        extractId3StreamTitle(metadata)?.let { id3Title ->
            val rawMetadata = hashMapOf("StreamTitle" to id3Title)
            onDataSourceStreamLiveInfo(StreamLiveInfo(rawMetadata))
        }
    }

    override fun onDataSourceConnectionLostIrrecoverably() {
        Log.i(TAG, "Connection lost irrecoverably.")
    }

    internal fun resumeWhenNetworkConnected() {
        val handler = playerThreadHandler ?: return
        val ctx = context ?: return
        handler.post {
            val sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
            val resumeWithin = sharedPref.getInt("settings_resume_within", DEFAULT_RESUME_WITHIN_S)
            if (resumeWithin > 0) {
                Log.d(TAG, "Trying to resume playback within ${resumeWithin}s.")
                cancelStopTask()

                val stopRunnable = Runnable {
                    stop()
                    stateListener?.onPlayerError(R.string.giving_up_resume)
                    fullStopTask = null
                }
                fullStopTask = stopRunnable
                handler.postDelayed(stopRunnable, resumeWithin * MS_PER_SECOND)

                stateListener?.onPlayerWarning(R.string.warning_no_network_trying_resume)
            } else {
                stop()
                stateListener?.onPlayerError(R.string.error_stream_reconnect_timeout)
            }
        }
    }

    override fun onDataSourceShoutcastInfo(shoutcastInfo: ShoutcastInfo?) {
        stateListener?.onDataSourceShoutcastInfo(shoutcastInfo, false)

        val ringBuffer = radioDataSourceFactory?.ringBuffer
        if (ringBuffer != null && shoutcastInfo != null) {
            ringBuffer.setMetaint(shoutcastInfo.metadataOffset)
        }
    }

    override fun onDataSourceStreamLiveInfo(streamLiveInfo: StreamLiveInfo?) {
        stateListener?.onDataSourceStreamLiveInfo(streamLiveInfo)
    }

    override fun onDataSourceBytesRead(buffer: ByteArray, offset: Int, length: Int) {
        totalTransferredBytes += length
        currentPlaybackTransferredBytes += length

        recordableListener?.let { listener ->
            val recordingBuffer = ByteArray(length)
            System.arraycopy(buffer, offset, recordingBuffer, 0, length)
            listener.onBytesAvailable(recordingBuffer, 0, length)
        }
    }

    override fun canRecord(): Boolean = player != null

    override fun startRecording(recordableListener: RecordableListener) {
        this.recordableListener = recordableListener
    }

    override fun stopRecording() {
        recordableListener?.onRecordingEnded()
        recordableListener = null
    }

    override fun isRecording(): Boolean = recordableListener != null

    override fun getRecordNameFormattingArgs(): Map<String, String>? = null

    override fun getExtension(): String = if (isHls) "ts" else "mp3"

    private fun cancelStopTask() {
        fullStopTask?.let { task ->
            playerThreadHandler?.removeCallbacks(task)
            fullStopTask = null
        }
    }

    override fun onPlayerErrorChanged(error: PlaybackException?) {
        // Called with null when the error is cleared, e.g. on the next prepare().
        if (error == null) return
        Log.d(TAG, "Player error: ", error)
        // ExoPlayer is idle after an error and only resumes when asked to, so stop and report it
        // instead of leaving the session buffering. Retryable source errors are handled by
        // CustomLoadErrorHandlingPolicy before they reach this point.
        stop()
        stateListener?.onPlayerError(R.string.error_play_stream)
    }

    internal inner class CustomLoadErrorHandlingPolicy(ctx: Context) : DefaultLoadErrorHandlingPolicy() {
        private val sharedPrefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(ctx)

        private fun getSanitizedRetryDelaySettingsMs(): Int =
            max(sharedPrefs.getInt("settings_retry_delay", DEFAULT_RETRY_DELAY_MS), MIN_RETRY_DELAY_MS)

        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            var retryDelay = getSanitizedRetryDelaySettingsMs()
            val exception = loadErrorInfo.exception

            if (exception is HttpDataSource.InvalidContentTypeException) {
                stateListener?.onPlayerError(R.string.error_play_stream)
                return C.TIME_UNSET
            }

            context?.let { ctx ->
                if (!Utils.hasAnyConnection(ctx)) {
                    val resumeWithinS = sharedPrefs.getInt("settings_resume_within", DEFAULT_RESUME_WITHIN_S)
                    if (resumeWithinS > 0) {
                        resumeWhenNetworkConnected()
                        retryDelay += MS_PER_SECOND_INT * resumeWithinS
                    }
                }
            }

            if (BuildConfig.DEBUG) {
                Log.d(
                    TAG,
                    "Providing retry delay of ${retryDelay}ms error count: ${loadErrorInfo.errorCount}, " +
                        "exception ${exception.javaClass}, message: ${exception.message}"
                )
            }
            return retryDelay.toLong()
        }

        override fun getMinimumLoadableRetryCount(dataType: Int): Int =
            sharedPrefs.getInt("settings_retry_timeout", DEFAULT_RETRY_TIMEOUT_S) *
                MS_PER_SECOND_INT / getSanitizedRetryDelaySettingsMs() + 1
    }

    private inner class AnalyticEventListener : AnalyticsListener {
        private fun reportStallIfFrequent() {
            val ctx = context ?: return
            if (player?.playWhenReady == true &&
                bufferingMonitor.onStall(SystemClock.elapsedRealtime()) &&
                Utils.hasAnyConnection(ctx)
            ) {
                stateListener?.onPlayerWarning(R.string.warning_frequent_buffering)
            }
        }

        override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
            isPlayingFlag = state == Player.STATE_READY || state == Player.STATE_BUFFERING

            when (state) {
                Player.STATE_READY -> {
                    cancelStopTask()
                    bufferingMonitor.onPlaybackReady()
                    stateListener?.onStateChanged(PlayState.Playing)
                }
                Player.STATE_BUFFERING -> {
                    stateListener?.onStateChanged(PlayState.PrePlaying)
                    reportStallIfFrequent()
                }
            }
        }

        override fun onAudioUnderrun(
            eventTime: AnalyticsListener.EventTime,
            bufferSize: Int,
            bufferSizeMs: Long,
            elapsedSinceLastFeedMs: Long
        ) {
            reportStallIfFrequent()
        }
    }

    companion object {
        private const val TAG = "ExoPlayerWrapper"
        private const val DEFAULT_RESUME_WITHIN_S = 60
        private const val DEFAULT_RETRY_DELAY_MS = 100
        private const val MIN_RETRY_DELAY_MS = 10
        private const val DEFAULT_RETRY_TIMEOUT_S = 10
        private const val MS_PER_SECOND = 1000L
        private const val MS_PER_SECOND_INT = 1000
        private const val ESTIMATED_STREAM_BYTES_PER_SEC = 24 * 1024
        private const val REWIND_BACK_BUFFER_MS = 20_000
        private const val REWIND_RING_BUFFER_BYTES =
            (REWIND_BACK_BUFFER_MS / MS_PER_SECOND_INT) * ESTIMATED_STREAM_BYTES_PER_SEC

        /** Builds a `StreamTitle` string from HLS ID3 text frames (`TPE1`, `TIT2`, `TXXX`). */
        internal fun extractId3StreamTitle(metadata: Metadata): String? {
            val frames = (0 until metadata.length()).mapNotNull { metadata[it] as? TextInformationFrame }
            val customStreamTitle = frames.firstNonBlankValue {
                it.id == "TXXX" && it.description.equals("StreamTitle", ignoreCase = true)
            }
            if (customStreamTitle != null) return customStreamTitle
            val title = frames.firstNonBlankValue { it.id == "TIT2" }
            val artist = frames.firstNonBlankValue { it.id == "TPE1" }
            return combineArtistAndTitle(artist, title)
        }

        private inline fun List<TextInformationFrame>.firstNonBlankValue(
            predicate: (TextInformationFrame) -> Boolean
        ): String? = firstNotNullOfOrNull { frame ->
            if (!predicate(frame)) return@firstNotNullOfOrNull null
            frame.values.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        }

        private fun combineArtistAndTitle(artist: String?, title: String?): String? = when {
            title != null && artist != null && !title.contains(" - ") -> "$artist - $title"
            title != null -> title
            else -> artist
        }
    }
}
