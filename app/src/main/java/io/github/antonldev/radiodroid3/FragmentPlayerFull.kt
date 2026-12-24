package io.github.antonldev.radiodroid3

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.github.antonldev.radiodroid3.history.TrackHistoryEntry
import io.github.antonldev.radiodroid3.history.TrackHistoryRepository
import io.github.antonldev.radiodroid3.history.TrackHistoryViewModel
import io.github.antonldev.radiodroid3.recording.DataRecording
import io.github.antonldev.radiodroid3.recording.RecordingsManager
import io.github.antonldev.radiodroid3.service.PauseReason
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadata
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataCallback
import io.github.antonldev.radiodroid3.ui.player.FullPlayerScreen
import io.github.antonldev.radiodroid3.ui.player.FullPlayerUiState
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.ImageLoader
import io.github.antonldev.radiodroid3.utils.RefreshHandler
import java.io.File
import java.lang.ref.WeakReference
import java.util.Observable
import java.util.Observer
import kotlin.math.max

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
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                favouriteManager.stationUuidsFlow.collect {
                    updateFavouriteButton()
                }
            }
        }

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
                            updateFavouriteButton()
                        },
                        onOpenRecording = { recording ->
                            openRecording(recording)
                        },
                        onTagClick = { tag ->
                            (activity as? ActivityMain)?.searchByTagAndCollapsePlayer(tag)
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
    }

    private fun stopUpdating() {
        if (view == null) return
        refreshHandler.cancel()
        trackMetadataCallback?.cancel()

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver)
        recordingsManager.savedRecordingsObservable.deleteObserver(recordingsObserver)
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
                    currentStationUuid = station.StationUuid,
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

        val isBuffering = PlayerServiceUtil.getPlayerState() == io.github.antonldev.radiodroid3.players.PlayState.PrePlaying
        uiState.update {
            it.copy(
                isPlaying = playing,
                isBuffering = isBuffering,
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
