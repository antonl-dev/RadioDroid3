package io.github.antonldev.radiodroid3.utils

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class ReleaseInfo(
    val tagName: String,
    val htmlUrl: String,
    val notes: String
)

object UpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/antonl-dev/RadioDroid3/releases/latest"

    suspend fun fetchLatestRelease(httpClient: OkHttpClient): ReleaseInfo? =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body.string()
                parseLatestRelease(body)
            }
        }

    fun parseLatestRelease(json: String): ReleaseInfo? {
        return try {
            val obj = JsonParser.parseString(json).asJsonObject
            val isDraft = obj.get("draft")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            val isPrerelease = obj.get("prerelease")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            val tagName = obj.get("tag_name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            val htmlUrl = obj.get("html_url")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            val notes = obj.get("body")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            ReleaseInfo(tagName = tagName, htmlUrl = htmlUrl, notes = notes).takeIf {
                !isDraft && !isPrerelease && tagName.isNotEmpty() && htmlUrl.isNotEmpty()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val latestParts = parseVersionParts(latestTag)
        val currentParts = parseVersionParts(currentVersion)
        if (latestParts.isEmpty() || currentParts.isEmpty()) return false

        val count = maxOf(latestParts.size, currentParts.size)
        val diffIndex = (0 until count).firstOrNull {
            latestParts.getOrElse(it) { 0 } != currentParts.getOrElse(it) { 0 }
        }
        return diffIndex != null &&
            latestParts.getOrElse(diffIndex) { 0 } > currentParts.getOrElse(diffIndex) { 0 }
    }

    private fun parseVersionParts(version: String): List<Int> {
        val core = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (core.isEmpty()) return emptyList()
        return core.split('.').mapNotNull { it.toIntOrNull() }
    }
}
