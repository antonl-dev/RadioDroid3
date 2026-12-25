package io.github.antonldev.radiodroid3.station.live.metadata.lastfm

import com.google.gson.Gson
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadata
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataCallback
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.data.Image
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.data.LfmTrackMetadata
import io.github.antonldev.radiodroid3.utils.RateLimiter
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

private const val MIN_NORMALIZED_TRACK_LENGTH = 3

class LfmMetadataSearcher(private val httpClient: OkHttpClient) {
    private val gson = Gson()
    private val rateLimiter = RateLimiter(4, 60 * 1000)

    private fun tryNormalizeTrack(track: String): String? {
        val normalizedTrack = track
            .replace(Regex("\\(.*\\)"), "")
            .replace(Regex("\\[.*\\]"), "")
            .replace(Regex("\\*.*\\*"), "")
            .trim()
        return if (normalizedTrack == track) null else normalizedTrack
    }

    fun fetchTrackMetadata(
        lastFMApiKey: String?,
        artist: String?,
        track: String,
        trackMetadataCallback: TrackMetadataCallback
    ) {
        if (lastFMApiKey.isNullOrEmpty() || track.isEmpty()) {
            trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
            return
        }

        val trimmedArtist = artist?.trim() ?: ""
        val trimmedTrack = track.trim()

        if (rateLimiter.allowed()) {
            httpClient.newCall(buildRequest(lastFMApiKey, trimmedArtist, trimmedTrack))
                .enqueue(MetadataCallback(trackMetadataCallback, lastFMApiKey, trimmedArtist, trimmedTrack))
        } else {
            trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
        }
    }

    private fun buildRequest(lastFMApiKey: String, artist: String, track: String): Request {
        val url = String.format(API_GET_TRACK_METADATA, lastFMApiKey, artist, track).toHttpUrlOrNull()!!
        return Request.Builder().url(url).get().build()
    }

    private inner class MetadataCallback(
        private val trackMetadataCallback: TrackMetadataCallback,
        private val lastFMApiKey: String,
        private val artist: String,
        private val track: String
    ) : Callback {

        override fun onFailure(call: Call, e: IOException) {
            trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
        }

        override fun onResponse(call: Call, response: Response) {
            try {
                val body = response.body
                if (body == null) {
                    trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                    return
                }

                val lfmTrackMetadata = gson.fromJson(body.charStream(), LfmTrackMetadata::class.java)
                val trackData = lfmTrackMetadata?.track

                if (trackData == null) {
                    val normalizedTrack = tryNormalizeTrack(track)
                    if (normalizedTrack != null && normalizedTrack.length > MIN_NORMALIZED_TRACK_LENGTH) {
                        httpClient.newCall(buildRequest(lastFMApiKey, artist, normalizedTrack))
                            .enqueue(MetadataCallback(trackMetadataCallback, lastFMApiKey, artist, normalizedTrack))
                    } else {
                        trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                    }
                    return
                }

                val trackMetadata = TrackMetadata()
                if (trackData.artist != null) {
                    trackMetadata.artist = trackData.artist?.name
                }

                val albumArts = ArrayList<TrackMetadata.AlbumArt>()
                trackMetadata.albumArts = albumArts

                if (trackData.album != null) {
                    trackMetadata.album = trackData.album?.title
                    trackData.album?.image?.let { images -> populateAlbumArts(images, albumArts) }
                }

                trackMetadata.track = trackData.name
                trackMetadataCallback.onSuccess(trackMetadata)
            } catch (_: Exception) {
                trackMetadataCallback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
            }
        }

        private fun populateAlbumArts(
            images: List<Image>,
            albumArts: MutableList<TrackMetadata.AlbumArt>
        ) {
            for (img in images) {
                val artSize = when (img.size) {
                    "small" -> TrackMetadata.AlbumArtSize.SMALL
                    "medium" -> TrackMetadata.AlbumArtSize.MEDIUM
                    "large" -> TrackMetadata.AlbumArtSize.LARGE
                    "extralarge" -> TrackMetadata.AlbumArtSize.EXTRA_LARGE
                    else -> TrackMetadata.AlbumArtSize.SMALL
                }
                albumArts.add(TrackMetadata.AlbumArt(artSize, img.text))
            }

            albumArts.sortWith { o1, o2 ->
                val s1 = o1.size ?: TrackMetadata.AlbumArtSize.SMALL
                val s2 = o2.size ?: TrackMetadata.AlbumArtSize.SMALL
                s2.compareTo(s1)
            }
        }
    }

    companion object {
        private const val API_GET_TRACK_METADATA =
            "https://ws.audioscrobbler.com/2.0/?method=track.getInfo&api_key=%s&artist=%s&track=%s&format=json"
    }
}
