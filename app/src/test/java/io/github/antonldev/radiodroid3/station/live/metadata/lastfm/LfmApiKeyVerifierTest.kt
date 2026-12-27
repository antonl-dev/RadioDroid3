package io.github.antonldev.radiodroid3.station.live.metadata.lastfm

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class LfmApiKeyVerifierTest {

    @Test
    fun parseResponse_validTracksJson_returnsValid() {
        val json = """{"tracks":{"track":[{"name":"Believe"}]}}"""
        assertEquals(KeyCheckResult.Valid, LfmApiKeyVerifier.parseResponse(200, json))
    }

    @Test
    fun parseResponse_error10_returnsInvalidApiKey() {
        val json = """{"error":10,"message":"Invalid API key - You must be granted a valid key by last.fm"}"""
        val result = LfmApiKeyVerifier.parseResponse(403, json)
        assertEquals(KeyCheckResult.Invalid("Invalid API key"), result)
    }

    @Test
    fun parseResponse_error26_returnsSuspended() {
        val json = """{"error":26,"message":"Suspended API key"}"""
        val result = LfmApiKeyVerifier.parseResponse(403, json)
        assertEquals(KeyCheckResult.Invalid("API key suspended"), result)
    }

    @Test
    fun parseResponse_error29_returnsNetworkRateLimit() {
        val json = """{"error":29,"message":"Rate Limit Exceeded"}"""
        val result = LfmApiKeyVerifier.parseResponse(429, json)
        assertTrue(result is KeyCheckResult.NetworkError)
    }

    @Test
    fun parseResponse_emptyBody_returnsNetworkError() {
        val result = LfmApiKeyVerifier.parseResponse(503, "")
        assertTrue(result is KeyCheckResult.NetworkError)
    }

    @Test
    fun verifyAsync_networkFailure_returnsNetworkError() {
        val client = OkHttpClient.Builder()
            .addInterceptor { throw IOException("offline") }
            .build()
        val verifier = LfmApiKeyVerifier(client, "https://example.com/")
        val latch = CountDownLatch(1)
        var actual: KeyCheckResult? = null

        verifier.verifyAsync("abc123") {
            actual = it
            latch.countDown()
        }

        assertTrue(latch.await(2, TimeUnit.SECONDS))
        assertTrue(actual is KeyCheckResult.NetworkError)
    }

    @Test
    fun verifyAsync_validResponse_trimsKeyAndReturnsValid() {
        var requestedKey: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requestedKey = chain.request().url.queryParameter("api_key")
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("""{"tracks":{"track":[]}}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val verifier = LfmApiKeyVerifier(client, "https://example.com/")
        val latch = CountDownLatch(1)
        var actual: KeyCheckResult? = null

        verifier.verifyAsync("  my_key_123 \n") {
            actual = it
            latch.countDown()
        }

        assertTrue(latch.await(2, TimeUnit.SECONDS))
        assertEquals("my_key_123", requestedKey)
        assertEquals(KeyCheckResult.Valid, actual)
    }
}
