package io.github.antonldev.radiodroid3

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.interfaces.IAdapterRefreshable
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.ui.components.CollapsibleHeader
import io.github.antonldev.radiodroid3.ui.components.LocalStationRowListConfig
import io.github.antonldev.radiodroid3.ui.components.SwipeableStationRowCard
import io.github.antonldev.radiodroid3.ui.components.rememberStationRowListConfig
import io.github.antonldev.radiodroid3.ui.components.TvAwarePullToRefreshBox
import io.github.antonldev.radiodroid3.ui.components.rememberTvSearchFieldState
import io.github.antonldev.radiodroid3.ui.components.dismissFocusOnTapOutside
import io.github.antonldev.radiodroid3.ui.components.rememberLandscapeSearchBarVisible
import io.github.antonldev.radiodroid3.ui.components.rememberScrollHeaderVisibility
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.DevicePerformance

class FragmentHistory : Fragment(), IAdapterRefreshable {
    private data class HistoryUiState(
        val stations: List<DataRadioStation> = emptyList(),
        val isRefreshing: Boolean = false
    )

    private val uiState = MutableStateFlow(HistoryUiState())
    private var refreshJob: Job? = null
    private lateinit var historyManager: HistoryManager

    internal fun onStationClick(theStation: DataRadioStation) {
        val act = activity ?: return
        val radioDroidApp = act.application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, act.supportFragmentManager)
        refreshListGui()
    }

    override fun refreshListGui() {
        if (!::historyManager.isInitialized) return
        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")
        val stations = historyManager.getList().toList()
        if (BuildConfig.DEBUG) Log.d(TAG, "stations count:${stations.size}")
        uiState.update { it.copy(stations = stations) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val act = requireActivity()
        val radioDroidApp = act.application as RadioDroidApp
        historyManager = radioDroidApp.historyManager

        refreshListGui()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    val stations by historyManager.stationsFlow.collectAsStateWithLifecycle()
                    HistoryScreen(
                        stations = stations,
                        isRefreshing = state.isRefreshing,
                        onRefresh = { refreshDownloadList() },
                        onStationClick = { onStationClick(it) },
                        onRemoveStation = { station ->
                            val removedIdx = historyManager.remove(station.stationUuid)
                            refreshListGui()
                            removedIdx
                        },
                        onRestoreStation = { station, index ->
                            historyManager.restore(station, index)
                            refreshListGui()
                        }
                    )
                }
            }
        }
    }

    private fun refreshDownloadList() {
        refreshJob?.cancel()

        val act = activity ?: return
        uiState.update { it.copy(isRefreshing = true) }
        val radioDroidApp = act.application as RadioDroidApp
        val httpClient = radioDroidApp.httpClient
        val listUuids = historyManager.getList().map { it.stationUuid }

        Log.d(TAG, "Search for items: ${listUuids.size}")

        refreshJob = lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Utils.getStationsByUuid(httpClient, act, listUuids)
            }

            downloadFinished()
            if (result != null) {
                Log.d(TAG, "Found items: ${result.size}")
                syncList(result)
                refreshListGui()
            } else {
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        ctx.getText(R.string.error_list_update),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun syncList(listNew: List<DataRadioStation>) {
        val toRemove = ArrayList<String>()
        for (stationCurrent in historyManager.getList()) {
            val found = listNew.any { it.stationUuid == stationCurrent.stationUuid }
            if (!found) {
                Log.d(TAG, "Remove station: ${stationCurrent.stationUuid} - ${stationCurrent.name}")
                toRemove.add(stationCurrent.stationUuid)
                stationCurrent.deletedOnServer = true
            }
        }
        historyManager.replaceList(listNew)

        if (toRemove.isNotEmpty()) {
            Toast.makeText(
                context,
                resources.getString(
                    R.string.notify_sync_list_deleted_entries,
                    toRemove.size,
                    historyManager.size()
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun downloadFinished() {
        uiState.update { it.copy(isRefreshing = false) }
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        super.onDestroyView()
    }

    companion object {
        private const val TAG = "FragmentHistory"
    }
}

private const val SEARCH_FILTER_MIN_STATIONS = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScreen(
    stations: List<DataRadioStation>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveStation: (DataRadioStation) -> Int,
    onRestoreStation: (DataRadioStation, Int) -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val removedMessage = stringResource(R.string.notify_station_removed_from_list)
    val undoLabel = stringResource(R.string.action_station_removed_from_list_undo)
    var filterQuery by remember { mutableStateOf("") }
    val scrollHeaderVisible = rememberScrollHeaderVisibility(listState)
    val searchBarVisible = rememberLandscapeSearchBarVisible(scrollVisible = scrollHeaderVisible)
    val filteredStations = remember(stations, filterQuery) {
        io.github.antonldev.radiodroid3.station.StationFilterHelpers.filterLocalStations(stations, filterQuery)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (stations.size > SEARCH_FILTER_MIN_STATIONS || filterQuery.isNotEmpty()) {
                    CollapsibleHeader(visible = searchBarVisible) {
                        HistoryFilterField(
                            filterQuery = filterQuery,
                            onFilterQueryChange = { filterQuery = it }
                        )
                    }
                }

                val ctx = LocalContext.current
                val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
                val fadeEnabled = remember(ctx) { DevicePerformance.isFadeEnabled(ctx) }
                val historyState = when {
                    stations.isEmpty() -> 0
                    filteredStations.isEmpty() -> 1
                    else -> 2
                }
                HistoryContentArea(
                    historyState = historyState,
                    isRefreshing = isRefreshing && stations.isNotEmpty(),
                    fadeEnabled = fadeEnabled,
                    isLowMemory = isLowMemory,
                    listState = listState,
                    filteredStations = filteredStations,
                    modifier = Modifier.weight(1f).fillMaxWidth().dismissFocusOnTapOutside(),
                    onRefresh = onRefresh,
                    onStationClick = { station ->
                        onStationClick(station)
                        scope.launch { listState.animateScrollToItem(0) }
                    },
                    onRemoveWithUndo = { station ->
                        val removedIdx = onRemoveStation(station)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = removedMessage,
                                actionLabel = undoLabel,
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                onRestoreStation(station, removedIdx)
                            }
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryContentArea(
    historyState: Int,
    isRefreshing: Boolean,
    fadeEnabled: Boolean,
    isLowMemory: Boolean,
    listState: androidx.compose.foundation.lazy.LazyListState,
    filteredStations: List<DataRadioStation>,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveWithUndo: (DataRadioStation) -> Unit
) {
    TvAwarePullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
    ) {
        Crossfade(
            targetState = historyState,
            animationSpec = tween(durationMillis = if (fadeEnabled) 200 else 1),
            label = "historyContentFade"
        ) { state ->
            when (state) {
                0 -> HistoryEmptyMessage()
                1 -> io.github.antonldev.radiodroid3.ui.components.EmptyStateView(
                    iconRes = R.drawable.ic_search_24dp,
                    title = "No stations found",
                    subtitle = "Try another name, tag:, country:, or lang: filter"
                )
                else -> HistoryStationList(
                    listState = listState,
                    filteredStations = filteredStations,
                    isLowMemory = isLowMemory,
                    onStationClick = onStationClick,
                    onRemoveWithUndo = onRemoveWithUndo
                )
            }
        }
    }
}

@Composable
private fun HistoryFilterField(
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit
) {
    val tvSearch = rememberTvSearchFieldState()
    OutlinedTextField(
        value = filterQuery,
        onValueChange = onFilterQueryChange,
        readOnly = tvSearch.readOnly,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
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
            if (filterQuery.isNotEmpty()) {
                IconButton(onClick = { onFilterQueryChange("") }) {
                    Text("×", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    )
}

@Composable
private fun HistoryEmptyMessage() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.nav_item_history),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun HistoryStationList(
    listState: androidx.compose.foundation.lazy.LazyListState,
    filteredStations: List<DataRadioStation>,
    isLowMemory: Boolean,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveWithUndo: (DataRadioStation) -> Unit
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
                items = filteredStations,
                key = { index, item -> item.stationUuid.ifBlank { "custom_$index" } }
            ) { _, station ->
                SwipeableStationRowCard(
                    station = station,
                    modifier = if (isLowMemory) Modifier else Modifier.animateItem(),
                    onClick = { onStationClick(station) },
                    onDismiss = { onRemoveWithUndo(station) }
                )
            }
        }
    }
}
