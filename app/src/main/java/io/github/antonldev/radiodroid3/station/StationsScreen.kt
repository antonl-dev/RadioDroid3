package io.github.antonldev.radiodroid3.station

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.antonldev.radiodroid3.ui.components.CollapsibleHeader
import io.github.antonldev.radiodroid3.ui.components.rememberScrollHeaderVisibility
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.components.EmptyStateView
import io.github.antonldev.radiodroid3.ui.components.StationRowCard
import io.github.antonldev.radiodroid3.ui.components.StationRowSkeletonList
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import kotlinx.coroutines.delay

private enum class StationsContentState {
    ERROR,
    NO_MATCH_FILTERS,
    LOADING_SKELETON,
    EMPTY_SEARCH,
    EMPTY,
    LIST
}

private enum class StationSortOrder(val label: String) {
    DEFAULT("Default"),
    VOTES("Most Votes"),
    CLICKS("Most Played"),
    BITRATE("Bitrate ↓")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationsScreen(
    stations: List<DataRadioStation>,
    isRefreshing: Boolean,
    hasError: Boolean,
    highBitratePrompt: FragmentStations.HighBitratePrompt?,
    searchEnabled: Boolean,
    searchQuery: String,
    hasSearched: Boolean,
    focusSearchRequest: Int,
    onFocusSearchHandled: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onDismissHighBitrate: () -> Unit,
    onConfirmHighBitrate: (FragmentStations.HighBitratePrompt, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onGroupClick: (StationGroup, Int) -> Unit,
    onStationClick: (DataRadioStation, Int) -> Unit
) {
    var minBitrate128 by remember { mutableStateOf(false) }
    var musicOnly by remember { mutableStateOf(false) }
    var hideExclusively by remember { mutableStateOf(false) }
    var selectedCodec by remember { mutableStateOf<String?>(null) }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var sortOrder by remember { mutableStateOf(StationSortOrder.DEFAULT) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var genreMenuExpanded by remember { mutableStateOf(false) }
    val codecs = remember { listOf("MP3", "AAC", "FLAC", "OGG") }

    val availableGenres = remember(stations) {
        StationFilterHelpers.extractTopGenres(stations)
    }

    val filteredStations = remember(
        stations,
        minBitrate128,
        musicOnly,
        hideExclusively,
        selectedCodec,
        selectedGenre,
        sortOrder
    ) {
        val filtered = stations.filter { station ->
            val matchesBitrate = !minBitrate128 || station.Bitrate >= 128
            val matchesCodec = selectedCodec == null ||
                station.Codec.contains(selectedCodec!!, ignoreCase = true)
            val matchesMusic = !musicOnly || !StationFilterHelpers.isTalkStation(station.TagsAll)
            val matchesExclusively = !hideExclusively ||
                !StationFilterHelpers.isArtistOnlyStation(station.Name)
            val matchesGenre = selectedGenre == null ||
                station.TagsAll.split(',').any { it.trim().contains(selectedGenre!!, ignoreCase = true) }
            matchesBitrate && matchesCodec && matchesMusic && matchesExclusively && matchesGenre
        }
        when (sortOrder) {
            StationSortOrder.DEFAULT -> filtered
            StationSortOrder.VOTES -> filtered.sortedByDescending { it.Votes }
            StationSortOrder.CLICKS -> filtered.sortedByDescending { it.ClickCount }
            StationSortOrder.BITRATE -> filtered.sortedByDescending { it.Bitrate }
        }
    }

    val displayGroups = remember(filteredStations) {
        StationAggregator.groupStations(filteredStations)
    }

    val hasActiveFilters = minBitrate128 || musicOnly || hideExclusively ||
        selectedCodec != null || selectedGenre != null || sortOrder != StationSortOrder.DEFAULT

    val listState = rememberLazyListState()
    val filterBarVisible = rememberScrollHeaderVisibility(listState)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissSearchFocus = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    if (highBitratePrompt != null) {
        var dontAskAgain by remember(highBitratePrompt) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = onDismissHighBitrate,
            title = { Text("High bitrate on mobile / Data Saver") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Only ${highBitratePrompt.station.Bitrate} kbps stream is available (~${highBitratePrompt.mbPerHour} MB/hr). Play anyway?"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dontAskAgain = !dontAskAgain }
                    ) {
                        Checkbox(
                            checked = dontAskAgain,
                            onCheckedChange = { dontAskAgain = it }
                        )
                        Text(
                            text = "Don't ask again",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onConfirmHighBitrate(highBitratePrompt, dontAskAgain) }) {
                    Text("Play anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissHighBitrate) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (searchEnabled) {
                val focusRequester = remember { FocusRequester() }
                var searchEditNonce by remember { mutableIntStateOf(0) }
                LaunchedEffect(focusSearchRequest) {
                    if (focusSearchRequest > 0) {
                        focusRequester.requestFocus()
                        keyboardController?.show()
                        onFocusSearchHandled()
                    }
                }
                LaunchedEffect(searchEditNonce) {
                    if (searchEditNonce == 0) return@LaunchedEffect
                    if (searchQuery.isNotEmpty()) {
                        delay(250)
                    }
                    onSearchSubmit(searchQuery)
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchEditNonce++
                        onSearchQueryChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.action_search)) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search_24dp),
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        val ctx = LocalContext.current
                        val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
                        AnimatedVisibility(
                            visible = searchQuery.isNotEmpty(),
                            enter = fadeIn(tween(if (isLowMemory) 1 else 150)) + scaleIn(tween(if (isLowMemory) 1 else 150), initialScale = 0.8f),
                            exit = fadeOut(tween(if (isLowMemory) 1 else 150)) + scaleOut(tween(if (isLowMemory) 1 else 150), targetScale = 0.8f)
                        ) {
                            IconButton(onClick = {
                                searchEditNonce++
                                onSearchQueryChange("")
                            }) {
                                Text("×", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                )
            }
            CollapsibleHeader(
                visible = (stations.isNotEmpty() || hasActiveFilters) && filterBarVisible
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "surprise_me") {
                        AssistChip(
                            onClick = {
                                dismissSearchFocus()
                                val pool = displayGroups.filter { it.primary.Working && !it.primary.SslError }
                                if (pool.isNotEmpty()) {
                                    val idx = pool.indices.random()
                                    onGroupClick(pool[idx], idx)
                                }
                            },
                            enabled = displayGroups.isNotEmpty(),
                            label = { Text("Surprise me") }
                        )
                    }
                    item(key = "sort") {
                        Box {
                            FilterChip(
                                selected = sortOrder != StationSortOrder.DEFAULT,
                                onClick = {
                                    dismissSearchFocus()
                                    sortMenuExpanded = true
                                },
                                label = {
                                    Text(
                                        if (sortOrder == StationSortOrder.DEFAULT) "Sort" else "Sort: ${sortOrder.label}"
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
                                            sortOrder = order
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
                                    selected = selectedGenre != null,
                                    onClick = {
                                        dismissSearchFocus()
                                        genreMenuExpanded = true
                                    },
                                    label = { Text(selectedGenre ?: "Genre") }
                                )
                                DropdownMenu(
                                    expanded = genreMenuExpanded,
                                    onDismissRequest = { genreMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All genres") },
                                        onClick = {
                                            selectedGenre = null
                                            genreMenuExpanded = false
                                        }
                                    )
                                    availableGenres.forEach { genre ->
                                        DropdownMenuItem(
                                            text = { Text(genre) },
                                            onClick = {
                                                selectedGenre = genre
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
                            selected = musicOnly,
                            onClick = {
                                dismissSearchFocus()
                                musicOnly = !musicOnly
                            },
                            label = { Text("Music only") }
                        )
                    }
                    item(key = "hide_exclusively") {
                        FilterChip(
                            selected = hideExclusively,
                            onClick = {
                                dismissSearchFocus()
                                hideExclusively = !hideExclusively
                            },
                            label = { Text("Hide artist-only") }
                        )
                    }
                    item(key = "bitrate_128") {
                        FilterChip(
                            selected = minBitrate128,
                            onClick = {
                                dismissSearchFocus()
                                minBitrate128 = !minBitrate128
                            },
                            label = { Text("128+ kbps") }
                        )
                    }
                    items(codecs, key = { it }) { codec ->
                        FilterChip(
                            selected = selectedCodec == codec,
                            onClick = {
                                dismissSearchFocus()
                                selectedCodec = if (selectedCodec == codec) null else codec
                            },
                            label = { Text(codec) }
                        )
                    }
                }
            }

            val ctx = LocalContext.current
            val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
            val contentState = when {
                hasError && stations.isEmpty() -> StationsContentState.ERROR
                filteredStations.isEmpty() && hasActiveFilters -> StationsContentState.NO_MATCH_FILTERS
                displayGroups.isEmpty() && isRefreshing -> StationsContentState.LOADING_SKELETON
                displayGroups.isEmpty() && searchEnabled && !hasSearched -> StationsContentState.EMPTY_SEARCH
                displayGroups.isEmpty() -> StationsContentState.EMPTY
                else -> StationsContentState.LIST
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing && displayGroups.isNotEmpty(),
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Crossfade(
                    targetState = contentState,
                    animationSpec = tween(durationMillis = if (isLowMemory) 1 else 220),
                    label = "stationsContentFade"
                ) { state ->
                    when (state) {
                        StationsContentState.ERROR -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.error_list_update),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(onClick = onRetry) {
                                    Text(text = stringResource(R.string.refresh))
                                }
                            }
                        }
                        StationsContentState.NO_MATCH_FILTERS -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "No stations match the selected filters",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(onClick = {
                                    minBitrate128 = false
                                    musicOnly = false
                                    hideExclusively = false
                                    selectedCodec = null
                                    selectedGenre = null
                                    sortOrder = StationSortOrder.DEFAULT
                                }) {
                                    Text("Clear filters")
                                }
                            }
                        }
                        StationsContentState.LOADING_SKELETON -> StationRowSkeletonList()
                        StationsContentState.EMPTY_SEARCH -> {
                            EmptyStateView(
                                iconRes = R.drawable.ic_search_24dp,
                                title = "Search 30,000+ stations",
                                subtitle = "Type a station name above or pick a Tag, Country, or Language"
                            )
                        }
                        StationsContentState.EMPTY -> {
                            EmptyStateView(
                                iconRes = R.drawable.ic_list_24dp,
                                title = "No stations found",
                                subtitle = "Pull down to refresh or try another category"
                            )
                        }
                        StationsContentState.LIST -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    items = displayGroups,
                                    key = { index, group -> "${group.primary.StationUuid}_$index" }
                                ) { index, group ->
                                    StationRowCard(
                                        station = group.primary,
                                        modifier = if (isLowMemory) Modifier else Modifier.animateItem(),
                                        onClick = { onGroupClick(group, index) },
                                        variants = group.variants,
                                        onSelectVariant = { variant -> onStationClick(variant, index) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
