package io.github.antonldev.radiodroid3.station.live.metadata

import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmMetadataSearcher
import okhttp3.OkHttpClient

class TrackMetadataSearcher(httpClient: OkHttpClient) {
    private val lfmMetadataSearcher: LfmMetadataSearcher = LfmMetadataSearcher(httpClient)

    fun fetchTrackMetadata(
        lastFMApiKey: String?,
        artist: String?,
        track: String,
        trackMetadataCallback: TrackMetadataCallback
    ) {
        lfmMetadataSearcher.fetchTrackMetadata(lastFMApiKey, artist, track, trackMetadataCallback)
    }
}
