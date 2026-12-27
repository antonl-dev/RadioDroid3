package io.github.antonldev.radiodroid3.station.live.metadata.deezer

import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadata
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataCallback
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.itunes.ItunesMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.musicbrainz.MusicBrainzMetadataSearcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class DeezerMetadataSearcherTest {

    @Test
    fun parseResponse_extractsDeezerCoverSizes() {
        val json = """
            {
              "data": [
                {
                  "title": "Around the World",
                  "artist": {"name": "Daft Punk"},
                  "album": {
                    "title": "Homework",
                    "cover_xl": "https://cdn.deezer.com/1000.jpg",
                    "cover_big": "https://cdn.deezer.com/500.jpg",
                    "cover_medium": "https://cdn.deezer.com/250.jpg"
                  }
                }
              ]
            }
        """.trimIndent()
        val metadata = DeezerMetadataSearcher.parseResponse(json)
        assertNotNull(metadata)
        assertEquals("Daft Punk", metadata?.artist)
        assertEquals("Homework", metadata?.album)
        assertEquals("Around the World", metadata?.track)
        assertEquals("https://cdn.deezer.com/1000.jpg", metadata?.albumArts?.firstOrNull()?.url)
        assertEquals(TrackMetadata.AlbumArtSize.EXTRA_LARGE, metadata?.albumArts?.firstOrNull()?.size)
    }

    @Test
    fun trackMetadataSearcher_usesDeezerBeforeItunesFallback() {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val (code, body) = when {
                    url.contains("mb.test") -> 200 to """{"recordings":[]}"""
                    url.contains("deezer.test") -> 200 to """
                        {"data":[{"title":"Believe","artist":{"name":"Cher"},"album":{"title":"Believe","cover_xl":"https://cdn.deezer.com/xl.jpg"}}]}
                    """.trimIndent()
                    else -> 404 to "{}"
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val searcher = TrackMetadataSearcher(
            httpClient = client,
            lfmMetadataSearcher = LfmMetadataSearcher(client),
            musicBrainzMetadataSearcher = MusicBrainzMetadataSearcher(
                client,
                "https://mb.test/ws/2",
                "https://caa.test"
            ),
            deezerMetadataSearcher = DeezerMetadataSearcher(client, "https://deezer.test/search"),
            itunesMetadataSearcher = ItunesMetadataSearcher(client, "https://itunes.test/search")
        )

        val latch = CountDownLatch(1)
        var result: TrackMetadata? = null
        searcher.fetchTrackMetadata("", "Cher", "Believe", object : TrackMetadataCallback {
            override fun onFailure(failureType: TrackMetadataCallback.FailureType) {
                latch.countDown()
            }

            override fun onSuccess(trackMetadata: TrackMetadata) {
                result = trackMetadata
                latch.countDown()
            }
        })

        assertTrue(latch.await(2, TimeUnit.SECONDS))
        assertNotNull(result)
        assertEquals("https://cdn.deezer.com/xl.jpg", result?.albumArts?.firstOrNull()?.url)
    }
}
