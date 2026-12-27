package io.github.antonldev.radiodroid3.station.live.metadata.lastfm

import android.content.SharedPreferences
import com.google.gson.JsonParser
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

sealed class KeyCheckResult {
    data object Valid : KeyCheckResult()
    data class Invalid(val message: String) : KeyCheckResult()
    data class NetworkError(val message: String) : KeyCheckResult()
}

/**
 * Verifies a Last.fm API key against Last.fm's lightweight chart.getTopTracks endpoint.
 */
class LfmApiKeyVerifier(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    fun verifyAsync(apiKey: String, onResult: (KeyCheckResult) -> Unit): Call? {
        val trimmed = apiKey.trim()
        val url = if (trimmed.isEmpty()) {
            onResult(KeyCheckResult.Invalid("API key is empty"))
            null
        } else {
            baseUrl.toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("method", "chart.getTopTracks")
                ?.addQueryParameter("limit", "1")
                ?.addQueryParameter("api_key", trimmed)
                ?.addQueryParameter("format", "json")
                ?.build()
                .also { built ->
                    if (built == null) onResult(KeyCheckResult.Invalid("Invalid Last.fm endpoint"))
                }
        }
        return url?.let { validUrl ->
            val request = Request.Builder().url(validUrl).get().build()
            httpClient.newCall(request).also { call ->
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (!call.isCanceled()) {
                            onResult(KeyCheckResult.NetworkError("Network error — could not verify"))
                        }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { res ->
                            onResult(parseResponse(res.code, res.body.string()))
                        }
                    }
                })
            }
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val HTTP_OK_MIN = 200
        private const val HTTP_OK_MAX = 299
        private const val ERROR_INVALID_KEY = 10
        private const val ERROR_SUSPENDED_KEY = 26
        private const val ERROR_RATE_LIMIT = 29

        fun parseResponse(code: Int, body: String?): KeyCheckResult {
            if (body.isNullOrBlank()) {
                return KeyCheckResult.NetworkError("Empty response (HTTP $code)")
            }
            return try {
                val obj = JsonParser.parseString(body).asJsonObject
                if (obj.has("error")) {
                    val errorCode = obj.get("error").asInt
                    val apiMessage = obj.get("message")?.asString.orEmpty()
                    when (errorCode) {
                        ERROR_INVALID_KEY -> KeyCheckResult.Invalid("Invalid API key")
                        ERROR_SUSPENDED_KEY -> KeyCheckResult.Invalid("API key suspended")
                        ERROR_RATE_LIMIT -> KeyCheckResult.NetworkError("Rate limit exceeded, try again")
                        else -> KeyCheckResult.Invalid(
                            apiMessage.ifBlank { "Last.fm error $errorCode" }
                        )
                    }
                } else if (code in HTTP_OK_MIN..HTTP_OK_MAX && obj.has("tracks")) {
                    KeyCheckResult.Valid
                } else {
                    KeyCheckResult.Invalid("Unexpected response (HTTP $code)")
                }
            } catch (_: Exception) {
                KeyCheckResult.NetworkError("Invalid response (HTTP $code)")
            }
        }
    }
}

object LfmKeyStatusCache {
    private const val PREF_CHECKED_KEY = "last_fm_api_key_checked_value"
    private const val PREF_CHECKED_STATUS = "last_fm_api_key_checked_status"
    private const val PREFIX_VALID = "valid"
    private const val PREFIX_INVALID = "invalid:"
    private const val PREFIX_NETWORK = "network:"

    fun save(prefs: SharedPreferences, apiKey: String, result: KeyCheckResult) {
        val encoded = when (result) {
            KeyCheckResult.Valid -> PREFIX_VALID
            is KeyCheckResult.Invalid -> "$PREFIX_INVALID${result.message}"
            is KeyCheckResult.NetworkError -> "$PREFIX_NETWORK${result.message}"
        }
        prefs.edit()
            .putString(PREF_CHECKED_KEY, apiKey.trim())
            .putString(PREF_CHECKED_STATUS, encoded)
            .apply()
    }

    fun load(prefs: SharedPreferences, apiKey: String): KeyCheckResult? {
        val trimmed = apiKey.trim()
        val cachedKey = prefs.getString(PREF_CHECKED_KEY, null)
        val status = prefs.getString(PREF_CHECKED_STATUS, null)
        return if (trimmed.isEmpty() || cachedKey != trimmed || status == null) {
            null
        } else {
            when {
                status == PREFIX_VALID -> KeyCheckResult.Valid
                status.startsWith(PREFIX_INVALID) -> KeyCheckResult.Invalid(status.removePrefix(PREFIX_INVALID))
                status.startsWith(PREFIX_NETWORK) -> KeyCheckResult.NetworkError(status.removePrefix(PREFIX_NETWORK))
                else -> null
            }
        }
    }

    fun clear(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_CHECKED_KEY)
            .remove(PREF_CHECKED_STATUS)
            .apply()
    }
}
