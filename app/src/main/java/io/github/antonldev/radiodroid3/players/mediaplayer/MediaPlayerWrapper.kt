package io.github.antonldev.radiodroid3.players.mediaplayer

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.util.Log
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.PlayerWrapper
import io.github.antonldev.radiodroid3.recording.RecordableListener
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class MediaPlayerWrapper(private val playerThreadHandler: Handler) :
    PlayerWrapper, StreamProxyListener {

    private var mediaPlayer: MediaPlayer? = null
    private var proxy: StreamProxy? = null
    private var stateListener: PlayerWrapper.PlayListener? = null

    private var streamUrl: String? = null
    private var context: Context? = null
    private var isAlarm = false
    private var isHls = false

    private var totalTransferredBytes: Long = 0
    private var currentPlaybackTransferredBytes: Long = 0

    private val playerIsInLegalState = AtomicBoolean(false)

    override fun playRemote(
        httpClient: OkHttpClient,
        streamUrl: String,
        context: Context,
        isAlarm: Boolean
    ) {
        if (streamUrl != this.streamUrl) {
            currentPlaybackTransferredBytes = 0
        }

        this.streamUrl = streamUrl
        this.context = context
        this.isAlarm = isAlarm

        Log.v(TAG, "Stream url:$streamUrl")

        isHls = Utils.urlIndicatesHlsStream(streamUrl)

        if (!isHls) {
            if (proxy != null) {
                if (BuildConfig.DEBUG) Log.d(TAG, "stopping old proxy.")
                stopProxy()
            }

            proxy = StreamProxy(httpClient, streamUrl, this)
        } else {
            stopProxy()
            onStreamCreated(streamUrl)
        }
    }

    private fun playProxyStream(proxyUrl: String, isAlarm: Boolean) {
        playerIsInLegalState.set(false)

        val mp = mediaPlayer ?: MediaPlayer().also { mediaPlayer = it }

        if (mp.isPlaying) {
            mp.stop()
        }

        mp.reset()

        try {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .setUsage(if (isAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
                .build()
            mp.setAudioAttributes(audioAttributes)
            mp.setDataSource(proxyUrl)
            mp.prepareAsync()

            mp.setOnPreparedListener {
                playerIsInLegalState.set(true)
                stateListener?.onStateChanged(PlayState.PrePlaying)
                mp.start()
                stateListener?.onStateChanged(PlayState.Playing)
            }

            mp.setOnErrorListener { _, _, _ ->
                stateListener?.onPlayerError(R.string.error_play_stream)
                true
            }
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "$e")
            stateListener?.onPlayerError(R.string.error_stream_url)
        } catch (e: IOException) {
            Log.e(TAG, "$e")
            stateListener?.onPlayerError(R.string.error_caching_stream)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "$e")
            stateListener?.onPlayerError(R.string.error_play_stream)
        } catch (e: SecurityException) {
            Log.e(TAG, "$e")
            stateListener?.onPlayerError(R.string.error_play_stream)
        }
    }

    override fun pause() {
        val mp = mediaPlayer
        if (mp != null) {
            if (mp.isPlaying) {
                mp.stop()
                mp.reset()
                stateListener?.onStateChanged(PlayState.Paused)
            } else {
                stop()
            }
        }

        stopProxy()
    }

    override fun stop() {
        val mp = mediaPlayer
        if (mp != null) {
            playerIsInLegalState.set(false)
            if (mp.isPlaying) {
                mp.stop()
            }
            mp.release()
            mediaPlayer = null
            playerIsInLegalState.set(true)
        }

        stateListener?.onStateChanged(PlayState.Idle)
        stopProxy()
    }

    override fun isPlaying(): Boolean {
        val mp = mediaPlayer ?: return false
        // If player is in illegal state it is either starting playback or stopping it so we treat
        // it as playing state.
        return !playerIsInLegalState.get() || mp.isPlaying
    }

    override fun getBufferedMs(): Long = -1

    // Rewind feature: MediaPlayer streams live and retains no back-buffer, so it cannot rewind.
    override fun seekBackward(ms: Long): Long = 0

    override fun getAudioSessionId(): Int = mediaPlayer?.audioSessionId ?: 0

    override fun getTotalTransferredBytes(): Long = totalTransferredBytes

    override fun getCurrentPlaybackTransferredBytes(): Long = currentPlaybackTransferredBytes

    override fun isLocal(): Boolean = true

    override fun setVolume(newVolume: Float) {
        mediaPlayer?.setVolume(newVolume, newVolume)
    }

    override fun setStateListener(listener: PlayerWrapper.PlayListener?) {
        stateListener = listener
    }

    override fun canRecord(): Boolean = mediaPlayer != null && !isHls

    override fun startRecording(recordableListener: RecordableListener) {
        proxy?.startRecording(recordableListener)
    }

    override fun stopRecording() {
        proxy?.stopRecording()
    }

    override fun isRecording(): Boolean = proxy?.isRecording() == true

    override fun getRecordNameFormattingArgs(): Map<String, String>? = null

    override fun getExtension(): String? = proxy?.getExtension()

    override fun onFoundShoutcastStream(bitrate: ShoutcastInfo?, isHls: Boolean) {
        stateListener?.onDataSourceShoutcastInfo(bitrate, isHls)
    }

    override fun onFoundLiveStreamInfo(liveInfo: StreamLiveInfo?) {
        stateListener?.onDataSourceStreamLiveInfo(liveInfo)
    }

    override fun onStreamCreated(proxyConnection: String) {
        playerThreadHandler.post {
            playProxyStream(proxyConnection, isAlarm)
        }
    }

    override fun onStreamStopped() {
        stop()
    }

    override fun onBytesRead(buffer: ByteArray, offset: Int, length: Int) {
        totalTransferredBytes += length
        currentPlaybackTransferredBytes += length
    }

    private fun stopProxy() {
        proxy?.let {
            try {
                it.stop()
            } catch (e: IOException) {
                Log.e(TAG, "proxy stop exception: ", e)
            } catch (e: IllegalStateException) {
                Log.e(TAG, "proxy stop exception: ", e)
            }
            proxy = null
        }
    }

    companion object {
        private const val TAG = "MediaPlayerWrapper"
    }
}
