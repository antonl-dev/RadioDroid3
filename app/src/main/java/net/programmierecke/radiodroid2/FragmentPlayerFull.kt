package net.programmierecke.radiodroid2

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.constraintlayout.widget.Group
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import net.programmierecke.radiodroid2.history.TrackHistoryAdapter
import net.programmierecke.radiodroid2.history.TrackHistoryEntry
import net.programmierecke.radiodroid2.history.TrackHistoryRepository
import net.programmierecke.radiodroid2.history.TrackHistoryViewModel
import net.programmierecke.radiodroid2.recording.RecordingsAdapter
import net.programmierecke.radiodroid2.recording.RecordingsManager
import net.programmierecke.radiodroid2.service.PauseReason
import net.programmierecke.radiodroid2.service.PlayerService
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.StationActions
import net.programmierecke.radiodroid2.station.live.StreamLiveInfo
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadata
import net.programmierecke.radiodroid2.station.live.metadata.TrackMetadataCallback
import net.programmierecke.radiodroid2.utils.ImageLoader
import net.programmierecke.radiodroid2.utils.RefreshHandler
import net.programmierecke.radiodroid2.views.RecyclerAwareNestedScrollView
import net.programmierecke.radiodroid2.views.TagsView
import java.lang.ref.WeakReference
import java.util.Observable
import java.util.Observer
import kotlin.math.abs
import kotlin.math.max

class FragmentPlayerFull : Fragment() {
    /**
     * Fragment may be a part of another view which could be dragged/scrolled
     * and certain hacks may require the fragment to request them to stop
     * intercepting touch events to not end up confused.
     */
    fun interface TouchInterceptListener {
        fun requestDisallowInterceptTouchEvent(disallow: Boolean)
    }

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
    private lateinit var trackHistoryAdapter: TrackHistoryAdapter

    private lateinit var recordingsAdapter: RecordingsAdapter

    private var storagePermissionsDenied = false
    private var forceAlbumArtRefresh = false

    private lateinit var scrollViewContent: RecyclerAwareNestedScrollView

    private lateinit var pagerArtAndInfo: ViewPager
    private lateinit var artAndInfoPagerAdapter: ArtAndInfoPagerAdapter

    private lateinit var textViewGeneralInfo: TextView
    private lateinit var textViewTimePlayed: TextView
    private lateinit var textViewNetworkUsageInfo: TextView
    private lateinit var textViewTimeCached: TextView

    private lateinit var groupRecordings: Group
    private lateinit var imgRecordingIcon: ImageView
    private lateinit var textViewRecordingSize: TextView
    private lateinit var textViewRecordingName: TextView

    private lateinit var pagerHistoryAndRecordings: ViewPager
    private lateinit var historyAndRecordsPagerAdapter: HistoryAndRecordsPagerAdapter

    private lateinit var trackHistoryViewModel: TrackHistoryViewModel

    private lateinit var btnPlay: ImageButton
    private lateinit var btnPrev: ImageButton
    private lateinit var btnNext: ImageButton
    private lateinit var btnRewind: ImageButton
    private lateinit var btnRecord: ImageButton
    private lateinit var btnFavourite: ImageButton

    @SuppressLint("ClickableViewAccessibility")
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

        trackHistoryAdapter = TrackHistoryAdapter(requireActivity())
        trackHistoryAdapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                val lm = historyAndRecordsPagerAdapter.recyclerViewSongHistory.layoutManager as LinearLayoutManager
                if (lm.findFirstVisibleItemPosition() < 2) {
                    historyAndRecordsPagerAdapter.recyclerViewSongHistory.scrollToPosition(0)
                }
            }
        })

        trackHistoryRepository = radioDroidApp.trackHistoryRepository

        updateUIReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    PlayerService.PLAYER_SERVICE_STATE_CHANGE,
                    PlayerService.PLAYER_SERVICE_META_UPDATE -> fullUpdate()
                }
            }
        }

        val view = inflater.inflate(R.layout.layout_player_full, container, false)

        scrollViewContent = view.findViewById(R.id.scrollViewContent)

        pagerArtAndInfo = view.findViewById(R.id.pagerArtAndInfo)
        artAndInfoPagerAdapter = ArtAndInfoPagerAdapter(requireContext(), pagerArtAndInfo)
        pagerArtAndInfo.adapter = artAndInfoPagerAdapter

        /* A hack to make horizontal ViewPager play nice with vertical ScrollView
         * Credits to https://stackoverflow.com/a/16224484/1741638
         */
        pagerArtAndInfo.setOnTouchListener(object : View.OnTouchListener {
            private val dragThreshold = 30
            private var downX = 0
            private var downY = 0

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX.toInt()
                        downY = event.rawY.toInt()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val distanceX = abs(event.rawX.toInt() - downX)
                        val distanceY = abs(event.rawY.toInt() - downY)

                        if (distanceX > distanceY && distanceX > dragThreshold) {
                            pagerArtAndInfo.parent.requestDisallowInterceptTouchEvent(true)
                            scrollViewContent.parent.requestDisallowInterceptTouchEvent(false)
                            touchInterceptListener?.requestDisallowInterceptTouchEvent(true)
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        scrollViewContent.parent.requestDisallowInterceptTouchEvent(false)
                        pagerArtAndInfo.parent.requestDisallowInterceptTouchEvent(false)
                        touchInterceptListener?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                return false
            }
        })

        textViewGeneralInfo = view.findViewById(R.id.textViewGeneralInfo)
        textViewTimePlayed = view.findViewById(R.id.textViewTimePlayed)
        textViewNetworkUsageInfo = view.findViewById(R.id.textViewNetworkUsageInfo)
        textViewTimeCached = view.findViewById(R.id.textViewTimeCached)

        groupRecordings = view.findViewById(R.id.group_recording_info)
        imgRecordingIcon = view.findViewById(R.id.imgRecordingIcon)
        textViewRecordingSize = view.findViewById(R.id.textViewRecordingSize)
        textViewRecordingName = view.findViewById(R.id.textViewRecordingName)

        pagerHistoryAndRecordings = view.findViewById(R.id.pagerHistoryAndRecordings)
        historyAndRecordsPagerAdapter = HistoryAndRecordsPagerAdapter(requireContext(), pagerHistoryAndRecordings)
        pagerHistoryAndRecordings.adapter = historyAndRecordsPagerAdapter

        btnPlay = view.findViewById(R.id.buttonPlay)
        btnPrev = view.findViewById(R.id.buttonPrev)
        btnNext = view.findViewById(R.id.buttonNext)
        btnRewind = view.findViewById(R.id.buttonRewind)
        btnRecord = view.findViewById(R.id.buttonRecord)
        btnFavourite = view.findViewById(R.id.buttonFavorite)

        historyAndRecordsPagerAdapter.recyclerViewSongHistory.adapter = trackHistoryAdapter

        val llmHistory = LinearLayoutManager(context).apply {
            orientation = RecyclerView.VERTICAL
        }
        historyAndRecordsPagerAdapter.recyclerViewSongHistory.layoutManager = llmHistory

        val dividerItemDecoration = DividerItemDecoration(
            historyAndRecordsPagerAdapter.recyclerViewSongHistory.context,
            llmHistory.orientation
        )
        historyAndRecordsPagerAdapter.recyclerViewSongHistory.addItemDecoration(dividerItemDecoration)

        trackHistoryViewModel = ViewModelProvider(this)[TrackHistoryViewModel::class.java]
        trackHistoryViewModel.allHistoryPaged.observe(viewLifecycleOwner) { songHistoryEntries ->
            trackHistoryAdapter.submitList(songHistoryEntries)
        }

        recordingsAdapter = RecordingsAdapter(requireContext())
        recordingsAdapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                val lm = historyAndRecordsPagerAdapter.recyclerViewRecordings.layoutManager as LinearLayoutManager
                if (lm.findFirstVisibleItemPosition() < 2) {
                    historyAndRecordsPagerAdapter.recyclerViewRecordings.scrollToPosition(0)
                }
            }
        })

        historyAndRecordsPagerAdapter.recyclerViewRecordings.adapter = recordingsAdapter

        val llmRecordings = LinearLayoutManager(context).apply {
            orientation = RecyclerView.VERTICAL
        }
        historyAndRecordsPagerAdapter.recyclerViewRecordings.layoutManager = llmRecordings
        historyAndRecordsPagerAdapter.recyclerViewRecordings.addItemDecoration(dividerItemDecoration)

        // The scrollable part of the player should have the height of its parent but
        // we only can do this at the runtime.
        val viewTreeObserver = pagerHistoryAndRecordings.viewTreeObserver
        if (viewTreeObserver.isAlive) {
            viewTreeObserver.addOnGlobalLayoutListener {
                val layoutParams = pagerHistoryAndRecordings.layoutParams
                val newHeight = scrollViewContent.height
                if (newHeight != layoutParams.height) {
                    layoutParams.height = newHeight
                    pagerHistoryAndRecordings.layoutParams = layoutParams
                }
            }
        }

        return view
    }

    fun init() {
        if (!initialized) {
            fullUpdate()
        }
    }

    /**
     * Public method to refresh the view when it becomes visible
     * Call this when the expanded player view is shown
     */
    fun refreshOnVisible() {
        if (isVisible && initialized) {
            // Force refresh of all content
            lastLiveInfoForTrackMetadata = null
            trackMetadataLastFailureType = null
            forceAlbumArtRefresh = true

            // Clear current album art to show loading state
            if (::artAndInfoPagerAdapter.isInitialized) {
                artAndInfoPagerAdapter.imageViewArt.setImageDrawable(null)
            }

            fullUpdate()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnPlay.setOnClickListener {
            if (PlayerServiceUtil.isPlaying()) {
                if (PlayerServiceUtil.isRecording()) {
                    PlayerServiceUtil.stopRecording()
                    updateRunningRecording()
                }
                PlayerServiceUtil.pause(PauseReason.USER)
            } else {
                playLastFromHistory()
            }

            // Update button state immediately and again after delay to catch service state change
            updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
            mainHandler.postDelayed({
                if (!isAdded) return@postDelayed
                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                // Also update all station info and album art in case station changed
                fullUpdate()
            }, 100)
        }

        btnPrev.setOnClickListener {
            PlayerServiceUtil.skipToPrevious()
            // Force UI update after station change
            mainHandler.postDelayed({ fullUpdate() }, 100)
        }

        btnNext.setOnClickListener {
            PlayerServiceUtil.skipToNext()
            // Force UI update after station change
            mainHandler.postDelayed({ fullUpdate() }, 100)
        }

        // Rewind / back-to-live toggle: at the live edge, tap rewinds -15s (and the button
        // becomes "selected"/inverted); when rewound, tap jumps back to live.
        btnRewind.setOnClickListener {
            if (PlayerServiceUtil.isBehindLive()) {
                PlayerServiceUtil.seekToLive()
            } else {
                PlayerServiceUtil.seekBackward(REWIND_STEP_MS)
            }
            // Reflect the new rewound/live state promptly.
            mainHandler.postDelayed({
                if (!isAdded) return@postDelayed
                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
            }, 200)
        }

        btnRecord.setOnClickListener {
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

                // Update UI immediately and schedule another update after brief delay
                updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                updateRunningRecording()

                // Schedule another update after 500ms to catch async state changes
                mainHandler.postDelayed({
                    if (!isAdded) return@postDelayed
                    updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
                    updateRunningRecording()
                }, 500)

                pagerHistoryAndRecordings.setCurrentItem(1, true)
            }
        }

        btnFavourite.setOnClickListener {
            val station = Utils.getCurrentOrLastStation(requireContext()) ?: return@setOnClickListener

            if (favouriteManager.has(station.StationUuid)) {
                StationActions.removeFromFavourites(requireContext(), null, station)
            } else {
                StationActions.markAsFavourite(requireContext(), station)
            }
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
        // Ensure we update when fragment starts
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
        if (!isVisible) {
            return
        }

        // Force album art refresh when view becomes visible
        lastLiveInfoForTrackMetadata = null
        trackMetadataLastFailureType = null
        forceAlbumArtRefresh = true

        // Clear the current album art to force reload
        if (::artAndInfoPagerAdapter.isInitialized) {
            artAndInfoPagerAdapter.imageViewArt.setImageDrawable(null)
        }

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
        if (view == null) {
            return
        }
        refreshHandler.cancel()

        trackMetadataCallback?.cancel()

        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver)

        recordingsManager.savedRecordingsObservable.deleteObserver(recordingsObserver)
        favouriteManager.deleteObserver(favouritesObserver)
    }

    fun resetScroll() {
        scrollViewContent.scrollTo(0, 0)
        historyAndRecordsPagerAdapter.recyclerViewSongHistory.scrollToPosition(0)
        historyAndRecordsPagerAdapter.recyclerViewRecordings.scrollToPosition(0)
    }

    val isScrolled: Boolean
        get() = scrollViewContent.scrollY > 0

    private fun playLastFromHistory() {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        var station = PlayerServiceUtil.getCurrentStation()

        if (station == null) {
            val historyManager = radioDroidApp.historyManager
            station = historyManager.getFirst()
        }

        if (station != null) {
            Utils.showPlaySelection(radioDroidApp, station, requireActivity().supportFragmentManager)
        }
    }

    private fun fullUpdate() {
        val ctx = context
        if (!isAdded || ctx == null) {
            return
        }
        val station = Utils.getCurrentOrLastStation(ctx)

        if (station != null) {
            val liveInfo = PlayerServiceUtil.getMetadataLive()
            val streamTitle = liveInfo.title

            textViewGeneralInfo.text = if (!streamTitle.isNullOrEmpty()) streamTitle else station.Name

            val flag = CountryFlagsLoader.instance.getFlag(ctx, station.CountryCode)
            if (flag != null) {
                val k = flag.minimumWidth / flag.minimumHeight.toFloat()
                val viewHeight = artAndInfoPagerAdapter.textViewStationDescription.textSize
                flag.setBounds(0, 0, (k * viewHeight).toInt(), viewHeight.toInt())
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                artAndInfoPagerAdapter.textViewStationDescription.setCompoundDrawablesRelative(flag, null, null, null)
            } else {
                artAndInfoPagerAdapter.textViewStationDescription.setCompoundDrawables(flag, null, null, null)
            }

            artAndInfoPagerAdapter.textViewStationDescription.text = station.getLongDetails(ctx)

            val tags = station.TagsAll.split(",")
            artAndInfoPagerAdapter.viewTags.setTags(tags)
        }

        updateAlbumArt()
        updateRecordings()
        updatePlaybackButtons(PlayerServiceUtil.isPlaying(), PlayerServiceUtil.isRecording())
        updateFavouriteButton()

        timedUpdateTask.run()

        initialized = true
    }

    private fun updatePlaybackButtons(playing: Boolean, recording: Boolean) {
        updatePlayButton(playing)
        updateRecordButton(playing, recording)
        updateRewindButton(playing)
    }

    // Rewind feature: phone-only single toggle button. Visible whenever there is buffered
    // audio; shows -15s normally and an inverted "selected" look when rewound (tap = live).
    private fun updateRewindButton(playing: Boolean) {
        val ctx = context ?: return
        val feature = playing &&
            !Utils.isRunningOnTV(ctx) &&
            PlayerServiceUtil.canSeekBackward()
        btnRewind.visibility = if (feature) View.VISIBLE else View.GONE
        if (feature) {
            val behindLive = PlayerServiceUtil.isBehindLive()
            btnRewind.isSelected = behindLive
            btnRewind.contentDescription = getString(
                if (behindLive) R.string.description_btn_go_live else R.string.description_btn_rewind
            )
        } else {
            btnRewind.isSelected = false
        }
    }

    private fun updatePlayButton(playing: Boolean) {
        if (playing) {
            btnPlay.setImageResource(R.drawable.ic_pause_circle)
            btnPlay.contentDescription = resources.getString(R.string.detail_pause)
        } else {
            btnPlay.setImageResource(R.drawable.ic_play_circle)
            btnPlay.contentDescription = resources.getString(R.string.detail_play)
        }
    }

    private fun updateRecordButton(playing: Boolean, recording: Boolean) {
        btnRecord.isEnabled = playing

        if (recording) {
            btnRecord.setImageResource(R.drawable.ic_stop_recording)
            btnRecord.contentDescription = resources.getString(R.string.detail_stop)
        } else {
            btnRecord.setImageResource(R.drawable.ic_start_recording)

            if (!storagePermissionsDenied) {
                btnRecord.contentDescription = resources.getString(R.string.image_button_record)
            } else {
                btnRecord.contentDescription = resources.getString(R.string.image_button_record_request_permission)
            }
        }
    }

    private fun updateRecordings() {
        recordingsAdapter.setRecordings(recordingsManager.savedRecordings)
        updateRunningRecording()
    }

    private fun updateRunningRecording() {
        if (PlayerServiceUtil.isRecording()) {
            val runningRecordings = recordingsManager.runningRecordings
            val recordingInfo = runningRecordings.entries.iterator().next().value

            groupRecordings.visibility = View.VISIBLE
            imgRecordingIcon.startAnimation(AnimationUtils.loadAnimation(context, R.anim.blink_recording))
            textViewRecordingSize.text = Utils.getReadableBytes(recordingInfo.bytesWritten.toDouble())
            textViewRecordingName.text = recordingInfo.fileName
        } else {
            groupRecordings.visibility = View.GONE
            imgRecordingIcon.clearAnimation()
        }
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
            if (station.hasIcon()) {
                // Use fresh loading if forced refresh is needed
                if (forceAlbumArtRefresh) {
                    ImageLoader.loadImageFresh(requireContext(), station.IconUrl, artAndInfoPagerAdapter.imageViewArt)
                    forceAlbumArtRefresh = false
                } else {
                    ImageLoader.loadImage(requireContext(), station.IconUrl, artAndInfoPagerAdapter.imageViewArt)
                }
            } else {
                artAndInfoPagerAdapter.imageViewArt.setImageResource(R.drawable.ic_launcher)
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

        if (station != null && favouriteManager.has(station.StationUuid)) {
            btnFavourite.setImageResource(R.drawable.ic_star_24dp)
            btnFavourite.contentDescription = ctx.applicationContext.getString(R.string.detail_unstar)
        } else {
            btnFavourite.setImageResource(R.drawable.ic_star_border_24dp)
            btnFavourite.contentDescription = ctx.applicationContext.getString(R.string.detail_star)
        }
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
                if (canceled || !fragment.isAdded) {
                    return@runOnUiThread
                }

                fragment.trackMetadataLastFailureType = failureType

                val station = Utils.getCurrentOrLastStation(fragment.requireContext())
                if (station != null && station.hasIcon()) {
                    if (fragment.forceAlbumArtRefresh) {
                        ImageLoader.loadImageFresh(
                            fragment.requireContext(),
                            station.IconUrl,
                            fragment.artAndInfoPagerAdapter.imageViewArt
                        )
                        fragment.forceAlbumArtRefresh = false
                    } else {
                        ImageLoader.loadImage(
                            fragment.requireContext(),
                            station.IconUrl,
                            fragment.artAndInfoPagerAdapter.imageViewArt
                        )
                    }
                } else {
                    fragment.artAndInfoPagerAdapter.imageViewArt.setImageResource(R.drawable.ic_launcher)
                }

                fragment.trackMetadataCallback = null
            }
        }

        override fun onSuccess(trackMetadata: TrackMetadata) {
            val fragment = fragmentWeakReference.get() ?: return
            fragment.activity?.runOnUiThread {
                if (canceled || !fragment.isAdded) {
                    return@runOnUiThread
                }

                val albumArts = trackMetadata.albumArts
                if (!albumArts.isNullOrEmpty()) {
                    val albumArtUrl = albumArts[0].url

                    if (!albumArtUrl.isNullOrEmpty()) {
                        if (fragment.forceAlbumArtRefresh) {
                            ImageLoader.loadImageFresh(
                                fragment.requireContext(),
                                albumArtUrl,
                                fragment.artAndInfoPagerAdapter.imageViewArt
                            )
                            fragment.forceAlbumArtRefresh = false
                        } else {
                            ImageLoader.loadImage(
                                fragment.requireContext(),
                                albumArtUrl,
                                fragment.artAndInfoPagerAdapter.imageViewArt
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

    private inner class ArtAndInfoPagerAdapter(
        context: Context,
        parent: ViewGroup
    ) : PagerAdapter() {
        private val layoutAlbumArt: ViewGroup
        private val layoutStationInfo: ViewGroup
        private val titles: Array<String>

        val imageViewArt: ImageView
        val textViewStationDescription: TextView
        val viewTags: TagsView

        init {
            val inflater = LayoutInflater.from(context)
            layoutAlbumArt = inflater.inflate(R.layout.page_player_album_art, parent, false) as ViewGroup
            layoutStationInfo = inflater.inflate(R.layout.page_player_station_info, parent, false) as ViewGroup

            titles = arrayOf(
                resources.getString(R.string.tab_player_art),
                resources.getString(R.string.tab_player_info)
            )

            imageViewArt = layoutAlbumArt.findViewById(R.id.imageViewArt)
            textViewStationDescription = layoutStationInfo.findViewById(R.id.textViewStationDescription)
            viewTags = layoutStationInfo.findViewById(R.id.viewTags)
        }

        override fun instantiateItem(collection: ViewGroup, position: Int): Any {
            return if (position == 0) {
                collection.addView(layoutAlbumArt)
                layoutAlbumArt
            } else {
                collection.addView(layoutStationInfo)
                layoutStationInfo
            }
        }

        override fun destroyItem(container: ViewGroup, position: Int, view: Any) {
            container.removeView(view as View)
        }

        override fun getCount(): Int = 2

        override fun isViewFromObject(view: View, obj: Any): Boolean = view == obj

        override fun getPageTitle(position: Int): CharSequence = titles[position]
    }

    private inner class HistoryAndRecordsPagerAdapter(
        context: Context,
        parent: ViewGroup
    ) : PagerAdapter() {
        private val layoutSongHistory: ViewGroup
        private val layoutRecordings: ViewGroup
        private val titles: Array<String>

        val recyclerViewSongHistory: RecyclerView
        val recyclerViewRecordings: RecyclerView

        init {
            val inflater = LayoutInflater.from(context)
            layoutSongHistory = inflater.inflate(R.layout.page_player_history, parent, false) as ViewGroup
            layoutRecordings = inflater.inflate(R.layout.page_player_recordings, parent, false) as ViewGroup

            titles = arrayOf(
                resources.getString(R.string.tab_player_history),
                resources.getString(R.string.tab_player_recordings)
            )

            recyclerViewSongHistory = layoutSongHistory.findViewById(R.id.recyclerViewSongHistory)
            recyclerViewRecordings = layoutRecordings.findViewById(R.id.recyclerViewRecordings)
        }

        override fun instantiateItem(collection: ViewGroup, position: Int): Any {
            return if (position == 0) {
                collection.addView(layoutSongHistory)
                layoutSongHistory
            } else {
                collection.addView(layoutRecordings)
                layoutRecordings
            }
        }

        override fun destroyItem(container: ViewGroup, position: Int, view: Any) {
            container.removeView(view as View)
        }

        override fun getCount(): Int = 2

        override fun isViewFromObject(view: View, obj: Any): Boolean = view == obj

        override fun getPageTitle(position: Int): CharSequence = titles[position]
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

                fragmentPlayerFull.textViewNetworkUsageInfo.text = networkUsageInfo

                val now = System.currentTimeMillis()
                val startTime = PlayerServiceUtil.getLastPlayStartTime()
                var deltaSeconds = if (startTime > 0) (now - startTime) / 1000 else 0L
                deltaSeconds = max(deltaSeconds, 0L)
                fragmentPlayerFull.textViewTimePlayed.text = DateUtils.formatElapsedTime(deltaSeconds)

                fragmentPlayerFull.textViewTimeCached.text =
                    DateUtils.formatElapsedTime(PlayerServiceUtil.getBufferedSeconds())

                fragmentPlayerFull.updateRunningRecording()
            }

            // Update play/pause button state to ensure it stays in sync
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
