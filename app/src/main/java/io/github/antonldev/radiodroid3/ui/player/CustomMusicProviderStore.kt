package io.github.antonldev.radiodroid3.ui.player

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject

internal const val PREF_CUSTOM_MUSIC_PROVIDERS = "custom_music_search_providers"

internal data class MusicSearchTemplatePreset(
    val id: String,
    val label: String,
    val template: String
)

internal val MUSIC_SEARCH_TEMPLATE_PRESETS = listOf(
    MusicSearchTemplatePreset("ytmusic", "YouTube Music", "https://music.youtube.com/search?q={query}"),
    MusicSearchTemplatePreset("spotify", "Spotify", "https://open.spotify.com/search/{query}"),
    MusicSearchTemplatePreset("applemusic", "Apple Music", "https://music.apple.com/search?term={query}"),
    MusicSearchTemplatePreset("soundcloud", "SoundCloud", "https://soundcloud.com/search?q={query}"),
    MusicSearchTemplatePreset("web", "Web Search", "https://www.google.com/search?q={query}")
)

internal data class LaunchableAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

internal fun loadCustomMusicProviders(context: Context): List<MusicSearchProvider> {
    val raw = PreferenceManager.getDefaultSharedPreferences(context)
        .getString(PREF_CUSTOM_MUSIC_PROVIDERS, null)
        .orEmpty()
    if (raw.isBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val label = obj.optString("label").trim()
                val pkg = obj.optString("packageName").trim()
                val template = obj.optString("searchTemplate").trim()
                if (id.isNotEmpty() && label.isNotEmpty() && pkg.isNotEmpty()) {
                    add(
                        MusicSearchProvider(
                            id = id,
                            label = label,
                            packageName = pkg,
                            searchTemplate = template.ifEmpty { null },
                            isCustom = true
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())
}

internal fun saveCustomMusicProvider(context: Context, provider: MusicSearchProvider) {
    val current = loadCustomMusicProviders(context)
        .filterNot { it.id == provider.id || it.packageName == provider.packageName }
    writeCustomMusicProviders(context, current + provider)
}

internal fun removeCustomMusicProvider(context: Context, providerId: String) {
    val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    val updated = loadCustomMusicProviders(context).filterNot { it.id == providerId }
    writeCustomMusicProviders(context, updated)
    if (prefs.getString("music_search_provider", null) == providerId) {
        prefs.edit().remove("music_search_provider").apply()
    }
}

private fun writeCustomMusicProviders(context: Context, providers: List<MusicSearchProvider>) {
    val array = JSONArray()
    providers.forEach { provider ->
        array.put(
            JSONObject().apply {
                put("id", provider.id)
                put("label", provider.label)
                put("packageName", provider.packageName.orEmpty())
                put("searchTemplate", provider.searchTemplate.orEmpty())
            }
        )
    }
    PreferenceManager.getDefaultSharedPreferences(context)
        .edit()
        .putString(PREF_CUSTOM_MUSIC_PROVIDERS, array.toString())
        .apply()
}

internal fun loadLaunchableApps(context: Context): List<LaunchableAppInfo> {
    val pm = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = pm.queryIntentActivities(launcherIntent, 0)
    val seen = HashSet<String>()
    return resolved.mapNotNull { info ->
        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
        if (pkg == context.packageName || !seen.add(pkg)) return@mapNotNull null
        val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
        val icon = runCatching { info.loadIcon(pm) }.getOrNull() ?: return@mapNotNull null
        LaunchableAppInfo(packageName = pkg, label = label, icon = icon)
    }.sortedBy { it.label.lowercase() }
}
