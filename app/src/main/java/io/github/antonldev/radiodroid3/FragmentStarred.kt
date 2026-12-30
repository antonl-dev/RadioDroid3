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
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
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
import io.github.antonldev.radiodroid3.ui.components.FolderAssignDialog
import io.github.antonldev.radiodroid3.ui.components.FolderNameDialog
import io.github.antonldev.radiodroid3.ui.components.LocalStationRowListConfig
import io.github.antonldev.radiodroid3.ui.components.ReorderDragHandle
import io.github.antonldev.radiodroid3.ui.components.StarredControlsBar
import io.github.antonldev.radiodroid3.ui.components.StationArtworkBox
import io.github.antonldev.radiodroid3.ui.components.StationRowCard
import io.github.antonldev.radiodroid3.ui.components.SwipeableStationRowCard
import io.github.antonldev.radiodroid3.ui.components.TvAwarePullToRefreshBox
import io.github.antonldev.radiodroid3.ui.components.rememberStationRowListConfig
import io.github.antonldev.radiodroid3.ui.components.rememberTvSearchFieldState
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper
import io.github.antonldev.radiodroid3.utils.ImageLoader
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import sh.calvin.reorderable.rememberReorderableLazyListState

class FragmentStarred : Fragment(), IAdapterRefreshable {
    private data class StarredUiState(
        val stations: List<DataRadioStation> = emptyList(),
        val isRefreshing: Boolean = false,
        val iconsOnly: Boolean = false,
        val reorderMode: Boolean = false
    )

    fun toggleReorderMode() {
        uiState.update { it.copy(reorderMode = !it.reorderMode) }
    }

    fun exitReorderMode() {
        uiState.update { it.copy(reorderMode = false) }
    }

    private val uiState = MutableStateFlow(StarredUiState())
    private var refreshJob: Job? = null
    private lateinit var favouriteManager: FavouriteManager
    private lateinit var favouriteFolders: FavouriteFolders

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
        favouriteFolders = radioDroidApp.favouriteFolders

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
                    val foldersState by favouriteFolders.state.collectAsStateWithLifecycle()
                    StarredScreen(
                        stations = stations,
                        foldersState = foldersState,
                        iconsOnly = state.iconsOnly,
                        isRefreshing = state.isRefreshing,
                        reorderMode = state.reorderMode,
                        onDoneReorder = { exitReorderMode() },
                        onRefresh = { refreshDownloadList() },
                        onStationClick = { onStationClick(it) },
                        onRemoveFavourite = { station ->
                            StationActions.removeFromFavourites(requireContext(), view, station)
                        },
                        onMoveStation = { from, to -> favouriteManager.move(from, to) },
                        favouriteFolders = favouriteFolders,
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
private const val REORDER_DRAG_SCALE = 1.02f
private const val REORDER_DRAG_ALPHA = 0.92f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarredScreen(
    stations: List<DataRadioStation>,
    foldersState: FavouriteFoldersState,
    iconsOnly: Boolean,
    isRefreshing: Boolean,
    reorderMode: Boolean,
    onDoneReorder: () -> Unit,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onMoveStation: (Int, Int) -> Unit,
    favouriteFolders: FavouriteFolders,
    onAddCustomStation: (name: String, streamUrl: String, tags: String, iconUrl: String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<String?>(null) }

    val activeFolder = selectedFolder?.takeIf { it in foldersState.folders }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val listHeaderVisible = rememberScrollHeaderVisibility(listState)
    val gridHeaderVisible = rememberScrollHeaderVisibility(gridState)
    val scrollHeaderVisible = if (iconsOnly) gridHeaderVisible else listHeaderVisible
    val searchBarVisible = rememberLandscapeSearchBarVisible(scrollVisible = scrollHeaderVisible)
    val filteredStations = rememberFilteredStarredStations(
        stations = stations,
        filterQuery = filterQuery,
        activeFolder = activeFolder,
        assignments = foldersState.assignments
    )
    val canReorder = filteredStations.size > 1 && filterQuery.isBlank()
    val effectiveReorder = reorderMode && canReorder
    val starredState = when {
        stations.isEmpty() -> 0
        filteredStations.isEmpty() -> 1
        iconsOnly -> STARRED_STATE_GRID
        else -> STARRED_STATE_LIST
    }
    StarredBody(
        stationsCount = stations.size,
        filterQuery = filterQuery,
        onFilterQueryChange = { filterQuery = it },
        searchBarVisible = searchBarVisible,
        folders = foldersState.folders,
        activeFolder = activeFolder,
        effectiveReorder = effectiveReorder,
        onSelectFolder = { selectedFolder = it },
        onCreateFolder = { showCreateFolderDialog = true },
        onFolderLongPress = { editingFolder = it },
        onDoneReorder = onDoneReorder,
        starredState = starredState,
        isRefreshing = isRefreshing && stations.isNotEmpty(),
        filteredStations = filteredStations,
        listState = listState,
        gridState = gridState,
        onRefresh = onRefresh,
        onStationClick = onStationClick,
        onRemoveFavourite = onRemoveFavourite,
        onMoveStation = { from, to ->
            val fromUuid = filteredStations.getOrNull(from)?.stationUuid ?: return@StarredBody
            val toUuid = filteredStations.getOrNull(to)?.stationUuid ?: return@StarredBody
            val realFrom = stations.indexOfFirst { it.stationUuid == fromUuid }
            val realTo = stations.indexOfFirst { it.stationUuid == toUuid }
            if (realFrom >= 0 && realTo >= 0) onMoveStation(realFrom, realTo)
        },
        onOpenAddDialog = { showAddDialog = true }
    )
    StarredDialogs(
        showAddDialog = showAddDialog,
        showCreateFolderDialog = showCreateFolderDialog,
        editingFolder = editingFolder,
        favouriteFolders = favouriteFolders,
        onDismissAdd = { showAddDialog = false },
        onAddCustomStation = onAddCustomStation,
        onDismissCreateFolder = { showCreateFolderDialog = false },
        onDismissEditFolder = { editingFolder = null },
        onFolderDeleted = { if (selectedFolder == it) selectedFolder = null }
    )
}

@Suppress("LongParameterList")
@Composable
private fun StarredBody(
    stationsCount: Int,
    filterQuery: String,
    onFilterQueryChange: (String) -> Unit,
    searchBarVisible: Boolean,
    folders: List<String>,
    activeFolder: String?,
    effectiveReorder: Boolean,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: () -> Unit,
    onFolderLongPress: (String) -> Unit,
    onDoneReorder: () -> Unit,
    starredState: Int,
    isRefreshing: Boolean,
    filteredStations: List<DataRadioStation>,
    listState: LazyListState,
    gridState: LazyGridState,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onMoveStation: (Int, Int) -> Unit,
    onOpenAddDialog: () -> Unit
) {
    val ctx = LocalContext.current
    val isLowMemory = remember(ctx) { DevicePerformance.isLowMemoryDevice(ctx) }
    val fadeEnabled = remember(ctx) { DevicePerformance.isFadeEnabled(ctx) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (stationsCount > SEARCH_FILTER_MIN_STATIONS || filterQuery.isNotEmpty()) {
                    CollapsibleHeader(visible = searchBarVisible) {
                        StarredFilterField(filterQuery = filterQuery, onFilterQueryChange = onFilterQueryChange)
                    }
                }
                if (stationsCount > 0 || folders.isNotEmpty()) {
                    StarredControlsBar(
                        folders = folders,
                        selectedFolder = activeFolder,
                        reorderMode = effectiveReorder,
                        onSelectFolder = onSelectFolder,
                        onCreateFolder = onCreateFolder,
                        onFolderLongPress = onFolderLongPress,
                        onDoneReorder = onDoneReorder
                    )
                }
                StarredContentArea(
                    starredState = starredState,
                    isRefreshing = isRefreshing,
                    fadeEnabled = fadeEnabled,
                    isLowMemory = isLowMemory,
                    filteredStations = filteredStations,
                    reorderMode = effectiveReorder,
                    listState = listState,
                    gridState = gridState,
                    modifier = Modifier.weight(1f).fillMaxWidth().dismissFocusOnTapOutside(),
                    onRefresh = onRefresh,
                    onStationClick = onStationClick,
                    onRemoveFavourite = onRemoveFavourite,
                    onMoveStation = onMoveStation
                )
            }
            FloatingActionButton(
                onClick = onOpenAddDialog,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(painter = painterResource(R.drawable.ic_add_24dp), contentDescription = "Add custom station")
            }
        }
    }
}

@Composable
private fun rememberFilteredStarredStations(
    stations: List<DataRadioStation>,
    filterQuery: String,
    activeFolder: String?,
    assignments: Map<String, String>
): List<DataRadioStation> = remember(stations, filterQuery, activeFolder, assignments) {
    val folderFiltered = if (activeFolder == null) {
        stations
    } else {
        stations.filter { assignments[it.stationUuid] == activeFolder }
    }
    io.github.antonldev.radiodroid3.station.StationFilterHelpers.filterLocalStations(
        folderFiltered,
        filterQuery
    )
}

@Composable
private fun StarredDialogs(
    showAddDialog: Boolean,
    showCreateFolderDialog: Boolean,
    editingFolder: String?,
    favouriteFolders: FavouriteFolders,
    onDismissAdd: () -> Unit,
    onAddCustomStation: (name: String, streamUrl: String, tags: String, iconUrl: String) -> Unit,
    onDismissCreateFolder: () -> Unit,
    onDismissEditFolder: () -> Unit,
    onFolderDeleted: (String) -> Unit
) {
    if (showAddDialog) {
        AddCustomStationDialog(
            onDismiss = onDismissAdd,
            onAdd = { name, url, tags, iconUrl ->
                onAddCustomStation(name, url, tags, iconUrl)
                onDismissAdd()
            }
        )
    }
    if (showCreateFolderDialog) {
        FolderNameDialog(
            title = "New folder",
            confirmLabel = "Create",
            onDismiss = onDismissCreateFolder,
            onConfirm = { name ->
                favouriteFolders.createFolder(name)
                onDismissCreateFolder()
            }
        )
    }
    if (editingFolder != null) {
        FolderNameDialog(
            title = "Edit folder",
            initialName = editingFolder,
            onDismiss = onDismissEditFolder,
            onConfirm = { newName ->
                favouriteFolders.renameFolder(editingFolder, newName)
                onDismissEditFolder()
            },
            onDelete = {
                favouriteFolders.deleteFolder(editingFolder)
                onFolderDeleted(editingFolder)
                onDismissEditFolder()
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
    reorderMode: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onMoveStation: (Int, Int) -> Unit
) {
    TvAwarePullToRefreshBox(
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
                    reorderMode = reorderMode,
                    onStationClick = onStationClick,
                    onRemoveFavourite = onRemoveFavourite,
                    onMoveStation = onMoveStation
                )
                else -> StarredStationList(
                    filteredStations = filteredStations,
                    listState = listState,
                    isLowMemory = isLowMemory,
                    reorderMode = reorderMode,
                    onStationClick = onStationClick,
                    onRemoveFavourite = onRemoveFavourite,
                    onMoveStation = onMoveStation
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
private fun StarredIconsGrid(
    filteredStations: List<DataRadioStation>,
    gridState: LazyGridState,
    isLowMemory: Boolean,
    reorderMode: Boolean,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onMoveStation: (Int, Int) -> Unit
) {
    val view = LocalView.current
    val reorderableState = rememberReorderableLazyGridState(gridState) { from, to ->
        onMoveStation(from.index, to.index)
    }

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
        ) { index, station ->
            val itemKey = station.stationUuid.ifBlank { "custom_$index" }
            ReorderableItem(reorderableState, key = itemKey) { isDragging ->
                val itemModifier = Modifier
                    .let { if (isLowMemory) it else it.animateItem() }
                    .reorderDragGraphics(isDragging)
                    .reorderAccessibilityActions(
                        reorderMode = reorderMode,
                        canMoveUp = index > 0,
                        canMoveDown = index < filteredStations.lastIndex,
                        onMoveUp = { onMoveStation(index, index - 1) },
                        onMoveDown = { onMoveStation(index, index + 1) }
                    )
                val dragHandleModifier = if (reorderMode) {
                    Modifier.draggableHandle(
                        onDragStarted = { HapticHelper.performTick(view, HapticCategory.FAVORITE) },
                        onDragStopped = { HapticHelper.performTick(view, HapticCategory.FAVORITE) }
                    )
                } else {
                    Modifier
                }
                val tileDragModifier = if (reorderMode) {
                    Modifier.longPressDraggableHandle(
                        onDragStarted = { HapticHelper.performTick(view, HapticCategory.FAVORITE) },
                        onDragStopped = { HapticHelper.performTick(view, HapticCategory.FAVORITE) }
                    )
                } else {
                    Modifier
                }
                StarredIconTile(
                    station = station,
                    modifier = itemModifier,
                    reorderMode = reorderMode,
                    dragHandleModifier = dragHandleModifier,
                    tileDragModifier = tileDragModifier,
                    onClick = { onStationClick(station) },
                    onRemove = { onRemoveFavourite(station) }
                )
            }
        }
    }
}

@Composable
private fun StarredStationList(
    filteredStations: List<DataRadioStation>,
    listState: LazyListState,
    isLowMemory: Boolean,
    reorderMode: Boolean,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onMoveStation: (Int, Int) -> Unit
) {
    val view = LocalView.current
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        onMoveStation(from.index, to.index)
    }
    val rowListConfig = rememberStationRowListConfig()

    CompositionLocalProvider(LocalStationRowListConfig provides rowListConfig) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = filteredStations,
                key = { index, item -> item.stationUuid.ifBlank { "custom_$index" } }
            ) { index, station ->
                val itemKey = station.stationUuid.ifBlank { "custom_$index" }
                ReorderableItem(reorderableState, key = itemKey) { isDragging ->
                    val rowModifier = Modifier
                        .fillMaxWidth()
                        .let { if (isLowMemory) it else it.animateItem() }
                        .reorderDragGraphics(isDragging)
                        .reorderAccessibilityActions(
                            reorderMode = reorderMode,
                            canMoveUp = index > 0,
                            canMoveDown = index < filteredStations.lastIndex,
                            onMoveUp = { onMoveStation(index, index - 1) },
                            onMoveDown = { onMoveStation(index, index + 1) }
                        )
                    Row(
                        modifier = rowModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (reorderMode) {
                            StationRowCard(
                                station = station,
                                modifier = Modifier
                                    .weight(1f)
                                    .longPressDraggableHandle(
                                        onDragStarted = {
                                            HapticHelper.performTick(view, HapticCategory.FAVORITE)
                                        },
                                        onDragStopped = {
                                            HapticHelper.performTick(view, HapticCategory.FAVORITE)
                                        }
                                    ),
                                onClick = { onStationClick(station) },
                                isFavourite = true
                            )
                            ReorderDragHandle(
                                modifier = Modifier.draggableHandle(
                                    onDragStarted = {
                                        HapticHelper.performTick(view, HapticCategory.FAVORITE)
                                    },
                                    onDragStopped = {
                                        HapticHelper.performTick(view, HapticCategory.FAVORITE)
                                    }
                                )
                            )
                        } else {
                            SwipeableStationRowCard(
                                station = station,
                                modifier = Modifier.weight(1f),
                                onClick = { onStationClick(station) },
                                onDismiss = { onRemoveFavourite(station) },
                                isFavourite = true
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.reorderDragGraphics(isDragging: Boolean): Modifier =
    if (isDragging) {
        graphicsLayer {
            scaleX = REORDER_DRAG_SCALE
            scaleY = REORDER_DRAG_SCALE
            alpha = REORDER_DRAG_ALPHA
        }
    } else {
        this
    }

private fun Modifier.reorderAccessibilityActions(
    reorderMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
): Modifier {
    if (!reorderMode) return this
    val actions = buildList {
        if (canMoveUp) {
            add(CustomAccessibilityAction("Move up") { onMoveUp(); true })
        }
        if (canMoveDown) {
            add(CustomAccessibilityAction("Move down") { onMoveDown(); true })
        }
    }
    return if (actions.isEmpty()) this else semantics { customActions = actions }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarredIconTile(
    station: DataRadioStation,
    modifier: Modifier = Modifier,
    reorderMode: Boolean,
    dragHandleModifier: Modifier,
    tileDragModifier: Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as? RadioDroidApp
    val favouriteManager = remember(app) { app?.favouriteManager }
    val historyManager = remember(app) { app?.historyManager }
    val favouriteFolders = remember(app) { app?.favouriteFolders }
    var showMenu by remember { mutableStateOf(false) }
    var showCustomIconDialog by remember(station.stationUuid) { mutableStateOf(false) }
    var showFolderDialog by remember(station.stationUuid) { mutableStateOf(false) }

    Box(modifier = modifier) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StarredIconTileCard(
                station = station,
                modifier = tileDragModifier,
                onClick = onClick,
                onOpenMenu = { if (!reorderMode) showMenu = true }
            )
            if (reorderMode) {
                ReorderDragHandle(modifier = dragHandleModifier)
            }
        }

        StarredIconTileMenu(
            expanded = showMenu,
            canChangeIcon = favouriteManager != null,
            canMoveFolder = favouriteFolders != null,
            onDismiss = { showMenu = false },
            onChangeIcon = {
                showMenu = false
                showCustomIconDialog = true
            },
            onMoveFolder = {
                showMenu = false
                showFolderDialog = true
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

    if (showFolderDialog && favouriteFolders != null) {
        val foldersState by favouriteFolders.state.collectAsStateWithLifecycle()
        FolderAssignDialog(
            folders = foldersState.folders,
            currentFolder = foldersState.assignments[station.stationUuid],
            onDismiss = { showFolderDialog = false },
            onAssign = { folder ->
                favouriteFolders.assignStation(station.stationUuid, folder)
                showFolderDialog = false
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarredIconTileCard(
    station: DataRadioStation,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onOpenMenu: () -> Unit
) {
    ElevatedCard(
        modifier = modifier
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
    canMoveFolder: Boolean,
    onDismiss: () -> Unit,
    onChangeIcon: () -> Unit,
    onMoveFolder: () -> Unit,
    onRemove: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (canChangeIcon) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.context_menu_change_icon)) },
                onClick = onChangeIcon
            )
        }
        if (canMoveFolder) {
            DropdownMenuItem(
                text = { Text("Move to folder") },
                onClick = onMoveFolder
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
