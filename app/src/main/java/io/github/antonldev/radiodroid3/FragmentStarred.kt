package io.github.antonldev.radiodroid3

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.interfaces.IAdapterRefreshable
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.ui.components.AddCustomStationDialog
import io.github.antonldev.radiodroid3.ui.components.CollapsibleHeader
import io.github.antonldev.radiodroid3.ui.components.dismissFocusOnTapOutside
import io.github.antonldev.radiodroid3.ui.components.rememberLandscapeSearchBarVisible
import io.github.antonldev.radiodroid3.ui.components.rememberScrollHeaderVisibility
import io.github.antonldev.radiodroid3.ui.components.CustomIconDialog
import io.github.antonldev.radiodroid3.ui.components.applyCustomStationIcon
import io.github.antonldev.radiodroid3.ui.components.EmptyStateView
import io.github.antonldev.radiodroid3.ui.components.StationArtworkBox
import io.github.antonldev.radiodroid3.ui.components.SwipeableStationRowCard
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.ImageLoader

class FragmentStarred : Fragment(), IAdapterRefreshable {
    private data class StarredUiState(
        val stations: List<DataRadioStation> = emptyList(),
        val isRefreshing: Boolean = false,
        val iconsOnly: Boolean = false
    )

    private val uiState = MutableStateFlow(StarredUiState())
    private var refreshJob: Job? = null
    private lateinit var favouriteManager: FavouriteManager

    internal fun onStationClick(theStation: DataRadioStation) {
        val act = activity ?: return
        val radioDroidApp = act.application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, act.supportFragmentManager)
    }

    override fun refreshListGui() {
        if (!::favouriteManager.isInitialized) return
        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")
        val stations = favouriteManager.getList().toList()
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
        favouriteManager = radioDroidApp.favouriteManager

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val iconsOnly = sharedPref.getBoolean("load_icons", false) &&
            sharedPref.getBoolean("icons_only_favorites_style", true)
        uiState.update { it.copy(iconsOnly = iconsOnly) }

        refreshListGui()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    val stations by favouriteManager.stationsFlow.collectAsStateWithLifecycle()
                    StarredScreen(
                        stations = stations,
                        iconsOnly = state.iconsOnly,
                        isRefreshing = state.isRefreshing,
                        onRefresh = { refreshDownloadList() },
                        onStationClick = { onStationClick(it) },
                        onRemoveFavourite = { station ->
                            StationActions.removeFromFavourites(requireContext(), view, station)
                        },
                        onAddCustomStation = { name, url, tags, iconUrl ->
                            val customStation = DataRadioStation.createCustom(name, url, tags, iconUrl)
                            StationActions.markAsFavourite(requireContext(), customStation)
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
        val listUuids = favouriteManager.getList()
            .filter { !it.isCustomStation() }
            .map { it.stationUuid }

        if (listUuids.isEmpty()) {
            downloadFinished()
            return
        }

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
        for (stationCurrent in favouriteManager.getList()) {
            if (stationCurrent.isCustomStation()) continue
            val found = listNew.any { it.stationUuid == stationCurrent.stationUuid }
            if (!found) {
                Log.d(TAG, "Remove station: ${stationCurrent.stationUuid} - ${stationCurrent.name}")
                toRemove.add(stationCurrent.stationUuid)
                stationCurrent.deletedOnServer = true
            }
        }
        favouriteManager.replaceList(listNew)

        if (toRemove.isNotEmpty()) {
            Toast.makeText(
                context,
                resources.getString(
                    R.string.notify_sync_list_deleted_entries,
                    toRemove.size,
                    favouriteManager.size()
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
        private const val TAG = "FragmentStarred"
    }
}

private const val SEARCH_FILTER_MIN_STATIONS = 5
private const val STARRED_STATE_GRID = 2
private const val STARRED_STATE_LIST = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarredScreen(
    stations: List<DataRadioStation>,
    iconsOnly: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onAddCustomStation: (name: String, streamUrl: String, tags: String, iconUrl: String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val listHeaderVisible = rememberScrollHeaderVisibility(listState)
    val gridHeaderVisible = rememberScrollHeaderVisibility(gridState)
    val scrollHeaderVisible = if (iconsOnly) gridHeaderVisible else listHeaderVisible
    val searchBarVisible = rememberLandscapeSearchBarVisible(scrollVisible = scrollHeaderVisible)
    val filteredStations = remember(stations, filterQuery) {
        io.github.antonldev.radiodroid3.station.StationFilterHelpers.filterLocalStations(stations, filterQuery)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (stations.size > SEARCH_FILTER_MIN_STATIONS || filterQuery.isNotEmpty()) {
                    CollapsibleHeader(visible = searchBarVisible) {
                        StarredFilterField(
                            filterQuery = filterQuery,
                            onFilterQueryChange = { filterQuery = it }
                        )
                    }
                }

                val ctx = LocalContext.current
                val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
                val fadeEnabled = remember(ctx) { DevicePerformance.isFadeEnabled(ctx) }
                val starredState = when {
                    stations.isEmpty() -> 0
                    filteredStations.isEmpty() -> 1
                    iconsOnly -> STARRED_STATE_GRID
                    else -> STARRED_STATE_LIST
                }
                StarredContentArea(
                    starredState = starredState,
                    isRefreshing = isRefreshing && stations.isNotEmpty(),
                    fadeEnabled = fadeEnabled,
                    isLowMemory = isLowMemory,
                    filteredStations = filteredStations,
                    listState = listState,
                    gridState = gridState,
                    modifier = Modifier.weight(1f).fillMaxWidth().dismissFocusOnTapOutside(),
                    onRefresh = onRefresh,
                    onStationClick = onStationClick,
                    onRemoveFavourite = onRemoveFavourite
                )
            }

            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add_24dp),
                    contentDescription = "Add custom station"
                )
            }
        }
    }

    if (showAddDialog) {
        AddCustomStationDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, url, tags, iconUrl ->
                onAddCustomStation(name, url, tags, iconUrl)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarredContentArea(
    starredState: Int,
    isRefreshing: Boolean,
    fadeEnabled: Boolean,
    isLowMemory: Boolean,
    filteredStations: List<DataRadioStation>,
    listState: LazyListState,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
    ) {
        Crossfade(
            targetState = starredState,
            animationSpec = tween(durationMillis = if (fadeEnabled) 200 else 1),
            label = "starredContentFade"
        ) { state ->
            when (state) {
                0 -> EmptyStateView(
                    iconRes = R.drawable.ic_star_border_24dp,
                    title = stringResource(R.string.nav_item_starred),
                    subtitle = "Tap the star on any station or + to add a custom stream"
                )
                1 -> EmptyStateView(
                    iconRes = R.drawable.ic_search_24dp,
                    title = "No stations found",
                    subtitle = "Try another name, tag:, country:, or lang: filter"
                )
                2 -> StarredIconsGrid(
                    filteredStations = filteredStations,
                    gridState = gridState,
                    isLowMemory = isLowMemory,
                    onStationClick = onStationClick,
                    onRemoveFavourite = onRemoveFavourite
                )
                else -> StarredStationList(
                    filteredStations = filteredStations,
                    listState = listState,
                    isLowMemory = isLowMemory,
                    onStationClick = onStationClick,
                    onRemoveFavourite = onRemoveFavourite
                )
            }
        }
    }
}

@Composable
private fun StarredFilterField(
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = filterQuery,
        onValueChange = onFilterQueryChange,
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
                IconButton(onClick = { onFilterQueryChange("") }) {
                    Text("×", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    )
}

@Composable
private fun StarredIconsGrid(
    filteredStations: List<DataRadioStation>,
    gridState: LazyGridState,
    isLowMemory: Boolean,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = filteredStations,
            key = { index, item -> item.stationUuid.ifBlank { "custom_$index" } }
        ) { _, station ->
            StarredIconTile(
                station = station,
                modifier = if (isLowMemory) Modifier else Modifier.animateItem(),
                onClick = { onStationClick(station) },
                onRemove = { onRemoveFavourite(station) }
            )
        }
    }
}

@Composable
private fun StarredStationList(
    filteredStations: List<DataRadioStation>,
    listState: LazyListState,
    isLowMemory: Boolean,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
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
                onDismiss = { onRemoveFavourite(station) },
                isFavourite = true
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarredIconTile(
    station: DataRadioStation,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as? RadioDroidApp
    val favouriteManager = remember(app) { app?.favouriteManager }
    val historyManager = remember(app) { app?.historyManager }
    var showMenu by remember { mutableStateOf(false) }
    var showCustomIconDialog by remember(station.stationUuid) { mutableStateOf(false) }

    Box(modifier = modifier) {
        StarredIconTileCard(
            station = station,
            onClick = onClick,
            onOpenMenu = { showMenu = true }
        )

        StarredIconTileMenu(
            expanded = showMenu,
            canChangeIcon = favouriteManager != null,
            onDismiss = { showMenu = false },
            onChangeIcon = {
                showMenu = false
                showCustomIconDialog = true
            },
            onRemove = {
                showMenu = false
                onRemove()
            }
        )
    }

    if (showCustomIconDialog && favouriteManager != null) {
        CustomIconDialog(
            stationUuid = station.stationUuid,
            initialIconUrl = station.iconUrl,
            onDismiss = { showCustomIconDialog = false },
            onSave = { newIconUrl ->
                applyCustomStationIcon(
                    favouriteManager = favouriteManager,
                    stationUuid = station.stationUuid,
                    newIconUrl = newIconUrl,
                    historyManager = historyManager
                )
                showCustomIconDialog = false
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarredIconTileCard(
    station: DataRadioStation,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onOpenMenu
            ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            ) {
                StationArtworkBox(
                    url = if (station.hasIcon()) station.iconUrl else null,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp)),
                    useThumbnail = false,
                    enableReset = true,
                    fillBounds = true
                )
                Surface(
                    onClick = onOpenMenu,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(26.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert_black_24dp),
                        contentDescription = "Options",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = station.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun StarredIconTileMenu(
    expanded: Boolean,
    canChangeIcon: Boolean,
    onDismiss: () -> Unit,
    onChangeIcon: () -> Unit,
    onRemove: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (canChangeIcon) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.context_menu_change_icon)) },
                onClick = onChangeIcon
            )
        }
        DropdownMenuItem(
            text = { Text("Remove from favorites") },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_black_24dp),
                    contentDescription = null
                )
            },
            onClick = onRemove
        )
    }
}
