package io.github.antonldev.radiodroid3.ui.player

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.history.TrackHistoryEntry
import io.github.antonldev.radiodroid3.recording.DataRecording
import io.github.antonldev.radiodroid3.ui.components.EmptyStateView

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerHistoryTab(
    historyEntries: List<TrackHistoryEntry>,
    currentStationUuid: String?,
    onExportCsv: (List<TrackHistoryEntry>) -> String
) {
    val context = LocalContext.current
    var stationHistoryOnly by remember { mutableStateOf(false) }
    val displayedHistory = remember(historyEntries, stationHistoryOnly, currentStationUuid) {
        if (stationHistoryOnly && !currentStationUuid.isNullOrEmpty()) {
            historyEntries.filter { it.stationUuid == currentStationUuid }
        } else {
            historyEntries
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onExportCsv(displayedHistory).toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Track history exported", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Failed to export track history", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PlayerHistoryFilterRow(
            stationHistoryOnly = stationHistoryOnly,
            hasCurrentStation = !currentStationUuid.isNullOrEmpty(),
            hasHistory = displayedHistory.isNotEmpty(),
            onSelectAll = { stationHistoryOnly = false },
            onSelectStation = { stationHistoryOnly = true },
            onExportClick = { exportLauncher.launch("RadioDroid3_Track_History.csv") }
        )

        if (displayedHistory.isEmpty()) {
            EmptyStateView(
                iconRes = R.drawable.ic_restore_black_24dp,
                title = "No track history yet",
                subtitle = "Tracks played on live stations will appear here",
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = displayedHistory,
                    key = { index, item -> "${item.uid}_$index" }
                ) { _, entry ->
                    PlayerHistoryEntryCard(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun PlayerHistoryFilterRow(
    stationHistoryOnly: Boolean,
    hasCurrentStation: Boolean,
    hasHistory: Boolean,
    onSelectAll: () -> Unit,
    onSelectStation: () -> Unit,
    onExportClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = !stationHistoryOnly,
            onClick = onSelectAll,
            label = { Text("All") }
        )
        FilterChip(
            selected = stationHistoryOnly,
            onClick = onSelectStation,
            enabled = hasCurrentStation,
            label = { Text("This station") }
        )
        Spacer(modifier = Modifier.weight(1f))
        AssistChip(
            onClick = onExportClick,
            enabled = hasHistory,
            label = { Text("Export CSV") },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_save_black_24dp),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerHistoryEntryCard(entry: TrackHistoryEntry) {
    val context = LocalContext.current
    val primaryTrack = entry.track.ifBlank { entry.title }
    val trackText = listOf(entry.artist, primaryTrack)
        .filter { it.isNotBlank() }
        .joinToString(" - ")
    var menuExpanded by remember { mutableStateOf(false) }
    val timeLabel = remember(entry.uid, entry.startTime.time) {
        formatCompactTrackTimestamp(entry.startTime.time, System.currentTimeMillis())
    }

    Box {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        if (trackText.isNotBlank()) {
                            menuExpanded = true
                        }
                    }
                )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = primaryTrack,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (timeLabel.isNotEmpty()) {
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                if (!entry.artist.isNullOrEmpty()) {
                    Text(
                        text = entry.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            PlayerHistorySearchMenuItems(
                trackText = trackText,
                onDismiss = { menuExpanded = false }
            )
        }
    }
}

@Composable
private fun PlayerHistorySearchMenuItems(
    trackText: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    DropdownMenuItem(
        text = { Text("Copy track") },
        onClick = {
            onDismiss()
            copyToClipboard(context, trackText)
        }
    )
    HISTORY_SEARCH_TARGETS.forEach { (id, label) ->
        DropdownMenuItem(
            text = { Text(label) },
            onClick = {
                onDismiss()
                openMusicSearch(context, trackText, id)
            }
        )
    }
}

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 86_400_000L

internal fun formatCompactTrackTimestamp(startTimeMs: Long, nowMs: Long): String {
    if (startTimeMs <= 0L) return ""
    val elapsedMs = (nowMs - startTimeMs).coerceAtLeast(0L)
    return when {
        elapsedMs < MINUTE_MS -> "now"
        elapsedMs < HOUR_MS -> "${elapsedMs / MINUTE_MS}m"
        elapsedMs < DAY_MS -> "${elapsedMs / HOUR_MS}h"
        else -> "${elapsedMs / DAY_MS}d"
    }
}

private val HISTORY_SEARCH_TARGETS = listOf(
    "ytmusic" to "Open in YouTube Music",
    "spotify" to "Open in Spotify",
    "applemusic" to "Open in Apple Music",
    "soundcloud" to "Open in SoundCloud",
    "web" to "Web Search"
)

@Composable
internal fun PlayerRecordingsTab(
    recordings: List<DataRecording>,
    onOpenRecording: (DataRecording) -> Unit
) {
    if (recordings.isEmpty()) {
        EmptyStateView(
            iconRes = R.drawable.ic_start_recording,
            title = "No recordings yet",
            subtitle = "Tap Record while listening to save a stream"
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = recordings,
                key = { index, item -> "${item.name}_$index" }
            ) { _, rec ->
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRecording(rec) }
                ) {
                    Text(
                        text = rec.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }
    }
}
