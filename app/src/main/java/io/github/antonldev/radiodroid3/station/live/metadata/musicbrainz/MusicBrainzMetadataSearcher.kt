package io.github.antonldev.radiodroid3.station.live.metadata.musicbrainz

import com.google.gson.JsonParser
import io.github.antonldev.radiodroid3.BuildConfig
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
 * Fetches track metadata from MusicBrainz and album artwork from the Cover Art Archive.
 * No API key is required; requests include a descriptive User-Agent per MusicBrainz guidelines.
 */
class MusicBrainzMetadataSearcher(
    private val httpClient: OkHttpClient,
    private val mbBaseUrl: String = DEFAULT_MB_BASE_URL,
    private val caaBaseUrl: String = DEFAULT_CAA_BASE_URL
) {
    private val rateLimiter = RateLimiter(1, RATE_LIMIT_WINDOW_MS)

    fun fetchTrackMetadata(
        artist: String?,
        track: String,
        callback: TrackMetadataCallback
    ) {
        val trimmedArtist = artist?.trim().orEmpty()
        val trimmedTrack = track.trim()
        val url = when {
            trimmedTrack.isEmpty() -> {
                callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                null
            }
            !rateLimiter.allowed() -> {
                callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
                null
            }
            else -> {
                val query = buildLuceneQuery(trimmedArtist, trimmedTrack)
                mbBaseUrl.toHttpUrlOrNull()?.newBuilder()
                    ?.addPathSegment("recording")
                    ?.addQueryParameter("query", query)
                    ?.addQueryParameter("limit", SEARCH_LIMIT.toString())
                    ?.addQueryParameter("fmt", "json")
                    ?.build()
                    .also { built ->
                        if (built == null) {
                            callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                        }
                    }
            }
        }
        url?.let { validUrl ->
            val request = Request.Builder()
                .url(validUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val body = res.body.string()
                        val candidate = if (res.isSuccessful) parseRecordingCandidate(body) else null
                        if (candidate == null || candidate.releaseIds.isEmpty()) {
                            callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
                            return
                        }
                        fetchCoverArt(candidate, 0, callback)
                    }
                }
            })
        }
    }

    private fun fetchCoverArt(
        candidate: RecordingCandidate,
        index: Int,
        callback: TrackMetadataCallback
    ) {
        if (index >= candidate.releaseIds.size) {
            callback.onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
            return
        }
        val releaseId = candidate.releaseIds[index]
        val url = caaBaseUrl.toHttpUrlOrNull()?.newBuilder()
            ?.addPathSegment("release")
            ?.addPathSegment(releaseId)
            ?.build()

        if (url == null) {
            fetchCoverArt(candidate, index + 1, callback)
            return
        }

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                callback.onFailure(TrackMetadataCallback.FailureType.RECOVERABLE)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val arts = if (res.isSuccessful) parseCoverArtImages(res.body.string()) else emptyList()
                    if (arts.isNotEmpty()) {
                        val metadata = TrackMetadata().apply {
                            artist = candidate.artist
                            album = candidate.album
                            track = candidate.track
                            albumArts = arts
                        }
                        callback.onSuccess(metadata)
                    } else {
                        fetchCoverArt(candidate, index + 1, callback)
                    }
                }
            }
        })
    }

    data class RecordingCandidate(
        val artist: String?,
        val track: String?,
        val album: String?,
        val releaseIds: List<String>
    )

    companion object {
        const val DEFAULT_MB_BASE_URL = "https://musicbrainz.org/ws/2"
        const val DEFAULT_CAA_BASE_URL = "https://coverartarchive.org"
        private const val RATE_LIMIT_WINDOW_MS = 1_100L
        private const val SEARCH_LIMIT = 3
        private const val MAX_RELEASES_TO_TRY = 3
        private val USER_AGENT =
            "RadioDroid3/${BuildConfig.VERSION_NAME} (https://github.com/antonl-dev/RadioDroid3)"

        fun buildLuceneQuery(artist: String, track: String): String {
            val safeTrack = track.replace("\"", "\\\"")
            return if (artist.isNotEmpty()) {
                val safeArtist = artist.replace("\"", "\\\"")
                "recording:\"$safeTrack\" AND artist:\"$safeArtist\""
            } else {
                "recording:\"$safeTrack\""
            }
        }

        fun parseRecordingCandidate(json: String?): RecordingCandidate? {
            if (json.isNullOrBlank()) return null
            return try {
                val root = JsonParser.parseString(json).asJsonObject
                val recordings = root.getAsJsonArray("recordings")
                recordings
                    ?.map { it.asJsonObject }
                    ?.firstNotNullOfOrNull { rec ->
                        val releases = rec.getAsJsonArray("releases")
                        val ids = releases?.mapNotNull { rel ->
                            rel.asJsonObject.get("id")?.asString?.takeIf { it.isNotBlank() }
                        }?.take(MAX_RELEASES_TO_TRY).orEmpty()
                        if (ids.isEmpty()) {
                            null
                        } else {
                            val title = rec.get("title")?.asString
                            val artistName = rec.getAsJsonArray("artist-credit")
                                ?.firstOrNull()
                                ?.asJsonObject
                                ?.get("name")
                                ?.asString
                            val albumTitle = releases?.firstOrNull()?.asJsonObject?.get("title")?.asString
                            RecordingCandidate(artistName, title, albumTitle, ids)
                        }
                    }
            } catch (_: Exception) {
                null
            }
        }

        fun parseCoverArtImages(json: String?): List<TrackMetadata.AlbumArt> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val root = JsonParser.parseString(json).asJsonObject
                val images = root.getAsJsonArray("images")
                val front = images?.firstOrNull { img ->
                    img.asJsonObject.get("front")?.asBoolean == true
                } ?: images?.firstOrNull()

                if (front == null) {
                    emptyList()
                } else {
                    val obj = front.asJsonObject
                    val thumbs = obj.getAsJsonObject("thumbnails")
                    val arts = ArrayList<TrackMetadata.AlbumArt>()
                    val full = obj.get("image")?.asString
                    val large = thumbs?.get("1200")?.asString ?: thumbs?.get("large")?.asString
                    val medium = thumbs?.get("500")?.asString
                    val small = thumbs?.get("250")?.asString ?: thumbs?.get("small")?.asString

                    large?.let { arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.EXTRA_LARGE, toHttps(it))) }
                    medium?.let { arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.LARGE, toHttps(it))) }
                    small?.let { arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.MEDIUM, toHttps(it))) }
                    if (arts.isEmpty() && !full.isNullOrBlank()) {
                        arts.add(TrackMetadata.AlbumArt(TrackMetadata.AlbumArtSize.EXTRA_LARGE, toHttps(full)))
                    }
                    arts
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun toHttps(url: String): String =
            if (url.startsWith("http://")) "https://${url.removePrefix("http://")}" else url
    }
}
