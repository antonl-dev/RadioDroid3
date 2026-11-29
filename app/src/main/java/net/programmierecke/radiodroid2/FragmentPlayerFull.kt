package net.programmierecke.radiodroid2

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.programmierecke.radiodroid2.history.TrackHistoryEntry
import net.programmierecke.radiodroid2.history.TrackHistoryRepository
import net.programmierecke.radiodroid2.history.TrackHistoryViewModel
import net.programmierecke.radiodroid2.recording.DataRecording
import net.programmierecke.radiodroid2.recording.RecordingsManager
import net.programmierecke.radiodroid2.service.PauseReason
import net.programmierecke.radiodroid2.service.PlayerService
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.StationActions
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadata
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataCallback
import net.programmierecke.radiodroid2.ui.theme.RadioDroidTheme
import net.programmierecke.radiodroid2.utils.ImageLoader
import net.programmierecke.radiodroid2.utils.RefreshHandler
import java.io.File
import java.lang.ref.WeakReference
import java.util.Observable
import java.util.Observer
import kotlin.math.max

private data class FullPlayerUiState(
    val title: String = "",
    val stationDescription: String = "",
    val countryCode: String? = null,
    val tags: List<String> = emptyList(),
    val artUrl: String? = null,
    val artRefreshToken: Int = 0,
    val forceFreshArt: Boolean = false,
    val timePlayed: String = "00:00",
    val networkUsage: String = "",
    val timeCached: String = "00:00",
    val isPlaying: Boolean = false,
    val isRecording: Boolean = false,
    val showRewind: Boolean = false,
    val isBehindLive: Boolean = false,
    val isFavourite: Boolean = false,
    val recordingName: String = "",
    val recordingSize: String = "",
    val storagePermissionsDenied: Boolean = false,
    val historyEntries: List<TrackHistoryEntry> = emptyList(),
    val recordings: List<DataRecording> = emptyList()
)

class FragmentPlayerFull : Fragment() {
    fun interface TouchInterceptListener {
        fun requestDisallowInterceptTouchEvent(disallow: Boolean)
    }

    private val uiState = MutableStateFlow(FullPlayerUiState())
    private var touchInterceptListener: TouchInterceptListener? = null
    private lateinit var updateUIReceiver: BroadcastReceiver

    private var initialized = false
    private val refreshHandler = RefreshHandler()
    private val timedUpdateTask = TimedUpdateTask(this)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var trackMetadataCallback: PlayerTrackMetadataCallback? = null
    private var trackMetadataLastFailureType: TrackMetadataCallback.FailureType? = null
    private var lastLiveInfoForTrackMetadata: StreamLiveInfo? = null

    private lateinit var recordingsManager: RecordingsManager
    @Suppress("DEPRECATION")
    private lateinit var recordingsObserver: Observer

    private lateinit var favouriteManager: FavouriteManager
    private val favouritesObserver = FavouritesObserver()

    private lateinit var trackHistoryRepository: TrackHistoryRepository
    private lateinit var trackHistoryViewModel: TrackHistoryViewModel

    private var storagePermissionsDenied = false
    private var forceAlbumArtRefresh = false
    private var composeScrollState: ScrollState? = null
    private var requestedBottomTab = MutableStateFlow(0)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val radioDroidApp = requireActivity().application as RadioDroidApp

        recordingsManager = radioDroidApp.recordingsManager
        @Suppress("DEPRECATION")
        recordingsObserver = Observer { _, _ -> updateRecordings() }

        favouriteManager = radioDroidApp.favouriteManager
        trackHistoryRepository = radioDroidApp.trackHistoryRepository

        updateUIReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    PlayerService.PLAYER_SERVICE_STATE_CHANGE,
                    PlayerService.PLAYER_SERVICE_META_UPDATE -> fullUpdate()
                }
            }
        }

        trackHistoryViewModel = ViewModelProvider(this)[TrackHistoryViewModel::class.java]
        trackHistoryViewModel.allHistoryPaged.observe(viewLifecycleOwner) { songHistoryEntries ->
            val items = songHistoryEntries?.snapshot()?.filterNotNull() ?: emptyList()
            uiState.update { it.copy(historyEntries = items) }
        }

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    val scrollState = rememberScrollState()
                    composeScrollState = scrollState
                    val bottomTabRequest by requestedBottomTab.collectAsStateWithLifecycle()

                    FullPlayerScreen(
                        state = state,
                        scrollState = scrollState,
                        requestedBottomTab = bottomTabRequest,
                        onPlayPause = {
                            if (PlayerServiceUtil.isPlaying()) {
                                if (PlayerServiceUtil.isRecording()) {
                                    PlayerServiceUtil.stopRecording()
                                    updateRunningRecording()
                                }
                                PlayerServiceUtil.pause(PauseReason.USER)
                            } else {
                                playLastFromHistory()
                            }
                            updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                            mainHandler.postDelayed({
                                if (!isAdded) return@postDelayed
                                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                                fullUpdate()
                            }, 100)
                        },
                        onPrev = {
                            PlayerServiceUtil.skipToPrevious()
                            mainHandler.postDelayed({ fullUpdate() }, 100)
                        },
                        onNext = {
                            PlayerServiceUtil.skipToNext()
                            mainHandler.postDelayed({ fullUpdate() }, 100)
                        },
                        onRewind = {
                            if (PlayerServiceUtil.isBehindLive()) {
                                PlayerServiceUtil.seekToLive()
                            } else {
                                PlayerServiceUtil.seekBackward(REWIND_STEP_MS)
                            }
                            mainHandler.postDelayed({
                                if (!isAdded) return@postDelayed
                                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                            }, 200)
                        },
                        onRecord = {
                            if (PlayerServiceUtil.isPlaying()) {
                                if (PlayerServiceUtil.isRecording()) {
                                    PlayerServiceUtil.stopRecording()
                                } else {
                                    if (recordingsManager.hasRecordingPermission()) {
                                        PlayerServiceUtil.startRecording()
                                    } else {
                                        @Suppress("DEPRECATION")
                                        requestPermissions(recordingsManager.getRequiredPermissions(), PERM_REQ_STORAGE_RECORD)
                                    }
                                }
                                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                                updateRunningRecording()
                                mainHandler.postDelayed({
                                    if (!isAdded) return@postDelayed
                                    updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                                    updateRunningRecording()
                                }, 500)
                                requestedBottomTab.value = 1
                            }
                        },
                        onToggleFavourite = {
                            val station = Utils.getCurrentOrLastStation(requireContext()) ?: return@FullPlayerScreen
                            if (favouriteManager.has(station.StationUuid)) {
                                StationActions.removeFromFavourites(requireContext(), null, station)
                            } else {
                                StationActions.markAsFavourite(requireContext(), station)
                            }
                        },
                        onOpenRecording = { recording ->
                            openRecording(recording)
                        }
                    )
                }
            }
        }
    }

    private fun openRecording(recording: DataRecording) {
        val ctx = context ?: return
        val path = "${RecordingsManager.getRecordDir()}/${recording.Name}"
        val file = File(path)
        val fileUri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(fileUri, "audio/*")
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(intent)
    }

    fun init() {
        if (!initialized) {
            fullUpdate()
        }
    }

    fun refreshOnVisible() {
        if (isVisible && initialized) {
            lastLiveInfoForTrackMetadata = null
            trackMetadataLastFailureType = null
            forceAlbumArtRefresh = true
            uiState.update { it.copy(artUrl = null, artRefreshToken = it.artRefreshToken + 1) }
            fullUpdate()
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)

        if (hidden) {
            stopUpdating()
        } else {
            startUpdating()
            mainHandler.postDelayed({ fullUpdate() }, 100)
        }

        touchInterceptListener?.requestDisallowInterceptTouchEvent(false)
    }

    override fun onStart() {
        super.onStart()
        if (isVisible && initialized) {
            refreshOnVisible()
        }
    }

    override fun onResume() {
        super.onResume()
        startUpdating()
        mainHandler.postDelayed({ fullUpdate() }, 100)
    }

    override fun onPause() {
        super.onPause()
        stopUpdating()
    }

    fun setTouchInterceptListener(touchInterceptListener: TouchInterceptListener?) {
        this.touchInterceptListener = touchInterceptListener
    }

    private fun startUpdating() {
        if (!isVisible) return

        lastLiveInfoForTrackMetadata = null
        trackMetadataLastFailureType = null
        forceAlbumArtRefresh = true
        uiState.update { it.copy(artUrl = null, artRefreshToken = it.artRefreshToken + 1) }

        fullUpdate()
        refreshHandler.executePeriodically(timedUpdateTask, TIMED_UPDATE_INTERVAL)

        val filter = IntentFilter().apply {
            addAction(PlayerService.PLAYER_SERVICE_TIMER_UPDATE)
            addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE)
            addAction(PlayerService.PLAYER_SERVICE_META_UPDATE)
        }

        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter)
        recordingsManager.savedRecordingsObservable.addObserver(recordingsObserver)
        favouriteManager.addObserver(favouritesObserver)
    }

    private fun stopUpdating() {
        if (view == null) return
        refreshHandler.cancel()
        trackMetadataCallback?.cancel()

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver)
        recordingsManager.savedRecordingsObservable.deleteObserver(recordingsObserver)
        favouriteManager.deleteObserver(favouritesObserver)
    }

    fun resetScroll() {
        mainHandler.post {
            // ScrollState reset if needed via state
        }
    }

    val isScrolled: Boolean
        get() = (composeScrollState?.value ?: 0) > 0

    private fun playLastFromHistory() {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        var station = PlayerServiceUtil.getCurrentStation()
        if (station == null) {
            station = radioDroidApp.historyManager.getFirst()
        }
        if (station != null) {
            Utils.showPlaySelection(radioDroidApp, station, requireActivity().supportFragmentManager)
        }
    }

    private fun fullUpdate() {
        val ctx = context
        if (!isAdded || ctx == null) return

        val station = Utils.getCurrentOrLastStation(ctx)
        if (station != null) {
            val liveInfo = PlayerServiceUtil.getMetadataLive()
            val streamTitle = liveInfo.title
            val title = if (!streamTitle.isNullOrEmpty()) streamTitle else station.Name
            val tags = station.TagsAll.split(",").map { it.trim() }.filter { it.isNotEmpty() }

            uiState.update {
                it.copy(
                    title = title,
                    stationDescription = station.getLongDetails(ctx),
                    countryCode = station.CountryCode,
                    tags = tags
                )
            }
        }

        updateAlbumArt()
        updateRecordings()
        updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
        updateFavouriteButton()

        timedUpdateTask.run()
        initialized = true
    }

    private fun updatePlaybackButtons(playing: Boolean, recording: Boolean) {
        val ctx = context ?: return
        val showRewind = playing && !Utils.isRunningOnTV(ctx) && PlayerServiceUtil.canSeekBackward()
        val behindLive = if (showRewind) PlayerServiceUtil.isBehindLive() else false

        uiState.update {
            it.copy(
                isPlaying = playing,
                isRecording = recording,
                showRewind = showRewind,
                isBehindLive = behindLive,
                storagePermissionsDenied = storagePermissionsDenied
            )
        }
    }

    private fun updateRecordings() {
        uiState.update { it.copy(recordings = recordingsManager.savedRecordings) }
        updateRunningRecording()
    }

    private fun updateRunningRecording() {
        if (PlayerServiceUtil.isRecording()) {
            val runningRecordings = recordingsManager.runningRecordings
            val recordingInfo = runningRecordings.entries.firstOrNull()?.value
            if (recordingInfo != null) {
                uiState.update {
                    it.copy(
                        isRecording = true,
                        recordingName = recordingInfo.fileName ?: "",
                        recordingSize = Utils.getReadableBytes(recordingInfo.bytesWritten.toDouble())
                    )
                }
                return
            }
        }
        uiState.update { it.copy(isRecording = false) }
    }

    private fun updateAlbumArt() {
        val station = PlayerServiceUtil.getCurrentStation() ?: return
        val liveInfo = PlayerServiceUtil.getMetadataLive()

        if (lastLiveInfoForTrackMetadata != null &&
            TextUtils.equals(lastLiveInfoForTrackMetadata?.artist, liveInfo.artist) &&
            TextUtils.equals(lastLiveInfoForTrackMetadata?.track, liveInfo.track) &&
            trackMetadataLastFailureType != TrackMetadataCallback.FailureType.RECOVERABLE
        ) {
            return
        }

        val radioDroidApp = requireActivity().application as RadioDroidApp
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp)
        val lastFMApiKey = sharedPref.getString("last_fm_api_key", "") ?: ""

        if (liveInfo.artist.isNullOrEmpty() || liveInfo.track.isNullOrEmpty() || lastFMApiKey.isEmpty()) {
            val artUrl = if (station.hasIcon()) station.IconUrl else null
            val fresh = forceAlbumArtRefresh
            forceAlbumArtRefresh = false
            uiState.update {
                it.copy(
                    artUrl = artUrl,
                    forceFreshArt = fresh,
                    artRefreshToken = it.artRefreshToken + 1
                )
            }
            return
        }

        trackMetadataLastFailureType = null
        lastLiveInfoForTrackMetadata = liveInfo
        trackMetadataCallback?.cancel()

        val trackMetadataSearcher = radioDroidApp.trackMetadataSearcher
        val fragmentWeakReference = WeakReference(this)

        trackHistoryRepository.getLastInsertedHistoryItem { trackHistoryEntry, _ ->
            if (trackHistoryEntry == null) {
                Log.e(TAG, "trackHistoryEntry is null in updateAlbumArt which should not happen.")
                return@getLastInsertedHistoryItem
            }

            if (!trackHistoryEntry.artUrl.isNullOrEmpty()) {
                return@getLastInsertedHistoryItem
            }

            val fragment = fragmentWeakReference.get()
            fragment?.activity?.runOnUiThread {
                if (fragment.isResumed) {
                    val cb = PlayerTrackMetadataCallback(fragmentWeakReference, trackHistoryEntry)
                    fragment.trackMetadataCallback = cb
                    trackMetadataSearcher.fetchTrackMetadata(lastFMApiKey, liveInfo.artist, liveInfo.track, cb)
                }
            }
        }
    }

    private fun updateFavouriteButton() {
        val ctx = context ?: return
        val station = Utils.getCurrentOrLastStation(ctx)
        val fav = station != null && favouriteManager.has(station.StationUuid)
        uiState.update { it.copy(isFavourite = fav) }
    }

    @Suppress("DEPRECATION")
    private inner class FavouritesObserver : Observer {
        override fun update(o: Observable?, arg: Any?) {
            updateFavouriteButton()
        }
    }

    private class PlayerTrackMetadataCallback(
        private val fragmentWeakReference: WeakReference<FragmentPlayerFull>,
        private val trackHistoryEntry: TrackHistoryEntry
    ) : TrackMetadataCallback {
        private var canceled = false

        fun cancel() {
            canceled = true
        }

        override fun onFailure(failureType: TrackMetadataCallback.FailureType) {
            val fragment = fragmentWeakReference.get() ?: return
            fragment.activity?.runOnUiThread {
                if (canceled || !fragment.isAdded) return@runOnUiThread

                fragment.trackMetadataLastFailureType = failureType
                val station = Utils.getCurrentOrLastStation(fragment.requireContext())
                val artUrl = if (station != null && station.hasIcon()) station.IconUrl else null
                val fresh = fragment.forceAlbumArtRefresh
                fragment.forceAlbumArtRefresh = false
                fragment.uiState.update {
                    it.copy(
                        artUrl = artUrl,
                        forceFreshArt = fresh,
                        artRefreshToken = it.artRefreshToken + 1
                    )
                }
                fragment.trackMetadataCallback = null
            }
        }

        override fun onSuccess(trackMetadata: TrackMetadata) {
            val fragment = fragmentWeakReference.get() ?: return
            fragment.activity?.runOnUiThread {
                if (canceled || !fragment.isAdded) return@runOnUiThread

                val albumArts = trackMetadata.albumArts
                if (!albumArts.isNullOrEmpty()) {
                    val albumArtUrl = albumArts[0].url
                    if (!albumArtUrl.isNullOrEmpty()) {
                        val fresh = fragment.forceAlbumArtRefresh
                        fragment.forceAlbumArtRefresh = false
                        fragment.uiState.update {
                            it.copy(
                                artUrl = albumArtUrl,
                                forceFreshArt = fresh,
                                artRefreshToken = it.artRefreshToken + 1
                            )
                        }

                        if (albumArtUrl != trackHistoryEntry.stationIconUrl) {
                            fragment.trackHistoryRepository.setTrackArtUrl(trackHistoryEntry.uid, albumArtUrl)
                        }

                        fragment.trackMetadataCallback = null
                        return@runOnUiThread
                    }
                }

                onFailure(TrackMetadataCallback.FailureType.UNRECOVERABLE)
            }
        }
    }

    private class TimedUpdateTask(obj: FragmentPlayerFull) :
        RefreshHandler.ObjectBoundRunnable<FragmentPlayerFull>(obj) {
        override fun run(fragmentPlayerFull: FragmentPlayerFull) {
            val shoutcastInfo = PlayerServiceUtil.getShoutcastInfo()

            if (PlayerServiceUtil.isPlaying()) {
                var networkUsageInfo = Utils.getReadableBytes(PlayerServiceUtil.getTransferredBytes().toDouble())
                if (shoutcastInfo != null && shoutcastInfo.bitrate > 0) {
                    networkUsageInfo += " (${shoutcastInfo.bitrate} kbps)"
                }

                val now = System.currentTimeMillis()
                val startTime = PlayerServiceUtil.getLastPlayStartTime()
                var deltaSeconds = if (startTime > 0) (now - startTime) / 1000 else 0L
                deltaSeconds = max(deltaSeconds, 0L)

                fragmentPlayerFull.uiState.update {
                    it.copy(
                        networkUsage = networkUsageInfo,
                        timePlayed = DateUtils.formatElapsedTime(deltaSeconds),
                        timeCached = DateUtils.formatElapsedTime(PlayerServiceUtil.getBufferedSeconds())
                    )
                }
                fragmentPlayerFull.updateRunningRecording()
            }

            fragmentPlayerFull.updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        if (requestCode == PERM_REQ_STORAGE_RECORD) {
            if (recordingsManager.hasRecordingPermission()) {
                storagePermissionsDenied = false
                PlayerServiceUtil.startRecording()
            } else {
                storagePermissionsDenied = true
                Toast.makeText(
                    activity,
                    resources.getString(R.string.error_record_needs_write),
                    Toast.LENGTH_SHORT
                ).show()
            }

            updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
            updateRecordings()
        }
    }

    companion object {
        private const val TAG = "FragmentPlayerFull"
        private const val PERM_REQ_STORAGE_RECORD = 1001
        private const val TIMED_UPDATE_INTERVAL = 1000L
        private const val REWIND_STEP_MS = 15000L
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FullPlayerScreen(
    state: FullPlayerUiState,
    scrollState: ScrollState,
    requestedBottomTab: Int,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onRewind: () -> Unit,
    onRecord: () -> Unit,
    onToggleFavourite: () -> Unit,
    onOpenRecording: (DataRecording) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val topPagerState = rememberPagerState(pageCount = { 2 })
    val bottomPagerState = rememberPagerState(initialPage = requestedBottomTab, pageCount = { 2 })

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = state.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            PrimaryTabRow(selectedTabIndex = topPagerState.currentPage) {
                Tab(
                    selected = topPagerState.currentPage == 0,
                    onClick = { scope.launch { topPagerState.animateScrollToPage(0) } },
                    text = { Text(stringResource(R.string.tab_player_art)) }
                )
                Tab(
                    selected = topPagerState.currentPage == 1,
                    onClick = { scope.launch { topPagerState.animateScrollToPage(1) } },
                    text = { Text(stringResource(R.string.tab_player_info)) }
                )
            }

            HorizontalPager(
                state = topPagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
            ) { page ->
                if (page == 0) {
                    ElevatedCard(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            AndroidView(
                                modifier = Modifier
                                    .size(200.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                    }
                                },
                                update = { iv ->
                                    val url = state.artUrl
                                    if (!url.isNullOrEmpty()) {
                                        if (state.forceFreshArt) {
                                            ImageLoader.loadImageFresh(context, url, iv)
                                        } else {
                                            ImageLoader.loadImage(context, url, iv)
                                        }
                                    } else {
                                        iv.setImageResource(R.drawable.ic_launcher)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    ElevatedCard(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val flag = remember(state.countryCode) {
                                    CountryFlagsLoader.instance.getFlag(context, state.countryCode)
                                }
                                if (flag != null) {
                                    AndroidView(
                                        modifier = Modifier.size(24.dp),
                                        factory = { ImageView(it) },
                                        update = { it.setImageDrawable(flag) }
                                    )
                                }
                                Text(
                                    text = state.stationDescription,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (state.tags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    state.tags.take(8).forEach { tag ->
                                        SuggestionChip(
                                            onClick = {},
                                            label = { Text(tag, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(label = state.timePlayed, modifier = Modifier.weight(1f))
                if (state.networkUsage.isNotEmpty()) {
                    StatChip(label = state.networkUsage, modifier = Modifier.weight(1.4f))
                }
                StatChip(label = state.timeCached, modifier = Modifier.weight(1f))
            }

            if (state.isRecording && state.recordingName.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.recordingName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = state.recordingSize,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(onClick = onPrev) {
                    Icon(
                        painter = painterResource(R.drawable.ic_skip_previous_24dp),
                        contentDescription = stringResource(R.string.description_btn_skip_to_previous)
                    )
                }

                if (state.showRewind) {
                    FilledTonalIconButton(
                        onClick = onRewind,
                        colors = if (state.isBehindLive) {
                            IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            IconButtonDefaults.filledTonalIconButtonColors()
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_replay_15_circle),
                            contentDescription = stringResource(
                                if (state.isBehindLive) R.string.description_btn_go_live else R.string.description_btn_rewind
                            )
                        )
                    }
                }

                FilledIconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        painter = painterResource(
                            if (state.isPlaying) R.drawable.ic_pause_circle else R.drawable.ic_play_circle
                        ),
                        contentDescription = stringResource(
                            if (state.isPlaying) R.string.detail_pause else R.string.detail_play
                        ),
                        modifier = Modifier.size(36.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onRecord,
                    enabled = state.isPlaying,
                    colors = if (state.isRecording) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    }
                ) {
                    Icon(
                        painter = painterResource(
                            if (state.isRecording) R.drawable.ic_stop_recording else R.drawable.ic_start_recording
                        ),
                        contentDescription = stringResource(
                            when {
                                state.isRecording -> R.string.detail_stop
                                !state.storagePermissionsDenied -> R.string.image_button_record
                                else -> R.string.image_button_record_request_permission
                            }
                        )
                    )
                }

                FilledTonalIconButton(onClick = onNext) {
                    Icon(
                        painter = painterResource(R.drawable.ic_skip_next_24dp),
                        contentDescription = stringResource(R.string.description_btn_skip_to_next)
                    )
                }

                IconButton(onClick = onToggleFavourite) {
                    Icon(
                        painter = painterResource(
                            if (state.isFavourite) R.drawable.ic_star_24dp else R.drawable.ic_star_border_24dp
                        ),
                        contentDescription = stringResource(
                            if (state.isFavourite) R.string.detail_unstar else R.string.detail_star
                        ),
                        tint = if (state.isFavourite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            PrimaryTabRow(selectedTabIndex = bottomPagerState.currentPage) {
                Tab(
                    selected = bottomPagerState.currentPage == 0,
                    onClick = { scope.launch { bottomPagerState.animateScrollToPage(0) } },
                    text = { Text(stringResource(R.string.tab_player_history)) }
                )
                Tab(
                    selected = bottomPagerState.currentPage == 1,
                    onClick = { scope.launch { bottomPagerState.animateScrollToPage(1) } },
                    text = { Text(stringResource(R.string.tab_player_recordings)) }
                )
            }

            HorizontalPager(
                state = bottomPagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) { page ->
                if (page == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = state.historyEntries,
                            key = { index, item -> "${item.uid}_$index" }
                        ) { _, entry ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = entry.track ?: entry.title ?: "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!entry.artist.isNullOrEmpty()) {
                                        Text(
                                            text = entry.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = state.recordings,
                            key = { index, item -> "${item.Name}_$index" }
                        ) { _, rec ->
                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenRecording(rec) }
                            ) {
                                Text(
                                    text = rec.Name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
