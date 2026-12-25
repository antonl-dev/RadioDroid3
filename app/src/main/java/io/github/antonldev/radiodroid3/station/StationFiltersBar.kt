package io.github.antonldev.radiodroid3.station

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.ui.components.CollapsibleHeader

internal enum class StationSortOrder(val label: String) {
    DEFAULT("Default"),
    VOTES("Most Votes"),
    CLICKS("Most Played"),
    BITRATE("Bitrate ↓")
}

internal data class StationFiltersState(
    val minBitrate128: Boolean = false,
    val musicOnly: Boolean = false,
    val hideExclusively: Boolean = false,
    val selectedCodec: String? = null,
    val selectedGenre: String? = null,
    val sortOrder: StationSortOrder = StationSortOrder.DEFAULT
) {
    val hasActiveFilters: Boolean
        get() = minBitrate128 || musicOnly || hideExclusively ||
            selectedCodec != null || selectedGenre != null || sortOrder != StationSortOrder.DEFAULT
}

private val SUPPORTED_CODECS = listOf("MP3", "AAC", "FLAC", "OGG")

@Composable
internal fun StationFiltersBar(
    visible: Boolean,
    filters: StationFiltersState,
    onFiltersChange: (StationFiltersState) -> Unit,
    availableGenres: List<String>,
    hasResults: Boolean,
    onSurpriseMe: () -> Unit,
    onBeforeChipClick: () -> Unit
) {
    CollapsibleHeader(visible = visible) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "surprise_me") {
                AssistChip(
                    onClick = {
                        onBeforeChipClick()
                        onSurpriseMe()
                    },
                    enabled = hasResults,
                    label = { Text("Surprise me") }
                )
            }
            item(key = "sort") {
                SortFilterChip(
                    selectedOrder = filters.sortOrder,
                    onBeforeClick = onBeforeChipClick,
                    onSelect = { order -> onFiltersChange(filters.copy(sortOrder = order)) }
                )
            }
            if (availableGenres.isNotEmpty()) {
                item(key = "genre") {
                    GenreFilterChip(
                        selectedGenre = filters.selectedGenre,
                        availableGenres = availableGenres,
                        onBeforeClick = onBeforeChipClick,
                        onSelect = { genre -> onFiltersChange(filters.copy(selectedGenre = genre)) }
                    )
                }
            }
            item(key = "music_only") {
                FilterChip(
                    selected = filters.musicOnly,
                    onClick = {
                        onBeforeChipClick()
                        onFiltersChange(filters.copy(musicOnly = !filters.musicOnly))
                    },
                    label = { Text("Music only") }
                )
            }
            item(key = "hide_exclusively") {
                FilterChip(
                    selected = filters.hideExclusively,
                    onClick = {
                        onBeforeChipClick()
                        onFiltersChange(filters.copy(hideExclusively = !filters.hideExclusively))
                    },
                    label = { Text("Hide artist-only") }
                )
            }
            item(key = "bitrate_128") {
                FilterChip(
                    selected = filters.minBitrate128,
                    onClick = {
                        onBeforeChipClick()
                        onFiltersChange(filters.copy(minBitrate128 = !filters.minBitrate128))
                    },
                    label = { Text("128+ kbps") }
                )
            }
            items(SUPPORTED_CODECS, key = { it }) { codec ->
                FilterChip(
                    selected = filters.selectedCodec == codec,
                    onClick = {
                        onBeforeChipClick()
                        onFiltersChange(
                            filters.copy(selectedCodec = if (filters.selectedCodec == codec) null else codec)
                        )
                    },
                    label = { Text(codec) }
                )
            }
        }
    }
}

@Composable
private fun SortFilterChip(
    selectedOrder: StationSortOrder,
    onBeforeClick: () -> Unit,
    onSelect: (StationSortOrder) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selectedOrder != StationSortOrder.DEFAULT,
            onClick = {
                onBeforeClick()
                expanded = true
            },
            label = {
                Text(
                    if (selectedOrder == StationSortOrder.DEFAULT) "Sort" else "Sort: ${selectedOrder.label}"
                )
            }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            StationSortOrder.entries.forEach { order ->
                DropdownMenuItem(
                    text = { Text(order.label) },
                    onClick = {
                        onSelect(order)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun GenreFilterChip(
    selectedGenre: String?,
    availableGenres: List<String>,
    onBeforeClick: () -> Unit,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selectedGenre != null,
            onClick = {
                onBeforeClick()
                expanded = true
            },
            label = { Text(selectedGenre ?: "Genre") }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("All genres") },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            availableGenres.forEach { genre ->
                DropdownMenuItem(
                    text = { Text(genre) },
                    onClick = {
                        onSelect(genre)
                        expanded = false
                    }
                )
            }
        }
    }
}
