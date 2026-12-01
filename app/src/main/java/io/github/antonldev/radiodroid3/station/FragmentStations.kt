package io.github.antonldev.radiodroid3.station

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
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.FragmentBase
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.StationSaveManager
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.interfaces.IFragmentSearchable
import io.github.antonldev.radiodroid3.service.ConnectivityChecker
import io.github.antonldev.radiodroid3.ui.components.EmptyStateView
import io.github.antonldev.radiodroid3.ui.components.StationRowCard
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.CustomFilter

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
        val highBitratePrompt: HighBitratePrompt? = null,
        val searchQuery: String = "",
        val hasSearched: Boolean = false,
        val focusSearchRequest: Int = 0
    )

    private val uiState = MutableStateFlow(StationsUiState())
    private var sharedPref: SharedPreferences? = null
    private var searchEnabled = false
    private var searchViewModel: SearchViewModel? = null

    private var stationsFilter: StationsFilter? = null
    private var lastSearchStyle = StationsFilter.SearchStyle.ByName
    private var lastQuery: String? = ""
    private var unFilteredStations: List<DataRadioStation> = emptyList()
    private var parsedRawResult: String? = null
    private var parsedAllStations: List<DataRadioStation> = emptyList()
    private var parsedFilteredStations: List<DataRadioStation> = emptyList()
    private lateinit var queue: StationSaveManager

    override val originalStationList: List<DataRadioStation>
        get() = unFilteredStations

    override fun notifyFilteredStationsChanged(
        status: StationsFilter.SearchStatus,
        filteredStations: List<DataRadioStation>?
    ) {
        val list = filteredStations ?: emptyList()
        val hasError = status == StationsFilter.SearchStatus.ERROR
        uiState.update {
            it.copy(
                stations = list,
                isRefreshing = false,
                hasError = hasError
            )
        }
        if (searchEnabled) {
            val current = uiState.value
            searchViewModel?.updateResults(
                query = current.searchQuery,
                searchStyle = lastSearchStyle,
                hasSearched = current.hasSearched,
                stations = list,
                hasError = hasError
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
        } else if (group.primary.Bitrate > maxBitrate &&
            prefs.getBoolean(PREF_DATA_SAVER_WARN_HIGH_BITRATE, true)
        ) {
            val mbPerHour = (group.primary.Bitrate * 3600) / 8 / 1024
            uiState.update {
                it.copy(highBitratePrompt = HighBitratePrompt(group.primary, pos, mbPerHour))
            }
        } else {
            onStationClick(group.primary, pos)
        }
    }

    override suspend fun processResultInBackground(rawResult: String) {
        val ctx = context ?: return
        val prefs = sharedPref ?: PreferenceManager.getDefaultSharedPreferences(ctx).also {
            sharedPref = it
        }
        val showBroken = prefs.getBoolean("show_broken", false)
        val radioStations = DataRadioStation.DecodeJson(rawResult)
        val filtered = ArrayList<DataRadioStation>(radioStations.size)
        for (station in radioStations) {
            if (showBroken || (station.Working && !station.SslError)) {
                filtered.add(station)
            }
        }
        parsedAllStations = radioStations
        parsedFilteredStations = filtered
        parsedRawResult = rawResult
    }

    override fun RefreshListGui() {
        if (!hasUrl()) {
            return
        }

        if (BuildConfig.DEBUG) Log.d(TAG, "refreshing the stations list.")

        val ctx = context ?: return
        val raw = getUrlResult() ?: return
        if (sharedPref == null) {
            sharedPref = PreferenceManager.getDefaultSharedPreferences(ctx)
        }

        val radioStations: List<DataRadioStation>
        val filteredStationsList: List<DataRadioStation>
        if (parsedRawResult === raw) {
            radioStations = parsedAllStations
            filteredStationsList = parsedFilteredStations
        } else {
            val showBroken = sharedPref?.getBoolean("show_broken", false) ?: false
            val decoded = DataRadioStation.DecodeJson(raw)
            val filtered = ArrayList<DataRadioStation>(decoded.size)
            for (station in decoded) {
                if (showBroken || (station.Working && !station.SslError)) {
                    filtered.add(station)
                }
            }
            radioStations = decoded
            filteredStationsList = filtered
        }

        queue.clear()
        queue.addAll(radioStations)

        if (BuildConfig.DEBUG) Log.d(TAG, "station count:${radioStations.size}")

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

        if (searchEnabled) {
            val vm = ViewModelProvider(requireActivity())[SearchViewModel::class.java]
            searchViewModel = vm
            if (!lastQuery.isNullOrBlank()) {
                Log.d("STATIONS", "do queued search for: $lastQuery style=$lastSearchStyle")
                stationsFilter?.clearList()
                Search(lastSearchStyle, lastQuery)
            } else if (vm.hasSearched) {
                lastQuery = vm.query
                lastSearchStyle = vm.searchStyle
                uiState.update {
                    it.copy(
                        searchQuery = vm.query,
                        hasSearched = true,
                        stations = vm.stations,
                        hasError = vm.hasError,
                        isRefreshing = false
                    )
                }
            }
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
                        searchEnabled = searchEnabled,
                        searchQuery = state.searchQuery,
                        hasSearched = state.hasSearched,
                        focusSearchRequest = state.focusSearchRequest,
                        onSearchQueryChange = { newQuery ->
                            if (searchEnabled) {
                                searchViewModel?.updateQuery(newQuery)
                            }
                            if (newQuery.isBlank()) {
                                lastQuery = ""
                                uiState.update {
                                    it.copy(
                                        searchQuery = newQuery,
                                        hasSearched = false,
                                        stations = emptyList(),
                                        hasError = false
                                    )
                                }
                            } else {
                                uiState.update { it.copy(searchQuery = newQuery) }
                            }
                        },
                        onSearchSubmit = { query ->
                            performStationSearch(StationsFilter.SearchStyle.ByName, query)
                        },
                        onDismissHighBitrate = {
                            uiState.update { it.copy(highBitratePrompt = null) }
                        },
                        onConfirmHighBitrate = { prompt, dontAskAgain ->
                            if (dontAskAgain) {
                                PreferenceManager.getDefaultSharedPreferences(requireContext())
                                    .edit()
                                    .putBoolean(PREF_DATA_SAVER_WARN_HIGH_BITRATE, false)
                                    .apply()
                            }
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

    private fun performStationSearch(searchStyle: StationsFilter.SearchStyle, query: String?) {
        Log.d("STATIONS", "query = $query searchStyle=$searchStyle")
        lastQuery = query
        lastSearchStyle = searchStyle
        val trimmed = query?.trim().orEmpty()
        uiState.update {
            it.copy(
                hasSearched = trimmed.isNotEmpty(),
                isRefreshing = searchEnabled && stationsFilter != null && trimmed.isNotEmpty()
            )
        }
        if (searchEnabled && stationsFilter != null) {
            if (trimmed.isNotEmpty()) {
                context?.let {
                    LocalBroadcastManager.getInstance(it).sendBroadcast(Intent(ActivityMain.ACTION_SHOW_LOADING))
                }
            }
            stationsFilter?.setSearchStyle(searchStyle)
            stationsFilter?.filter(query)
        }
    }

    override fun Search(searchStyle: StationsFilter.SearchStyle, query: String?) {
        if (searchStyle == StationsFilter.SearchStyle.ByName && query == null) {
            uiState.update { it.copy(focusSearchRequest = it.focusSearchRequest + 1) }
            return
        }
        val displayQuery = if (query.isNullOrBlank()) {
            ""
        } else {
            val alreadyPrefixed = SearchQueryParser.parse(query).mode != SearchQueryParser.SearchMode.BY_NAME
            if (alreadyPrefixed) {
                query
            } else {
                when (searchStyle) {
                    StationsFilter.SearchStyle.ByTagExact ->
                        SearchQueryParser.formatPrefixedQuery(SearchQueryParser.SearchMode.BY_TAG, query)
                    StationsFilter.SearchStyle.ByCountryCodeExact ->
                        SearchQueryParser.formatPrefixedQuery(SearchQueryParser.SearchMode.BY_COUNTRY, query)
                    StationsFilter.SearchStyle.ByLanguageExact ->
                        SearchQueryParser.formatPrefixedQuery(SearchQueryParser.SearchMode.BY_LANGUAGE, query)
                    StationsFilter.SearchStyle.ByName -> query
                }
            }
        }
        uiState.update { it.copy(searchQuery = displayQuery) }
        performStationSearch(searchStyle, displayQuery)
    }

    override fun DownloadFinished() {
        uiState.update { it.copy(isRefreshing = false) }
    }

    fun getRecyclerView(): RecyclerView? = null

    companion object {
        private const val TAG = "FragmentStations"
        const val KEY_SEARCH_ENABLED = "SEARCH_ENABLED"
        private const val PREF_DATA_SAVER_WARN_HIGH_BITRATE = "data_saver_warn_high_bitrate"
    }
}

private enum class StationSortOrder(val label: String) {
    DEFAULT("Default"),
    VOTES("Most Votes"),
    CLICKS("Most Played"),
    BITRATE("Bitrate ↓")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationsScreen(
    stations: List<DataRadioStation>,
    isRefreshing: Boolean,
    hasError: Boolean,
    highBitratePrompt: FragmentStations.HighBitratePrompt?,
    searchEnabled: Boolean,
    searchQuery: String,
    hasSearched: Boolean,
    focusSearchRequest: Int,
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
                val keyboardController = LocalSoftwareKeyboardController.current
                var searchEditNonce by remember { mutableIntStateOf(0) }
                LaunchedEffect(focusSearchRequest) {
                    if (focusSearchRequest > 0) {
                        focusRequester.requestFocus()
                        keyboardController?.show()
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
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search_24dp),
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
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
                } else if (displayGroups.isEmpty() && !isRefreshing) {
                    if (searchEnabled && !hasSearched) {
                        EmptyStateView(
                            iconRes = R.drawable.ic_search_24dp,
                            title = "Search 30,000+ stations",
                            subtitle = "Type a station name above or pick a Tag, Country, or Language"
                        )
                    } else {
                        EmptyStateView(
                            iconRes = R.drawable.ic_list_24dp,
                            title = "No stations found",
                            subtitle = "Pull down to refresh or try another category"
                        )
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
