package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.JsonParser
import io.github.antonldev.radiodroid3.R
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
    const val PREF_AUTO_CHECK_UPDATES = "auto_check_for_updates"
    const val PREF_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val DIALOG_PADDING_H_DP = 24f
    private const val DIALOG_PADDING_V_DP = 12f
    private const val DIALOG_TEXT_SP = 14f
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/antonl-dev/RadioDroid3/releases/latest"

    fun shouldAutoCheck(autoCheckEnabled: Boolean, lastCheckMs: Long, nowMs: Long): Boolean =
        autoCheckEnabled && (lastCheckMs <= 0L || nowMs - lastCheckMs >= AUTO_CHECK_INTERVAL_MS)

    fun showUpdateDialog(
        context: Context,
        release: ReleaseInfo,
        showDontShowAgain: Boolean,
        onDontShowAgain: (() -> Unit)? = null
    ) {
        val rawMessage = if (release.notes.isNotEmpty()) {
            "New version ${release.tagName} is available.\n\n${release.notes}"
        } else {
            "New version ${release.tagName} is available."
        }
        val horizontalPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            DIALOG_PADDING_H_DP,
            context.resources.displayMetrics
        ).toInt()
        val topPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            DIALOG_PADDING_V_DP,
            context.resources.displayMetrics
        ).toInt()
        val messageView = TextView(context).apply {
            text = SimpleMarkdown.toSpanned(rawMessage)
            movementMethod = LinkMovementMethod.getInstance()
            setTextSize(TypedValue.COMPLEX_UNIT_SP, DIALOG_TEXT_SP)
            setPadding(horizontalPx, topPx, horizontalPx, topPx)
        }
        val scrollView = ScrollView(context).apply {
            addView(messageView)
        }
        val builder = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.update_available_title)
            .setView(scrollView)
            .setPositiveButton(R.string.update_open_release) { _, _ ->
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
            }
            .setNegativeButton(R.string.action_cancel, null)
        if (showDontShowAgain) {
            builder.setNeutralButton(R.string.update_dont_show_again) { _, _ ->
                onDontShowAgain?.invoke()
            }
        }
        builder.show()
    }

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
