package io.github.antonldev.radiodroid3.players.exoplayer

import androidx.media3.common.PlaybackException
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.players.PlayerWrapper
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ExoPlayerWrapperErrorTest {

    private class RecordingListener : PlayerWrapper.PlayListener {
        val errors = mutableListOf<Int>()

        override fun onStateChanged(state: PlayState) = Unit
        override fun onPlayerWarning(messageId: Int) = Unit
        override fun onPlayerError(messageId: Int) {
            errors += messageId
        }
        override fun onDataSourceShoutcastInfo(shoutcastInfo: ShoutcastInfo?, isHls: Boolean) = Unit
        override fun onDataSourceStreamLiveInfo(liveInfo: StreamLiveInfo?) = Unit
    }

    private val listener = RecordingListener()
    private val wrapper = ExoPlayerWrapper().apply { setStateListener(listener) }

    @Test
    fun fatalPlayerError_isReportedEvenWithoutPendingNetworkResume() {
        // e.g. "Decoder failed: c2.android.mp3.decoder": ExoPlayer goes idle and never recovers.
        val error = PlaybackException("decoder failed", null, PlaybackException.ERROR_CODE_DECODING_FAILED)

        wrapper.onPlayerErrorChanged(error)

        assertEquals(listOf(R.string.error_play_stream), listener.errors)
    }

    @Test
    fun clearedPlayerError_isNotReported() {
        wrapper.onPlayerErrorChanged(null)

        assertEquals(emptyList<Int>(), listener.errors)
    }
}
