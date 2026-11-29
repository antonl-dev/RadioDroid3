package net.programmierecke.radiodroid2

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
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
import net.programmierecke.radiodroid2.interfaces.IAdapterRefreshable
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.StationActions
import net.programmierecke.radiodroid2.ui.components.SwipeableStationRowCard
import net.programmierecke.radiodroid2.ui.theme.RadioDroidTheme
import net.programmierecke.radiodroid2.utils.ImageLoader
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
        val listUuids = favouriteManager.getList().map { it.StationUuid }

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
    onRemoveFavourite: (DataRadioStation) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            if (stations.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.nav_item_starred),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else if (iconsOnly) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = stations,
                        key = { index, item -> "${item.StationUuid}_$index" }
                    ) { _, station ->
                        StarredIconTile(
                            station = station,
                            onClick = { onStationClick(station) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = stations,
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
}

@Composable
private fun StarredIconTile(
    station: DataRadioStation,
    onClick: () -> Unit
) {
    val context = LocalContext.current

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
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
}
