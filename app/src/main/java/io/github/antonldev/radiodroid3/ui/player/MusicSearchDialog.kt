package io.github.antonldev.radiodroid3.ui.player

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
    var refreshKey by remember { mutableStateOf(0) }
    var showAddCustomDialog by remember { mutableStateOf(false) }

    val sortedProviders = remember(context, refreshKey) {
        loadInstalledMusicProviders(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search track with…") },
        text = {
            MusicSearchPickerContent(
                query = query,
                sortedProviders = sortedProviders,
                setAsDefault = setAsDefault,
                onToggleDefault = { setAsDefault = it },
                onSelectProvider = { provider -> onSelect(provider, setAsDefault) },
                onRemoveCustom = { providerId ->
                    removeCustomMusicProvider(context, providerId)
                    refreshKey++
                },
                onAddCustomClick = { showAddCustomDialog = true }
            )
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )

    if (showAddCustomDialog) {
        AddCustomMusicAppDialog(
            onDismiss = { showAddCustomDialog = false },
            onSave = { customProvider ->
                saveCustomMusicProvider(context, customProvider)
                refreshKey++
                showAddCustomDialog = false
            }
        )
    }
}

@Composable
private fun MusicSearchPickerContent(
    query: String,
    sortedProviders: List<Pair<MusicSearchProvider, Drawable?>>,
    setAsDefault: Boolean,
    onToggleDefault: (Boolean) -> Unit,
    onSelectProvider: (MusicSearchProvider) -> Unit,
    onRemoveCustom: (String) -> Unit,
    onAddCustomClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = query,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .heightIn(max = 280.dp)
                .verticalScroll(rememberScrollState())
        ) {
            sortedProviders.forEach { (provider, appIcon) ->
                MusicSearchProviderRow(
                    provider = provider,
                    appIcon = appIcon,
                    onClick = { onSelectProvider(provider) },
                    onRemove = if (provider.isCustom) {
                        { onRemoveCustom(provider.id) }
                    } else {
                        null
                    }
                )
            }
        }
        OutlinedButton(
            onClick = onAddCustomClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add_24dp),
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .padding(end = 4.dp)
            )
            Text("Add custom app")
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clickable { onToggleDefault(!setAsDefault) }
        ) {
            Checkbox(
                checked = setAsDefault,
                onCheckedChange = onToggleDefault
            )
            Text(
                text = "Always use as default",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun loadInstalledMusicProviders(
    context: Context
): List<Pair<MusicSearchProvider, Drawable?>> {
    val pm = context.packageManager
    val allProviders = MUSIC_SEARCH_PROVIDERS + loadCustomMusicProviders(context)
    val withIcons = allProviders.map { provider ->
        val appIcon = provider.packageName?.let { pkg ->
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
            } else {
                null
            }
        }
        provider to appIcon
    }
    return withIcons
        .filter { (p, icon) -> icon != null || p.id == "web" || p.isCustom }
        .sortedByDescending { it.second != null }
}

@Composable
private fun MusicSearchProviderRow(
    provider: MusicSearchProvider,
    appIcon: Drawable?,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val installed = appIcon != null
    Surface(
        onClick = onClick,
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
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
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (installed) {
                    Text(
                        text = "Installed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (onRemove != null) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_black_24dp),
                            contentDescription = "Remove custom app",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Track Info", text))
    Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
}

internal fun resolveDefaultMusicProvider(
    context: Context,
    providerId: String?
): Pair<MusicSearchProvider, Drawable?> {
    val pm = context.packageManager
    val allProviders = MUSIC_SEARCH_PROVIDERS + loadCustomMusicProviders(context)
    fun iconFor(provider: MusicSearchProvider): Drawable? =
        provider.packageName?.let { pkg ->
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
            } else {
                null
            }
        }

    val chosenMatch = if (!providerId.isNullOrEmpty() && providerId != "ask") {
        val chosen = allProviders.firstOrNull { it.id == providerId }
        when {
            chosen == null -> null
            chosen.packageName == null -> chosen to null
            else -> iconFor(chosen)?.let { chosen to it }
        }
    } else {
        null
    }

    return chosenMatch
        ?: allProviders
            .filter { it.packageName != null }
            .firstNotNullOfOrNull { provider -> iconFor(provider)?.let { provider to it } }
        ?: (MUSIC_SEARCH_PROVIDERS.last() to null)
}

internal fun openMusicSearch(
    context: Context,
    queryText: String,
    providerOverride: String? = null
) {
    val providerId = providerOverride ?: PreferenceManager
        .getDefaultSharedPreferences(context)
        .getString("music_search_provider", "ytmusic")
    val allProviders = MUSIC_SEARCH_PROVIDERS + loadCustomMusicProviders(context)
    val provider = allProviders.firstOrNull { it.id == providerId }
    val encoded = Uri.encode(queryText)
    val url = provider?.searchTemplate?.replace("{query}", encoded) ?: when (providerId) {
        "spotify" -> "https://open.spotify.com/search/$encoded"
        "applemusic" -> "https://music.apple.com/search?term=$encoded"
        "soundcloud" -> "https://soundcloud.com/search?q=$encoded"
        "web" -> "https://www.google.com/search?q=$encoded"
        else -> "https://music.youtube.com/search?q=$encoded"
    }
    val targetPackage = provider?.packageName
    if (targetPackage != null) {
        val targetedIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(targetPackage)
        try {
            context.startActivity(targetedIntent)
            return
        } catch (_: ActivityNotFoundException) {
            val searchIntent = Intent(Intent.ACTION_SEARCH)
                .setPackage(targetPackage)
                .putExtra(SearchManager.QUERY, queryText)
            try {
                context.startActivity(searchIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // Fall back to generic browser/app handler below.
            }
        }
    }
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
