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
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import net.programmierecke.radiodroid2.service.ConnectivityChecker
import net.programmierecke.radiodroid2.ui.components.StationRowCard
import net.programmierecke.radiodroid2.ui.theme.RadioDroidTheme
import net.programmierecke.radiodroid2.utils.CustomFilter

class FragmentStations : FragmentBase(), IFragmentSearchable, StationsFilter.DataProvider {
    internal data class HighBitratePrompt(
        val station: DataRadioStation,
        val pos: Int,
        val mbPerHour: Int
    )

    private data class StationsUiState(
        val stations: List<DataRadioStation> = emptyList(),
        val isRefreshing: Boolean = false,
        val hasError: Boolean = false,
        val highBitratePrompt: HighBitratePrompt? = null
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

    private fun onGroupClick(group: StationGroup, pos: Int) {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val saveData = prefs.getBoolean("data_saver_auto_bitrate", true)
        val isRestricted = ConnectivityChecker.isDataSaverActive(ctx) ||
            ConnectivityChecker.getCurrentConnectionType(ctx) == ConnectivityChecker.ConnectionType.METERED

        if (!saveData || !isRestricted) {
            onStationClick(group.primary, pos)
            return
        }

        val maxBitrate = prefs.getString("data_saver_max_bitrate", "128")?.toIntOrNull() ?: 128
        if (group.primary.Bitrate in 1..maxBitrate) {
            onStationClick(group.primary, pos)
            return
        }

        val lowerVariant = StationAggregator.selectVariantForLimit(group.variants, maxBitrate)
        if (lowerVariant != null) {
            Toast.makeText(
                ctx,
                "Data Saver: switched to ${lowerVariant.Bitrate} kbps",
                Toast.LENGTH_SHORT
            ).show()
            onStationClick(lowerVariant, pos)
        } else if (group.primary.Bitrate > maxBitrate) {
            val mbPerHour = (group.primary.Bitrate * 3600) / 8 / 1024
            uiState.update {
                it.copy(highBitratePrompt = HighBitratePrompt(group.primary, pos, mbPerHour))
            }
        } else {
            onStationClick(group.primary, pos)
        }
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
            if (showBroken || (station.Working && !station.SslError)) {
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
                        highBitratePrompt = state.highBitratePrompt,
                        onDismissHighBitrate = {
                            uiState.update { it.copy(highBitratePrompt = null) }
                        },
                        onConfirmHighBitrate = { prompt ->
                            uiState.update { it.copy(highBitratePrompt = null) }
                            onStationClick(prompt.station, prompt.pos)
                        },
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
                        onGroupClick = { group, index -> onGroupClick(group, index) },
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

private enum class StationSortOrder(val label: String) {
    DEFAULT("Default"),
    VOTES("Most Votes"),
    CLICKS("Most Played"),
    BITRATE("Bitrate ↓")
}

private val TALK_TAGS = setOf("talk", "news", "speech", "spoken word", "podcast", "sports", "religion", "islam", "quran")

private fun isTalkStation(station: DataRadioStation): Boolean {
    if (station.TagsAll.isBlank()) return false
    return station.TagsAll.split(',').any { tag ->
        tag.trim().lowercase() in TALK_TAGS
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationsScreen(
    stations: List<DataRadioStation>,
    isRefreshing: Boolean,
    hasError: Boolean,
    highBitratePrompt: FragmentStations.HighBitratePrompt?,
    onDismissHighBitrate: () -> Unit,
    onConfirmHighBitrate: (FragmentStations.HighBitratePrompt) -> Unit,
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
        val ignoredTags = setOf("music", "radio", "fm", "am", "online", "live")
        stations.asSequence()
            .flatMap { it.TagsAll.split(',').asSequence() }
            .map { it.trim().lowercase() }
            .filter {
                it.length >= 2 &&
                    !it.startsWith("#") &&
                    it !in ignoredTags &&
                    !it.contains("http") &&
                    !it.contains(".com")
            }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(60)
            .map { it.key }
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
            val matchesMusic = !musicOnly || !isTalkStation(station)
            val lowerName = station.Name.trim().lowercase()
            val matchesExclusively = !hideExclusively ||
                (!lowerName.startsWith("exclusively ") && !lowerName.startsWith("exclusive radio"))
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

    if (highBitratePrompt != null) {
        AlertDialog(
            onDismissRequest = onDismissHighBitrate,
            title = { Text("High bitrate on mobile / Data Saver") },
            text = {
                Text(
                    "Only ${highBitratePrompt.station.Bitrate} kbps stream is available (~${highBitratePrompt.mbPerHour} MB/hr). Play anyway?"
                )
            },
            confirmButton = {
                Button(onClick = { onConfirmHighBitrate(highBitratePrompt) }) {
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
            if (stations.isNotEmpty() || hasActiveFilters) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "surprise_me") {
                        AssistChip(
                            onClick = {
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
                                onClick = { sortMenuExpanded = true },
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
                                    onClick = { genreMenuExpanded = true },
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
                            onClick = { musicOnly = !musicOnly },
                            label = { Text("Music only") }
                        )
                    }
                    item(key = "hide_exclusively") {
                        FilterChip(
                            selected = hideExclusively,
                            onClick = { hideExclusively = !hideExclusively },
                            label = { Text("Hide artist-only") }
                        )
                    }
                    item(key = "bitrate_128") {
                        FilterChip(
                            selected = minBitrate128,
                            onClick = { minBitrate128 = !minBitrate128 },
                            label = { Text("128+ kbps") }
                        )
                    }
                    items(codecs, key = { it }) { codec ->
                        FilterChip(
                            selected = selectedCodec == codec,
                            onClick = {
                                selectedCodec = if (selectedCodec == codec) null else codec
                            },
                            label = { Text(codec) }
                        )
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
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
                } else if (filteredStations.isEmpty() && hasActiveFilters) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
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
                } else {
                    LazyColumn(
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
