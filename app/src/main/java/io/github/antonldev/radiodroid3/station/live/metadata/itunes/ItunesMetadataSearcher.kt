package io.github.antonldev.radiodroid3.station.live.metadata.itunes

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
 * Fallback track metadata and album artwork fetcher using the keyless iTunes Search API.
 */
class ItunesMetadataSearcher(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL
) {
    private val rateLimiter = RateLimiter(RATE_LIMIT_COUNT, RATE_LIMIT_WINDOW_MS)

    fun fetchTrackMetadata(
        artist: String?,
        track: String,
        callback: TrackMetadataCallback
    ) {
        val term = listOfNotNull(artist?.trim(), track.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")

        val url = when {
            term.isEmpty() -> {
                callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                null
            }
            !rateLimiter.allowed() -> {
                callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
                null
            }
            else -> baseUrl.toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("term", term)
                ?.addQueryParameter("media", "music")
                ?.addQueryParameter("entity", "song")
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
        const val DEFAULT_BASE_URL = "https://itunes.apple.com/search"
        private const val RATE_LIMIT_COUNT = 10
        private const val RATE_LIMIT_WINDOW_MS = 60_000L

        fun parseResponse(json: String?): TrackMetadata? {
            if (json.isNullOrBlank()) return null
            return try {
                val root = JsonParser.parseString(json).asJsonObject
                val first = root.getAsJsonArray("results")?.firstOrNull()?.asJsonObject
                val art100 = first?.get("artworkUrl100")?.asString?.takeIf { it.isNotBlank() }
                if (first == null || art100 == null) {
                    null
                } else {
                    val art600 = art100.replace("100x100bb", "600x600bb")
                    val art300 = art100.replace("100x100bb", "300x300bb")
                    TrackMetadata().apply {
                        artist = first.get("artistName")?.asString
                        album = first.get("collectionName")?.asString
                        track = first.get("trackName")?.asString
                        albumArts = listOf(
                            TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.EXTRA_LARGE, art600),
                            TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.LARGE, art300),
                            TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.MEDIUM, art100)
                        )
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
