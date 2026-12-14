package io.github.antonldev.radiodroid3.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R

internal data class MusicSearchProvider(
    val id: String,
    val label: String,
    val packageName: String?
)

internal val MUSIC_SEARCH_PROVIDERS = listOf(
    MusicSearchProvider("ytmusic", "YouTube Music", "com.google.android.apps.youtube.music"),
    MusicSearchProvider("spotify", "Spotify", "com.spotify.music"),
    MusicSearchProvider("applemusic", "Apple Music", "com.apple.android.music"),
    MusicSearchProvider("soundcloud", "SoundCloud", "com.soundcloud.android"),
    MusicSearchProvider("web", "Web Search", null)
)

@Composable
internal fun MusicSearchPickerDialog(
    query: String,
    onDismiss: () -> Unit,
    onSelect: (MusicSearchProvider, Boolean) -> Unit
) {
    val context = LocalContext.current
    var setAsDefault by remember { mutableStateOf(false) }

    val sortedProviders = remember(context) {
        val pm = context.packageManager
        val withIcons = MUSIC_SEARCH_PROVIDERS.map { provider ->
            val appIcon = provider.packageName?.let { pkg ->
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
                } else {
                    null
                }
            }
            provider to appIcon
        }
        val installedOnly = withIcons.filter { (p, icon) -> icon != null || p.id == "web" }
        installedOnly.sortedByDescending { it.second != null }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search track with…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = query,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                sortedProviders.forEach { (provider, appIcon) ->
                    val installed = appIcon != null
                    Surface(
                        onClick = { onSelect(provider, setAsDefault) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (appIcon != null) {
                                    AndroidView(
                                        modifier = Modifier.size(26.dp),
                                        factory = { ctx ->
                                            ImageView(ctx).apply {
                                                scaleType = ImageView.ScaleType.FIT_CENTER
                                            }
                                        },
                                        update = { iv -> iv.setImageDrawable(appIcon) }
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(
                                            if (provider.id == "web") {
                                                R.drawable.ic_search_24dp
                                            } else {
                                                R.drawable.ic_play_in_radiodroid_24dp
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(
                                    text = provider.label,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            if (installed) {
                                Text(
                                    text = "Installed",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clickable { setAsDefault = !setAsDefault }
                ) {
                    Checkbox(
                        checked = setAsDefault,
                        onCheckedChange = { setAsDefault = it }
                    )
                    Text(
                        text = "Always use as default",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

internal fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Track Info", text))
    Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
}

internal fun resolveDefaultMusicProvider(
    context: Context,
    providerId: String?
): Pair<MusicSearchProvider, android.graphics.drawable.Drawable?> {
    val pm = context.packageManager
    fun iconFor(provider: MusicSearchProvider): android.graphics.drawable.Drawable? =
        provider.packageName?.let { pkg ->
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
            } else {
                null
            }
        }

    if (!providerId.isNullOrEmpty() && providerId != "ask") {
        val chosen = MUSIC_SEARCH_PROVIDERS.firstOrNull { it.id == providerId }
        if (chosen != null) {
            if (chosen.packageName == null) return chosen to null
            val icon = iconFor(chosen)
            if (icon != null) return chosen to icon
        }
    }

    for (provider in MUSIC_SEARCH_PROVIDERS) {
        if (provider.packageName != null) {
            val icon = iconFor(provider)
            if (icon != null) return provider to icon
        }
    }

    val web = MUSIC_SEARCH_PROVIDERS.last()
    return web to null
}

internal fun openMusicSearch(
    context: Context,
    queryText: String,
    providerOverride: String? = null
) {
    val provider = providerOverride ?: PreferenceManager
        .getDefaultSharedPreferences(context)
        .getString("music_search_provider", "ytmusic")
    val encoded = Uri.encode(queryText)
    val url = when (provider) {
        "spotify" -> "https://open.spotify.com/search/$encoded"
        "applemusic" -> "https://music.apple.com/search?term=$encoded"
        "soundcloud" -> "https://soundcloud.com/search?q=$encoded"
        "web" -> "https://www.google.com/search?q=$encoded"
        else -> "https://music.youtube.com/search?q=$encoded"
    }
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
