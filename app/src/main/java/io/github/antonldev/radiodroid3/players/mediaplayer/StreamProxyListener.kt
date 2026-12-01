package io.github.antonldev.radiodroid3.players.mediaplayer

import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo

internal interface StreamProxyListener {
    fun onFoundShoutcastStream(bitrate: ShoutcastInfo?, isHls: Boolean)
    fun onFoundLiveStreamInfo(liveInfo: StreamLiveInfo?)
    fun onStreamCreated(proxyConnection: String)
    fun onStreamStopped()
    fun onBytesRead(buffer: ByteArray, offset: Int, length: Int)
}
