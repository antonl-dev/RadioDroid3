package net.programmierecke.radiodroid2.station

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import net.programmierecke.radiodroid2.ActivityMain
import net.programmierecke.radiodroid2.BuildConfig
import net.programmierecke.radiodroid2.FragmentBase
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import net.programmierecke.radiodroid2.StationSaveManager
import net.programmierecke.radiodroid2.Utils
import net.programmierecke.radiodroid2.interfaces.IFragmentSearchable
import net.programmierecke.radiodroid2.ui.components.StationRowCard
import net.programmierecke.radiodroid2.ui.theme.RadioDroidTheme
import net.programmierecke.radiodroid2.utils.CustomFilter

class FragmentStations : FragmentBase(), IFragmentSearchable, StationsFilter.DataProvider {
    private data class StationsUiState(
        val stations: List<DataRadioStation> = emptyList(),
        val isRefreshing: Boolean = false,
        val hasError: Boolean = false
    )

    private val uiState = MutableStateFlow(StationsUiState())
    private var sharedPref: SharedPreferences? = null
    private var searchEnabled = false

    private var stationsFilter: StationsFilter? = null
    private var lastSearchStyle = StationsFilter.SearchStyle.ByName
    private var lastQuery: String? = ""
    private var unFilteredStations: List<DataRadioStation> = emptyList()
    private lateinit var queue: StationSaveManager

    override val originalStationList: List<DataRadioStation>
        get() = unFilteredStations

    override fun notifyFilteredStationsChanged(
        status: StationsFilter.SearchStatus,
        filteredStations: List<DataRadioStation>?
    ) {
        val list = filteredStations ?: emptyList()
        uiState.update {
            it.copy(
                stations = list,
                isRefreshing = false,
                hasError = status == StationsFilter.SearchStatus.ERROR
            )
        }
        context?.let {
            LocalBroadcastManager.getInstance(it).sendBroadcast(Intent(ActivityMain.ACTION_HIDE_LOADING))
        }
    }

    fun onStationClick(theStation: DataRadioStation, @Suppress("UNUSED_PARAMETER") pos: Int) {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        Utils.showPlaySelection(radioDroidApp, theStation, requireActivity().supportFragmentManager)
    }

    override fun RefreshListGui() {
        if (!hasUrl()) {
            return
        }

        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")

        val ctx = context ?: return
        if (sharedPref == null) {
            sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        }

        val showBroken = sharedPref?.getBoolean("show_broken", false) ?: false

        val filteredStationsList = ArrayList<DataRadioStation>()
        val radioStations = DataRadioStation.DecodeJson(getUrlResult())
        queue.clear()
        queue.addAll(radioStations)

        if (BuildConfig.DEBUG) Log.d(TAG, "station count:${radioStations.size}")

        for (station in radioStations) {
            if (showBroken || station.Working) {
                filteredStationsList.add(station)
            }
        }

        unFilteredStations = filteredStationsList
        uiState.update { it.copy(stations = filteredStationsList, hasError = false) }
        if (searchEnabled) {
            stationsFilter?.filter("")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        Log.d("STATIONS", "onCreateView()")
        queue = StationSaveManager(requireContext())
        arguments?.let { bundle ->
            searchEnabled = bundle.getBoolean(KEY_SEARCH_ENABLED, false)
        }

        if (searchEnabled) {
            val filter = StationsFilter(requireContext(), StationsFilter.FilterType.GLOBAL, this)
            filter.setDelayer(object : CustomFilter.Delayer {
                private var previousLength = 0

                override fun getPostingDelay(constraint: CharSequence?): Long {
                    if (constraint == null) {
                        return 0
                    }

                    var delay = 0L
                    if (constraint.length < previousLength) {
                        delay = 500L
                    }
                    previousLength = constraint.length

                    return delay
                }
            })
            stationsFilter = filter
        }

        RefreshListGui()

        if (stationsFilter != null) {
            Log.d("STATIONS", "do queued search for: $lastQuery style=$lastSearchStyle")
            stationsFilter?.clearList()
            Search(lastSearchStyle, lastQuery)
        }

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    StationsScreen(
                        stations = state.stations,
                        isRefreshing = state.isRefreshing,
                        hasError = state.hasError,
                        onRefresh = {
                            if (hasUrl()) {
                                uiState.update { it.copy(isRefreshing = true) }
                                DownloadUrl(true, false)
                            } else if (searchEnabled) {
                                uiState.update { it.copy(isRefreshing = true) }
                                stationsFilter?.clearList()
                                Search(lastSearchStyle, lastQuery)
                            }
                        },
                        onRetry = { Search(lastSearchStyle, lastQuery) },
                        onStationClick = { station, index -> onStationClick(station, index) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        val ctx = context
        val isTv = ctx != null && Utils.isRunningOnTV(ctx)

        if (searchEnabled && isTv) {
            Handler(Looper.getMainLooper()).postDelayed({
                val act = activity
                if (act is ActivityMain && isAdded) {
                    act.focusSearchView()
                }
            }, 500)
        }
    }

    override fun Search(searchStyle: StationsFilter.SearchStyle, query: String?) {
        Log.d("STATIONS", "query = $query searchStyle=$searchStyle")
        lastQuery = query
        lastSearchStyle = searchStyle

        if (searchEnabled && stationsFilter != null) {
            if (!query.isNullOrEmpty()) {
                context?.let {
                    LocalBroadcastManager.getInstance(it).sendBroadcast(Intent(ActivityMain.ACTION_SHOW_LOADING))
                }
            }

            stationsFilter?.setSearchStyle(searchStyle)
            stationsFilter?.filter(query)
        }
    }

    override fun DownloadFinished() {
        uiState.update { it.copy(isRefreshing = false) }
    }

    fun getRecyclerView(): RecyclerView? = null

    companion object {
        private const val TAG = "FragmentStations"
        const val KEY_SEARCH_ENABLED = "SEARCH_ENABLED"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationsScreen(
    stations: List<DataRadioStation>,
    isRefreshing: Boolean,
    hasError: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onStationClick: (DataRadioStation, Int) -> Unit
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
            if (hasError && stations.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stringResource(R.string.error_list_update),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onRetry) {
                        Text(text = stringResource(R.string.refresh))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = stations,
                        key = { it.StationUuid }
                    ) { station ->
                        val index = stations.indexOf(station)
                        StationRowCard(
                            station = station,
                            onClick = { onStationClick(station, index) }
                        )
                    }
                }
            }
        }
    }
}
