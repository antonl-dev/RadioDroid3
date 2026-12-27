package io.github.antonldev.radiodroid3.station.live.metadata.musicbrainz

import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadata
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataCallback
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

class MusicBrainzMetadataSearcherTest {

    @Test
    fun buildLuceneQuery_includesArtistAndTrack() {
        assertEquals(
            "recording:\"Believe\" AND artist:\"Cher\"",
            MusicBrainzMetadataSearcher.buildLuceneQuery("Cher", "Believe")
        )
    }

    @Test
    fun parseRecordingCandidate_extractsReleaseIdsAndMetadata() {
        val json = """
            {
              "recordings": [
                {
                  "title": "Believe",
                  "artist-credit": [{"name": "Cher"}],
                  "releases": [
                    {"id": "rel-1", "title": "Believe"},
                    {"id": "rel-2", "title": "Greatest Hits"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val candidate = MusicBrainzMetadataSearcher.parseRecordingCandidate(json)
        assertNotNull(candidate)
        assertEquals("Cher", candidate?.artist)
        assertEquals("Believe", candidate?.track)
        assertEquals("Believe", candidate?.album)
        assertEquals(listOf("rel-1", "rel-2"), candidate?.releaseIds)
    }

    @Test
    fun parseCoverArtImages_prefersFrontAndUpgradesHttpToHttps() {
        val json = """
            {
              "images": [
                {
                  "front": true,
                  "image": "http://coverartarchive.org/release/1/front.jpg",
                  "thumbnails": {
                    "250": "http://coverartarchive.org/release/1/250.jpg",
                    "500": "http://coverartarchive.org/release/1/500.jpg",
                    "1200": "http://coverartarchive.org/release/1/1200.jpg"
                  }
                }
              ]
            }
        """.trimIndent()
        val arts = MusicBrainzMetadataSearcher.parseCoverArtImages(json)
        assertEquals(3, arts.size)
        assertEquals("https://coverartarchive.org/release/1/1200.jpg", arts[0].url)
        assertEquals(TrackMetadata.AlbumArtSize.EXTRA_LARGE, arts[0].size)
    }

    @Test
    fun fetchTrackMetadata_sendsUserAgentAndFallsBackToSecondRelease() {
        var sawUserAgent = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.header("User-Agent")?.startsWith("RadioDroid3/") == true) {
                    sawUserAgent = true
                }
                val url = req.url.toString()
                val (code, body) = when {
                    url.contains("recording") -> 200 to """
                        {
                          "recordings": [{
                            "title": "Believe",
                            "artist-credit": [{"name": "Cher"}],
                            "releases": [{"id": "missing-art", "title": "A"}, {"id": "has-art", "title": "B"}]
                          }]
                        }
                    """.trimIndent()
                    url.endsWith("/release/missing-art") -> 404 to "{}"
                    url.endsWith("/release/has-art") -> 200 to """
                        {"images":[{"front":true,"thumbnails":{"500":"https://coverartarchive.org/500.jpg"}}]}
                    """.trimIndent()
                    else -> 404 to "{}"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val searcher = MusicBrainzMetadataSearcher(client, "https://mb.test/ws/2", "https://caa.test")
        val latch = CountDownLatch(1)
        var result: TrackMetadata? = null

        searcher.fetchTrackMetadata("Cher", "Believe", object : TrackMetadataCallback {
            override fun onFailure(failureType: TrackMetadataCallback.FailureType) {
                latch.countDown()
            }

            override fun onSuccess(trackMetadata: TrackMetadata) {
                result = trackMetadata
                latch.countDown()
            }
        })

        assertTrue(latch.await(2, TimeUnit.SECONDS))
        assertTrue(sawUserAgent)
        assertNotNull(result)
        assertEquals("https://coverartarchive.org/500.jpg", result?.albumArts?.firstOrNull()?.url)
    }
}
