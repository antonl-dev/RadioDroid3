package io.github.antonldev.radiodroid3.ui.player

import android.content.Context
import android.widget.ImageView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun AddCustomMusicAppDialog(
    onDismiss: () -> Unit,
    onSave: (MusicSearchProvider) -> Unit
) {
    val context = LocalContext.current
    var packageName by remember { mutableStateOf("") }
    var appLabel by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(MUSIC_SEARCH_TEMPLATE_PRESETS.first()) }
    var showAppPicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add custom music app") },
        text = {
            AddCustomMusicAppContent(
                packageName = packageName,
                appLabel = appLabel,
                selectedPreset = selectedPreset,
                onPickAppClick = { showAppPicker = true },
                onPackageChange = { input ->
                    packageName = input
                    if (appLabel.isBlank()) {
                        resolveAppLabel(context, input.trim())?.let { appLabel = it }
                    }
                },
                onLabelChange = { appLabel = it },
                onPresetSelect = { selectedPreset = it }
            )
        },
        confirmButton = {
            TextButton(
                enabled = packageName.trim().isNotEmpty(),
                onClick = {
                    val pkg = packageName.trim()
                    val resolvedLabel = appLabel.trim().ifEmpty {
                        resolveAppLabel(context, pkg) ?: pkg
                    }
                    onSave(
                        MusicSearchProvider(
                            id = "custom_$pkg",
                            label = resolvedLabel,
                            packageName = pkg,
                            searchTemplate = selectedPreset.template,
                            isCustom = true
                        )
                    )
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )

    if (showAppPicker) {
        InstalledAppPickerDialog(
            onDismiss = { showAppPicker = false },
            onSelect = { app ->
                packageName = app.packageName
                appLabel = app.label
                showAppPicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomMusicAppContent(
    packageName: String,
    appLabel: String,
    selectedPreset: MusicSearchTemplatePreset,
    onPickAppClick: () -> Unit,
    onPackageChange: (String) -> Unit,
    onLabelChange: (String) -> Unit,
    onPresetSelect: (MusicSearchTemplatePreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onPickAppClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Pick from installed apps")
        }
        OutlinedTextField(
            value = packageName,
            onValueChange = onPackageChange,
            label = { Text("Package name") },
            placeholder = { Text("com.tencent.qqmusic") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = appLabel,
            onValueChange = onLabelChange,
            label = { Text("Display name") },
            placeholder = { Text("YouTube Music ReVanced") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = "Search link format",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MUSIC_SEARCH_TEMPLATE_PRESETS.forEach { preset ->
                FilterChip(
                    selected = selectedPreset.id == preset.id,
                    onClick = { onPresetSelect(preset) },
                    label = { Text(preset.label) }
                )
            }
        }
    }
}

@Composable
private fun InstalledAppPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (LaunchableAppInfo) -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf("") }
    val allApps = remember(context) { loadLaunchableApps(context) }
    val filteredApps = remember(allApps, filter) {
        val query = filter.trim().lowercase()
        if (query.isEmpty()) {
            allApps
        } else {
            allApps.filter {
                it.label.lowercase().contains(query) || it.packageName.lowercase().contains(query)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("Filter by name or package") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.heightIn(max = 300.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        InstalledAppPickerRow(app = app, onClick = { onSelect(app) })
                    }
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

@Composable
private fun InstalledAppPickerRow(
    app: LaunchableAppInfo,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            AndroidView(
                modifier = Modifier.size(28.dp),
                factory = { ctx ->
                    ImageView(ctx).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
                },
                update = { iv -> iv.setImageDrawable(app.icon) }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun resolveAppLabel(context: Context, packageName: String): String? {
    if (packageName.isBlank()) return null
    val pm = context.packageManager
    return runCatching {
        val appInfo = pm.getApplicationInfo(packageName, 0)
        pm.getApplicationLabel(appInfo).toString()
    }.getOrNull()
}
