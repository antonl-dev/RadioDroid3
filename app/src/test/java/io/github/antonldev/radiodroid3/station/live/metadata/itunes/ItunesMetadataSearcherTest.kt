package io.github.antonldev.radiodroid3.station.live.metadata.itunes

import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadata
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataCallback
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataSearcher
import io.github.antonldev.radiodroid3.station.live.metadata.deezer.DeezerMetadataSearcher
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

class ItunesMetadataSearcherTest {

    @Test
    fun parseResponse_scalesArtworkUrls() {
        val json = """
            {
              "results": [
                {
                  "artistName": "Daft Punk",
                  "collectionName": "Discovery",
                  "trackName": "One More Time",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/thumb/100x100bb.jpg"
                }
              ]
            }
        """.trimIndent()
        val metadata = ItunesMetadataSearcher.parseResponse(json)
        assertNotNull(metadata)
        assertEquals("Daft Punk", metadata?.artist)
        assertEquals("Discovery", metadata?.album)
        assertEquals("One More Time", metadata?.track)
        assertEquals(
            "https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg",
            metadata?.albumArts?.firstOrNull()?.url
        )
    }

    @Test
    fun trackMetadataSearcher_fallsBackToItunesWhenNoKeyAndMusicBrainzEmpty() {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val (code, body) = when {
                    url.contains("mb.test") -> 200 to """{"recordings":[]}"""
                    url.contains("itunes.test") -> 200 to """
                        {"results":[{"artistName":"Cher","trackName":"Believe","artworkUrl100":"https://img.test/100x100bb.jpg"}]}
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
        assertEquals("https://img.test/600x600bb.jpg", result?.albumArts?.firstOrNull()?.url)
    }
}
