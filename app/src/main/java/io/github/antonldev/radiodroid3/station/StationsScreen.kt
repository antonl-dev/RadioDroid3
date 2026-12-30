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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.antonldev.radiodroid3.ui.components.CollapsibleHeader
import io.github.antonldev.radiodroid3.ui.components.TvAwarePullToRefreshBox
import io.github.antonldev.radiodroid3.ui.components.dismissFocusOnTapOutside
import io.github.antonldev.radiodroid3.ui.components.rememberLandscapeSearchBarVisible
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
import io.github.antonldev.radiodroid3.ui.components.LocalStationRowListConfig
import io.github.antonldev.radiodroid3.ui.components.StationRowCard
import io.github.antonldev.radiodroid3.ui.components.rememberStationRowListConfig
import io.github.antonldev.radiodroid3.ui.components.rememberTvSearchFieldState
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
    var filters by remember { mutableStateOf(StationFiltersState()) }

    val availableGenres = remember(stations) {
        StationFilterHelpers.extractTopGenres(stations)
    }

    val filteredStations = remember(stations, filters) {
        filterAndSortStations(stations, filters)
    }

    val displayGroups = remember(filteredStations) {
        StationAggregator.groupStations(filteredStations)
    }

    val hasActiveFilters = filters.hasActiveFilters

    val listState = rememberLazyListState()
    val filterBarVisible = rememberScrollHeaderVisibility(listState)
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissSearchFocus: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    if (highBitratePrompt != null) {
        HighBitrateConfirmDialog(
            highBitratePrompt = highBitratePrompt,
            onDismiss = onDismissHighBitrate,
            onConfirm = onConfirmHighBitrate
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        val ctx = LocalContext.current
        val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
        val fadeEnabled = remember(ctx) { DevicePerformance.isFadeEnabled(ctx) }
        val contentState = resolveStationsContentState(
            StationsContentQuery(
                hasError = hasError,
                stationsEmpty = stations.isEmpty(),
                filteredEmpty = filteredStations.isEmpty(),
                hasActiveFilters = hasActiveFilters,
                groupsEmpty = displayGroups.isEmpty(),
                isRefreshing = isRefreshing,
                searchEnabled = searchEnabled,
                hasSearched = hasSearched
            )
        )
        StationsScreenBody(
            searchEnabled = searchEnabled,
            searchQuery = searchQuery,
            focusSearchRequest = focusSearchRequest,
            filtersVisible = (stations.isNotEmpty() || hasActiveFilters) && filterBarVisible,
            filters = filters,
            availableGenres = availableGenres,
            displayGroups = displayGroups,
            contentState = contentState,
            isRefreshing = isRefreshing && displayGroups.isNotEmpty(),
            fadeEnabled = fadeEnabled,
            isLowMemory = isLowMemory,
            listState = listState,
            onFocusSearchHandled = onFocusSearchHandled,
            onSearchQueryChange = onSearchQueryChange,
            onSearchSubmit = onSearchSubmit,
            onFiltersChange = { filters = it },
            onBeforeChipClick = dismissSearchFocus,
            onRefresh = onRefresh,
            onRetry = onRetry,
            onGroupClick = onGroupClick,
            onStationClick = onStationClick
        )
    }
}

@Composable
private fun StationsScreenBody(
    searchEnabled: Boolean,
    searchQuery: String,
    focusSearchRequest: Int,
    filtersVisible: Boolean,
    filters: StationFiltersState,
    availableGenres: List<String>,
    displayGroups: List<StationGroup>,
    contentState: StationsContentState,
    isRefreshing: Boolean,
    fadeEnabled: Boolean,
    isLowMemory: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onFocusSearchHandled: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onFiltersChange: (StationFiltersState) -> Unit,
    onBeforeChipClick: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onGroupClick: (StationGroup, Int) -> Unit,
    onStationClick: (DataRadioStation, Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        val scrollHeaderVisible = rememberScrollHeaderVisibility(listState)
        val searchBarVisible = rememberLandscapeSearchBarVisible(
            scrollVisible = scrollHeaderVisible,
            extraPin = focusSearchRequest > 0
        )
        if (searchEnabled) {
            CollapsibleHeader(visible = searchBarVisible) {
                StationsSearchBar(
                    searchQuery = searchQuery,
                    focusSearchRequest = focusSearchRequest,
                    onFocusSearchHandled = onFocusSearchHandled,
                    onSearchQueryChange = onSearchQueryChange,
                    onSearchSubmit = onSearchSubmit
                )
            }
        }
        StationFiltersBar(
            visible = filtersVisible,
            filters = filters,
            onFiltersChange = onFiltersChange,
            availableGenres = availableGenres,
            hasResults = displayGroups.isNotEmpty(),
            onSurpriseMe = {
                val pool = displayGroups.filter { it.primary.working && !it.primary.sslError }
                if (pool.isNotEmpty()) {
                    val idx = pool.indices.random()
                    onGroupClick(pool[idx], idx)
                }
            },
            onBeforeChipClick = onBeforeChipClick
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth().dismissFocusOnTapOutside()) {
            StationsContentArea(
                contentState = contentState,
                isRefreshing = isRefreshing,
                fadeEnabled = fadeEnabled,
                isLowMemory = isLowMemory,
                listState = listState,
                displayGroups = displayGroups,
                modifier = Modifier.fillMaxSize(),
                onRefresh = onRefresh,
                onRetry = onRetry,
                onClearFilters = { onFiltersChange(StationFiltersState()) },
                onGroupClick = onGroupClick,
                onStationClick = onStationClick
            )
        }
    }
}

@Composable
private fun HighBitrateConfirmDialog(
    highBitratePrompt: FragmentStations.HighBitratePrompt,
    onDismiss: () -> Unit,
    onConfirm: (FragmentStations.HighBitratePrompt, Boolean) -> Unit
) {
    var dontAskAgain by remember(highBitratePrompt) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("High bitrate on mobile / Data Saver") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Only ${highBitratePrompt.station.bitrate} kbps stream is available " +
                        "(~${highBitratePrompt.mbPerHour} MB/hr). Play anyway?"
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
            Button(onClick = { onConfirm(highBitratePrompt, dontAskAgain) }) {
                Text("Play anyway")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

@Composable
private fun StationsSearchBar(
    searchQuery: String,
    focusSearchRequest: Int,
    onFocusSearchHandled: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var searchEditNonce by remember { mutableIntStateOf(0) }
    val tvSearch = rememberTvSearchFieldState()
    LaunchedEffect(focusSearchRequest) {
        if (focusSearchRequest > 0) {
            tvSearch.activate()
            focusRequester.requestFocus()
            keyboardController?.show()
            onFocusSearchHandled()
        }
    }
    LaunchedEffect(searchEditNonce) {
        if (searchEditNonce == 0) return@LaunchedEffect
        if (searchQuery.isNotEmpty()) {
            delay(SEARCH_DEBOUNCE_MS)
        }
        onSearchSubmit(searchQuery)
    }
    OutlinedTextField(
        value = searchQuery,
        onValueChange = {
            searchEditNonce++
            onSearchQueryChange(it)
        },
        readOnly = tvSearch.readOnly,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .focusRequester(focusRequester)
            .then(tvSearch.modifier),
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
            val fadeEnabled = remember(ctx) { DevicePerformance.isFadeEnabled(ctx) }
            val fadeMs = if (fadeEnabled) 150 else 1
            AnimatedVisibility(
                visible = searchQuery.isNotEmpty(),
                enter = fadeIn(tween(fadeMs)) + scaleIn(tween(fadeMs), initialScale = 0.8f),
                exit = fadeOut(tween(fadeMs)) + scaleOut(tween(fadeMs), targetScale = 0.8f)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationsContentArea(
    contentState: StationsContentState,
    isRefreshing: Boolean,
    fadeEnabled: Boolean,
    isLowMemory: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    displayGroups: List<StationGroup>,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onClearFilters: () -> Unit,
    onGroupClick: (StationGroup, Int) -> Unit,
    onStationClick: (DataRadioStation, Int) -> Unit
) {
    TvAwarePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
    ) {
        Crossfade(
            targetState = contentState,
            animationSpec = tween(durationMillis = if (fadeEnabled) 220 else 1),
            label = "stationsContentFade"
        ) { state ->
            when (state) {
                StationsContentState.ERROR -> StationsActionMessage(
                    message = stringResource(R.string.error_list_update),
                    buttonLabel = stringResource(R.string.refresh),
                    isOutlined = false,
                    onClick = onRetry
                )
                StationsContentState.NO_MATCH_FILTERS -> StationsActionMessage(
                    message = "No stations match the selected filters",
                    buttonLabel = "Clear filters",
                    isOutlined = true,
                    onClick = onClearFilters
                )
                StationsContentState.LOADING_SKELETON -> StationRowSkeletonList()
                StationsContentState.EMPTY_SEARCH -> EmptyStateView(
                    iconRes = R.drawable.ic_search_24dp,
                    title = "Search 30,000+ stations",
                    subtitle = "Type a station name above or pick a Tag, Country, or Language"
                )
                StationsContentState.EMPTY -> EmptyStateView(
                    iconRes = R.drawable.ic_list_24dp,
                    title = "No stations found",
                    subtitle = "Pull down to refresh or try another category"
                )
                StationsContentState.LIST -> StationsLazyList(
                    listState = listState,
                    displayGroups = displayGroups,
                    isLowMemory = isLowMemory,
                    onGroupClick = onGroupClick,
                    onStationClick = onStationClick
                )
            }
        }
    }
}

@Composable
private fun StationsActionMessage(
    message: String,
    buttonLabel: String,
    isOutlined: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (isOutlined) {
            OutlinedButton(onClick = onClick) { Text(buttonLabel) }
        } else {
            Button(onClick = onClick) { Text(buttonLabel) }
        }
    }
}

@Composable
private fun StationsLazyList(
    listState: androidx.compose.foundation.lazy.LazyListState,
    displayGroups: List<StationGroup>,
    isLowMemory: Boolean,
    onGroupClick: (StationGroup, Int) -> Unit,
    onStationClick: (DataRadioStation, Int) -> Unit
) {
    val rowListConfig = rememberStationRowListConfig()
    CompositionLocalProvider(LocalStationRowListConfig provides rowListConfig) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = displayGroups,
                key = { index, group -> "${group.primary.stationUuid}_$index" }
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

private const val SEARCH_DEBOUNCE_MS = 250L
private const val MIN_HIGH_BITRATE_KBPS = 128

private fun filterAndSortStations(
    stations: List<DataRadioStation>,
    filters: StationFiltersState
): List<DataRadioStation> {
    val selectedCodec = filters.selectedCodec
    val selectedGenre = filters.selectedGenre
    val filtered = stations.filter { station ->
        val matchesBitrate = !filters.minBitrate128 || station.bitrate >= MIN_HIGH_BITRATE_KBPS
        val matchesCodec = selectedCodec == null ||
            station.codec.contains(selectedCodec, ignoreCase = true)
        val matchesMusic = !filters.musicOnly || !StationFilterHelpers.isTalkStation(station.tagsAll)
        val matchesExclusively = !filters.hideExclusively ||
            !StationFilterHelpers.isArtistOnlyStation(station.name)
        val matchesGenre = selectedGenre == null ||
            station.tagsAll.split(',').any { it.trim().contains(selectedGenre, ignoreCase = true) }
        matchesBitrate && matchesCodec && matchesMusic && matchesExclusively && matchesGenre
    }
    return when (filters.sortOrder) {
        StationSortOrder.DEFAULT -> filtered
        StationSortOrder.VOTES -> filtered.sortedByDescending { it.votes }
        StationSortOrder.CLICKS -> filtered.sortedByDescending { it.clickCount }
        StationSortOrder.BITRATE -> filtered.sortedByDescending { it.bitrate }
    }
}

private data class StationsContentQuery(
    val hasError: Boolean,
    val stationsEmpty: Boolean,
    val filteredEmpty: Boolean,
    val hasActiveFilters: Boolean,
    val groupsEmpty: Boolean,
    val isRefreshing: Boolean,
    val searchEnabled: Boolean,
    val hasSearched: Boolean
)

private fun resolveStationsContentState(query: StationsContentQuery): StationsContentState = when {
    query.hasError && query.stationsEmpty -> StationsContentState.ERROR
    query.filteredEmpty && query.hasActiveFilters -> StationsContentState.NO_MATCH_FILTERS
    query.groupsEmpty && query.isRefreshing -> StationsContentState.LOADING_SKELETON
    query.groupsEmpty && query.searchEnabled && !query.hasSearched -> StationsContentState.EMPTY_SEARCH
    query.groupsEmpty -> StationsContentState.EMPTY
    else -> StationsContentState.LIST
}
