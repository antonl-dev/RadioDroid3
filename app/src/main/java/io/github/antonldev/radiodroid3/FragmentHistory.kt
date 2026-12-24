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
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Observer
import io.github.antonldev.radiodroid3.interfaces.IAdapterRefreshable
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.ui.components.SwipeableStationRowCard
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
    private val historyObserver = Observer { _, _ -> RefreshListGui() }

    override fun onStart() {
        super.onStart()
        if (::historyManager.isInitialized) {
            historyManager.addObserver(historyObserver)
            RefreshListGui()
        }
    }

    override fun onStop() {
        if (::historyManager.isInitialized) {
            historyManager.deleteObserver(historyObserver)
        }
        super.onStop()
    }

    internal fun onStationClick(theStation: DataRadioStation) {
        val act = activity ?: return
        val radioDroidApp = act.application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, act.supportFragmentManager)
        RefreshListGui()
    }

    override fun RefreshListGui() {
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

        RefreshListGui()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    HistoryScreen(
                        stations = state.stations,
                        isRefreshing = state.isRefreshing,
                        onRefresh = { RefreshDownloadList() },
                        onStationClick = { onStationClick(it) },
                        onRemoveStation = { station ->
                            val removedIdx = historyManager.remove(station.StationUuid)
                            RefreshListGui()
                            removedIdx
                        },
                        onRestoreStation = { station, index ->
                            historyManager.restore(station, index)
                            RefreshListGui()
                        }
                    )
                }
            }
        }
    }

    internal fun RefreshDownloadList() {
        refreshJob?.cancel()

        val act = activity ?: return
        uiState.update { it.copy(isRefreshing = true) }
        val radioDroidApp = act.application as RadioDroidApp
        val httpClient = radioDroidApp.httpClient
        val listUuids = historyManager.getList().map { it.StationUuid }

        Log.d(TAG, "Search for items: ${listUuids.size}")

        refreshJob = lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Utils.getStationsByUuid(httpClient, act, listUuids)
            }

            DownloadFinished()
            context?.let { ctx ->
                LocalBroadcastManager.getInstance(ctx)
                    .sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))
            }
            if (result != null) {
                Log.d(TAG, "Found items: ${result.size}")
                SyncList(result)
                RefreshListGui()
            } else {
                try {
                    Toast.makeText(
                        context,
                        resources.getText(R.string.error_list_update),
                        Toast.LENGTH_SHORT
                    ).show()
                } catch (e: Exception) {
                    Log.e("ERR", e.toString())
                }
            }
        }
    }

    private fun SyncList(listNew: List<DataRadioStation>) {
        val toRemove = ArrayList<String>()
        for (stationCurrent in historyManager.getList()) {
            val found = listNew.any { it.StationUuid == stationCurrent.StationUuid }
            if (!found) {
                Log.d(TAG, "Remove station: ${stationCurrent.StationUuid} - ${stationCurrent.Name}")
                toRemove.add(stationCurrent.StationUuid)
                stationCurrent.DeletedOnServer = true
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

    protected fun DownloadFinished() {
        uiState.update { it.copy(isRefreshing = false) }
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        super.onDestroyView()
    }

    fun getRecyclerView(): RecyclerView? = null

    companion object {
        private const val TAG = "FragmentHistory"
    }
}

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
                if (stations.size > 5 || filterQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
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
                                IconButton(onClick = { filterQuery = "" }) {
                                    Text("×", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    )
                }

                val ctx = LocalContext.current
                val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
                val historyState = when {
                    stations.isEmpty() -> 0
                    filteredStations.isEmpty() -> 1
                    else -> 2
                }
                PullToRefreshBox(
                    isRefreshing = isRefreshing && stations.isNotEmpty(),
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Crossfade(
                        targetState = historyState,
                        animationSpec = tween(durationMillis = if (isLowMemory) 1 else 200),
                        label = "historyContentFade"
                    ) { state ->
                        when (state) {
                            0 -> Column(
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
                            1 -> io.github.antonldev.radiodroid3.ui.components.EmptyStateView(
                                iconRes = R.drawable.ic_search_24dp,
                                title = "No stations found",
                                subtitle = "Try another name, tag:, country:, or lang: filter"
                            )
                            else -> LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(
                                    items = filteredStations,
                                    key = { index, item -> item.StationUuid.ifBlank { "custom_$index" } }
                                ) { _, station ->
                                    SwipeableStationRowCard(
                                        station = station,
                                        modifier = if (isLowMemory) Modifier else Modifier.animateItem(),
                                        onClick = {
                                            onStationClick(station)
                                            scope.launch { listState.animateScrollToItem(0) }
                                        },
                                        onDismiss = {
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
                }
            }
        }
    }
}
