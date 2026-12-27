package io.github.antonldev.radiodroid3.station.live.metadata.deezer

import com.google.gson.JsonParser
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadata
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataCallback
import io.github.antonldev.radiodroid3.utils.RateLimiter
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Fallback track metadata and album artwork fetcher using the keyless Deezer Search API.
 */
class DeezerMetadataSearcher(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val rateLimiter = RateLimiter(RATE_LIMIT_COUNT, RATE_LIMIT_WINDOW_MS)

    fun fetchTrackMetadata(
        artist: String?,
        track: String,
        callback: TrackMetadataCallback
    ) {
        val query = buildQuery(artist?.trim().orEmpty(), track.trim())
        val url = when {
            query.isEmpty() -> {
                callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                null
            }
            !rateLimiter.allowed() -> {
                callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
                null
            }
            else -> baseUrl.toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("q", query)
                ?.addQueryParameter("limit", "1")
                ?.build()
                .also { built ->
                    if (built == null) {
                        callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                    }
                }
        }

        url?.let { validUrl ->
            val request = Request.Builder().url(validUrl).get().build()
            httpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val metadata = if (res.isSuccessful) parseResponse(res.body.string()) else null
                        if (metadata != null && !metadata.albumArts.isNullOrEmpty()) {
                            callback.onSuccess(metadata)
                        } else {
                            callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                        }
                    }
                }
            })
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.deezer.com/search"
        private const val RATE_LIMIT_COUNT = 10
        private const val RATE_LIMIT_WINDOW_MS = 60_000L

        fun buildQuery(artist: String, track: String): String =
            if (track.isEmpty()) {
                ""
            } else if (artist.isNotEmpty()) {
                "artist:\"${artist.replace("\"", "")}\" track:\"${track.replace("\"", "")}\""
            } else {
                "track:\"${track.replace("\"", "")}\""
            }

        fun parseResponse(json: String?): TrackMetadata? {
            if (json.isNullOrBlank()) return null
            return try {
                val root = JsonParser.parseString(json).asJsonObject
                val first = root.getAsJsonArray("data")?.firstOrNull()?.asJsonObject
                val albumObj = first?.getAsJsonObject("album")
                val arts = ArrayList<TrackMetadata.AlbumArt>()
                albumObj?.get("cover_xl")?.asString?.takeIf { it.isNotBlank() }?.let {
                    arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.EXTRA_LARGE, it))
                }
                albumObj?.get("cover_big")?.asString?.takeIf { it.isNotBlank() }?.let {
                    arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.LARGE, it))
                }
                albumObj?.get("cover_medium")?.asString?.takeIf { it.isNotBlank() }?.let {
                    arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.MEDIUM, it))
                }
                albumObj?.get("cover_small")?.asString?.takeIf { it.isNotBlank() }?.let {
                    arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.SMALL, it))
                }

                if (first == null || arts.isEmpty()) {
                    null
                } else {
                    TrackMetadata().apply {
                        artist = first.getAsJsonObject("artist")?.get("name")?.asString
                        album = albumObj?.get("title")?.asString
                        track = first.get("title")?.asString
                        albumArts = arts
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
