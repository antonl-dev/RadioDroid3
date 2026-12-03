package io.github.antonldev.radiodroid3

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.interfaces.IAdapterRefreshable
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.ui.components.EmptyStateView
import io.github.antonldev.radiodroid3.ui.components.SwipeableStationRowCard
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.ImageLoader
import java.util.Observable
import java.util.Observer

@Suppress("DEPRECATION")
class FragmentStarred : Fragment(), IAdapterRefreshable, Observer {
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

    override fun RefreshListGui() {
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
        favouriteManager.addObserver(this)

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(requireContext())
        val iconsOnly = sharedPref.getBoolean("load_icons", false) &&
            sharedPref.getBoolean("icons_only_favorites_style", true)
        uiState.update { it.copy(iconsOnly = iconsOnly) }

        RefreshListGui()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    StarredScreen(
                        stations = state.stations,
                        iconsOnly = state.iconsOnly,
                        isRefreshing = state.isRefreshing,
                        onRefresh = { RefreshDownloadList() },
                        onStationClick = { onStationClick(it) },
                        onRemoveFavourite = { station ->
                            StationActions.removeFromFavourites(requireContext(), view, station)
                        },
                        onAddCustomStation = { name, url, tags ->
                            val customStation = DataRadioStation.createCustom(name, url, tags)
                            StationActions.markAsFavourite(requireContext(), customStation)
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
        val listUuids = favouriteManager.getList()
            .filter { !it.isCustomStation() }
            .map { it.StationUuid }

        if (listUuids.isEmpty()) {
            DownloadFinished()
            return
        }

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
        for (stationCurrent in favouriteManager.getList()) {
            if (stationCurrent.isCustomStation()) continue
            val found = listNew.any { it.StationUuid == stationCurrent.StationUuid }
            if (!found) {
                Log.d(TAG, "Remove station: ${stationCurrent.StationUuid} - ${stationCurrent.Name}")
                toRemove.add(stationCurrent.StationUuid)
                stationCurrent.DeletedOnServer = true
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

    protected fun DownloadFinished() {
        uiState.update { it.copy(isRefreshing = false) }
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        super.onDestroyView()

        val radioDroidApp = requireActivity().application as RadioDroidApp
        favouriteManager = radioDroidApp.favouriteManager
        favouriteManager.deleteObserver(this)
    }

    override fun update(o: Observable?, arg: Any?) {
        RefreshListGui()
    }

    fun getRecyclerView(): RecyclerView? = null

    companion object {
        private const val TAG = "FragmentStarred"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarredScreen(
    stations: List<DataRadioStation>,
    iconsOnly: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onStationClick: (DataRadioStation) -> Unit,
    onRemoveFavourite: (DataRadioStation) -> Unit,
    onAddCustomStation: (name: String, streamUrl: String, tags: String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    val filteredStations = remember(stations, filterQuery) {
        io.github.antonldev.radiodroid3.station.StationFilterHelpers.filterLocalStations(stations, filterQuery)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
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

                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    if (stations.isEmpty()) {
                        EmptyStateView(
                            iconRes = R.drawable.ic_star_border_24dp,
                            title = stringResource(R.string.nav_item_starred),
                            subtitle = "Tap the star on any station or + to add a custom stream"
                        )
                    } else if (filteredStations.isEmpty()) {
                        EmptyStateView(
                            iconRes = R.drawable.ic_search_24dp,
                            title = "No stations found",
                            subtitle = "Try another name, tag:, country:, or lang: filter"
                        )
                    } else if (iconsOnly) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 104.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = filteredStations,
                                key = { index, item -> "${item.StationUuid}_$index" }
                            ) { _, station ->
                                StarredIconTile(
                                    station = station,
                                    onClick = { onStationClick(station) },
                                    onRemove = { onRemoveFavourite(station) }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = filteredStations,
                                key = { index, item -> "${item.StationUuid}_$index" }
                            ) { _, station ->
                                SwipeableStationRowCard(
                                    station = station,
                                    onClick = { onStationClick(station) },
                                    onDismiss = { onRemoveFavourite(station) },
                                    isFavourite = true
                                )
                            }
                        }
                    }
                }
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
            onAdd = { name, url, tags ->
                onAddCustomStation(name, url, tags)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddCustomStationDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, streamUrl: String, tags: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add custom station") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Station name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = {
                        streamUrl = it
                        urlError = null
                    },
                    label = { Text("Stream URL (http:// or https://)") },
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val trimmedUrl = streamUrl.trim()
                val validScheme = trimmedUrl.startsWith("http://", ignoreCase = true) ||
                    trimmedUrl.startsWith("https://", ignoreCase = true)
                if (!validScheme || trimmedUrl.length < 10) {
                    urlError = "Enter a valid http:// or https:// stream URL"
                } else {
                    onAdd(name.trim().ifEmpty { trimmedUrl }, trimmedUrl, tags.trim())
                }
            }) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarredIconTile(
    station: DataRadioStation,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    Box {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showMenu = true }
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
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp)),
                        factory = { ctx ->
                            ImageView(ctx).apply {
                                scaleType = ImageView.ScaleType.CENTER_CROP
                            }
                        },
                        update = { iv ->
                            if (station.hasIcon()) {
                                ImageLoader.loadImage(context, station.IconUrl, iv)
                            } else {
                                iv.setImageResource(R.drawable.ic_launcher)
                            }
                        }
                    )
                    Surface(
                        onClick = { showMenu = true },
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
                    text = station.Name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("Remove from favorites") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_black_24dp),
                        contentDescription = null
                    )
                },
                onClick = {
                    showMenu = false
                    onRemove()
                }
            )
        }
    }
}
