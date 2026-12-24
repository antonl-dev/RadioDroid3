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
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var genreMenuExpanded by remember { mutableStateOf(false) }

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
                Box {
                    FilterChip(
                        selected = filters.sortOrder != StationSortOrder.DEFAULT,
                        onClick = {
                            onBeforeChipClick()
                            sortMenuExpanded = true
                        },
                        label = {
                            Text(
                                if (filters.sortOrder == StationSortOrder.DEFAULT) {
                                    "Sort"
                                } else {
                                    "Sort: ${filters.sortOrder.label}"
                                }
                            )
                        }
                    )
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        StationSortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label) },
                                onClick = {
                                    onFiltersChange(filters.copy(sortOrder = order))
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            if (availableGenres.isNotEmpty()) {
                item(key = "genre") {
                    Box {
                        FilterChip(
                            selected = filters.selectedGenre != null,
                            onClick = {
                                onBeforeChipClick()
                                genreMenuExpanded = true
                            },
                            label = { Text(filters.selectedGenre ?: "Genre") }
                        )
                        DropdownMenu(
                            expanded = genreMenuExpanded,
                            onDismissRequest = { genreMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All genres") },
                                onClick = {
                                    onFiltersChange(filters.copy(selectedGenre = null))
                                    genreMenuExpanded = false
                                }
                            )
                            availableGenres.forEach { genre ->
                                DropdownMenuItem(
                                    text = { Text(genre) },
                                    onClick = {
                                        onFiltersChange(filters.copy(selectedGenre = genre))
                                        genreMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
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
