package io.github.antonldev.radiodroid3.station.live.metadata

import io.github.antonldev.radiodroid3.station.live.metadata.deezer.DeezerMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.itunes.ItunesMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.musicbrainz.MusicBrainzMetadataSearcher
import okhttp3.OkHttpClient

/**
 * Resolves track metadata and album artwork using Last.fm (when an API key is configured),
 * falling back to keyless MusicBrainz + Cover Art Archive, Deezer, and iTunes Search.
 */
class TrackMetadataSearcher(
    httpClient: OkHttpClient,
    private val lfmMetadataSearcher: LfmMetadataSearcher = LfmMetadataSearcher(httpClient),
    private val musicBrainzMetadataSearcher: MusicBrainzMetadataSearcher = MusicBrainzMetadataSearcher(httpClient),
    private val deezerMetadataSearcher: DeezerMetadataSearcher = DeezerMetadataSearcher(httpClient),
    private val itunesMetadataSearcher: ItunesMetadataSearcher = ItunesMetadataSearcher(httpClient)
) {

    fun fetchTrackMetadata(
        lastFMApiKey: String?,
        artist: String?,
        track: String,
        trackMetadataCallback: TrackMetadataCallback
    ) {
        if (!lastFMApiKey.isNullOrBlank()) {
            lfmMetadataSearcher.fetchTrackMetadata(
                lastFMApiKey,
                artist,
                track,
                object : TrackMetadataCallback {
                    override fun onSuccess(trackMetadata: TrackMetadata) {
                        if (!trackMetadata.albumArts.isNullOrEmpty()) {
                            trackMetadataCallback.onSuccess(trackMetadata)
                        } else {
                            fetchFromMusicBrainzThenFallbacks(artist, track, trackMetadataCallback)
                        }
                    }

                    override fun onFailure(failureType: TrackMetadataCallback.FailureType) {
                        fetchFromMusicBrainzThenFallbacks(artist, track, trackMetadataCallback)
                    }
                }
            )
        } else {
            fetchFromMusicBrainzThenFallbacks(artist, track, trackMetadataCallback)
        }
    }

    private fun fetchFromMusicBrainzThenFallbacks(
        artist: String?,
        track: String,
        trackMetadataCallback: TrackMetadataCallback
    ) {
        musicBrainzMetadataSearcher.fetchTrackMetadata(
            artist,
            track,
            object : TrackMetadataCallback {
                override fun onSuccess(trackMetadata: TrackMetadata) {
                    if (!trackMetadata.albumArts.isNullOrEmpty()) {
                        trackMetadataCallback.onSuccess(trackMetadata)
                    } else {
                        fetchFromDeezerThenItunes(artist, track, trackMetadataCallback)
                    }
                }

                override fun onFailure(failureType: TrackMetadataCallback.FailureType) {
                    fetchFromDeezerThenItunes(artist, track, trackMetadataCallback)
                }
            }
        )
    }

    private fun fetchFromDeezerThenItunes(
        artist: String?,
        track: String,
        trackMetadataCallback: TrackMetadataCallback
    ) {
        deezerMetadataSearcher.fetchTrackMetadata(
            artist,
            track,
            object : TrackMetadataCallback {
                override fun onSuccess(trackMetadata: TrackMetadata) {
                    if (!trackMetadata.albumArts.isNullOrEmpty()) {
                        trackMetadataCallback.onSuccess(trackMetadata)
                    } else {
                        itunesMetadataSearcher.fetchTrackMetadata(artist, track, trackMetadataCallback)
                    }
                }

                override fun onFailure(failureType: TrackMetadataCallback.FailureType) {
                    itunesMetadataSearcher.fetchTrackMetadata(artist, track, trackMetadataCallback)
                }
            }
        )
    }
}
