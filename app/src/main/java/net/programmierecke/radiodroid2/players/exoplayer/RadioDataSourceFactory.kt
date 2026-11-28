package net.programmierecke.radiodroid2.players.exoplayer

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.TransferListener
import okhttp3.OkHttpClient

@UnstableApi
class RadioDataSourceFactory(
    private val httpClient: OkHttpClient,
    private val transferListener: TransferListener,
    private val dataSourceListener: IcyDataSource.IcyDataSourceListener,
    private val retryTimeout: Long,
    private val retryDelay: Long,
    private val rewindBufferBytes: Int
) : DataSource.Factory {

    // The most recently created ring buffer, so the player can release() it on stop.
    // ProgressiveMediaSource creates one DataSource per media period, which for our live
    // single-item playback is effectively one instance per playRemote().
    var ringBuffer: RingBufferDataSource? = null
        private set

    override fun createDataSource(): DataSource {
        val icyDataSource = IcyDataSource(httpClient, transferListener, dataSourceListener)
        if (rewindBufferBytes > 0) {
            // Wrap the live source in a time-shift ring buffer so backward seeks can be
            // served from retained bytes (rewind feature).
            val buffer = RingBufferDataSource(icyDataSource, rewindBufferBytes)
            ringBuffer = buffer
            return buffer
        }
        return icyDataSource
    }
}
