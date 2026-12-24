package io.github.antonldev.radiodroid3.service

import android.content.ContextWrapper
import android.content.res.Resources
import android.support.v4.media.session.PlaybackStateCompat
import io.github.antonldev.radiodroid3.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlayerMediaSessionHelperTest {

    @Suppress("DEPRECATION")
    private class FakeResources : Resources(null, null, null) {
        override fun getString(id: Int): String = "string:$id"
    }

    private val context = object : ContextWrapper(null) {
        private val resources = FakeResources()
        override fun getResources(): Resources = resources
    }

    private fun build(state: Int, lastError: Int = -1, requestError: Int = -1) =
        PlayerMediaSessionHelper.buildPlaybackState(
            context = context,
            state = state,
            player = null,
            pauseReason = PauseReason.NONE,
            lastErrorFromPlayer = lastError,
            playRequestError = requestError
        )

    @Test
    fun failedRequestWhilePlaying_keepsPlayingAndCarriesTheReason() {
        val state = build(PlaybackStateCompat.STATE_PLAYING, requestError = R.string.error_station_not_found)

        assertEquals(PlaybackStateCompat.STATE_PLAYING, state.state)
        assertEquals("string:${R.string.error_station_not_found}", state.errorMessage)
    }

    @Test
    fun failedRequestWhileStopped_isAnErrorStateWithTheReason() {
        val state = build(PlaybackStateCompat.STATE_ERROR, lastError = R.string.error_station_load)

        assertEquals(PlaybackStateCompat.STATE_ERROR, state.state)
        assertEquals("string:${R.string.error_station_load}", state.errorMessage)
    }

    @Test
    fun normalPlayback_hasNoErrorMessage() {
        assertNull(build(PlaybackStateCompat.STATE_PLAYING).errorMessage)
    }
}
