package net.programmierecke.radiodroid2

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import net.programmierecke.radiodroid2.history.TrackHistoryRepository
import net.programmierecke.radiodroid2.players.mpd.MPDClient
import net.programmierecke.radiodroid2.service.PauseReason
import net.programmierecke.radiodroid2.service.PlayerService
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.StationActions

class FragmentPlayerSmall : Fragment() {
    enum class Role {
        HEADER,
        PLAYER
    }

    fun interface Callback {
        fun onToggle()
    }

    private lateinit var trackHistoryRepository: TrackHistoryRepository
    private lateinit var mpdClient: MPDClient
    private lateinit var updateUIReceiver: BroadcastReceiver

    private var callback: Callback? = null
    private var role = Role.PLAYER

    private lateinit var textViewStationName: TextView
    private lateinit var textViewLiveInfo: TextView
    private lateinit var textViewLiveInfoBig: TextView
    private lateinit var imageViewIcon: ImageView
    private lateinit var buttonPlay: ImageButton
    private lateinit var buttonMore: ImageButton
    private lateinit var buttonRewind: ImageButton

    private var firstPlayAttempted = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.layout_player_small, container, false)

        val radioDroidApp = requireActivity().application as RadioDroidApp
        mpdClient = radioDroidApp.mpdClient
        trackHistoryRepository = radioDroidApp.trackHistoryRepository

        updateUIReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    PlayerService.PLAYER_SERVICE_STATE_CHANGE,
                    PlayerService.PLAYER_SERVICE_META_UPDATE -> fullUpdate()
                    PlayerService.PLAYER_SERVICE_BOUND -> tryPlayAtStart()
                }
            }
        }

        textViewStationName = view.findViewById(R.id.textViewStationName)
        textViewLiveInfo = view.findViewById(R.id.textViewLiveInfo)
        textViewLiveInfoBig = view.findViewById(R.id.textViewLiveInfoBig)
        imageViewIcon = view.findViewById(R.id.playerRadioImage)

        buttonPlay = view.findViewById(R.id.buttonPlay)
        buttonMore = view.findViewById(R.id.buttonMore)
        buttonRewind = view.findViewById(R.id.buttonRewind)

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        requireActivity().application.registerActivityLifecycleCallbacks(LifecycleCallbacks())

        buttonPlay.setOnClickListener {
            if (PlayerServiceUtil.isPlaying()) {
                if (PlayerServiceUtil.isRecording()) {
                    PlayerServiceUtil.stopRecording()
                }
                PlayerServiceUtil.pause(PauseReason.USER)
            } else {
                playLastFromHistory()
            }
        }

        // Rewind / back-to-live toggle (opt-in, mini player). Same behaviour as the full
        // player: -15s at the live edge, back-to-live when rewound.
        buttonRewind.setOnClickListener {
            if (PlayerServiceUtil.isBehindLive()) {
                PlayerServiceUtil.seekToLive()
            } else {
                PlayerServiceUtil.seekBackward(REWIND_STEP_MS)
            }
            Handler(Looper.getMainLooper()).postDelayed({
                if (isAdded) {
                    fullUpdate()
                }
            }, 200)
        }

        buttonMore.setOnClickListener {
            val station = Utils.getCurrentOrLastStation(requireContext()) ?: return@setOnClickListener
            val radioDroidApp = requireActivity().application as RadioDroidApp
            val favouriteManager = radioDroidApp.favouriteManager
            val isInFavorites = favouriteManager.has(station.StationUuid)

            showPlayerMenu(station, isInFavorites)
        }

        view.setOnClickListener {
            callback?.onToggle()
        }

        tryPlayAtStart()
        fullUpdate()
        setupStationIcon()
    }

    override fun onResume() {
        super.onResume()

        val filter = IntentFilter().apply {
            addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE)
            addAction(PlayerService.PLAYER_SERVICE_META_UPDATE)
            addAction(PlayerService.PLAYER_SERVICE_BOUND)
        }

        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(updateUIReceiver, filter)

        fullUpdate()
    }

    override fun onPause() {
        super.onPause()
        LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(updateUIReceiver)
    }

    fun setCallback(callback: Callback?) {
        this.callback = callback
    }

    fun setRole(role: Role) {
        this.role = role
        if (view != null) {
            fullUpdate()
        }
    }

    private fun playLastFromHistory() {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        var station = PlayerServiceUtil.getCurrentStation()

        if (station == null) {
            val historyManager = radioDroidApp.historyManager
            station = historyManager.getFirst()
        }

        if (station != null && !PlayerServiceUtil.isPlaying()) {
            Utils.showPlaySelection(radioDroidApp, station, requireActivity().supportFragmentManager)
        }
    }

    private fun tryPlayAtStart() {
        var play = false
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(requireContext().applicationContext)
        if (!firstPlayAttempted && PlayerServiceUtil.isServiceBound()) {
            firstPlayAttempted = true

            if (!PlayerServiceUtil.isPlaying()) {
                play = sharedPreferences.getBoolean("auto_play_on_startup", false)
            }
        }

        if (play) {
            val autoOff = sharedPreferences.getBoolean("auto_off_on_startup", false)
            if (autoOff) {
                val timeout = try {
                    sharedPreferences.getString("auto_off_timeout", "10")?.toInt() ?: 10
                } catch (_: Exception) {
                    10
                }
                PlayerServiceUtil.addTimer(timeout * 60)
            }
            playLastFromHistory()
        }
    }

    private fun setupStationIcon() {
        val useCircularIcons = PreferenceManager.getDefaultSharedPreferences(requireContext().applicationContext)
            .getBoolean("circular_icons", false)
        if (useCircularIcons) {
            imageViewIcon.setBackgroundColor(ContextCompat.getColor(requireContext(), android.R.color.black))
        }

        val transparentCircle = requireView().findViewById<ImageView>(R.id.transparentCircle)
        transparentCircle.visibility = if (useCircularIcons) View.VISIBLE else View.GONE
    }

    // Rewind feature: opt-in mini-player toggle. Shown only when the preference is enabled,
    // playing, not on TV, and there is buffered audio. Selected/inverted look when rewound.
    private fun updateRewindButton() {
        val ctx = context ?: return
        val prefEnabled = PreferenceManager.getDefaultSharedPreferences(ctx)
            .getBoolean("show_rewind_in_mini_player", false)
        val feature = prefEnabled &&
            PlayerServiceUtil.isPlaying() &&
            !Utils.isRunningOnTV(ctx) &&
            PlayerServiceUtil.canSeekBackward()
        buttonRewind.visibility = if (feature) View.VISIBLE else View.GONE
        if (feature) {
            val behindLive = PlayerServiceUtil.isBehindLive()
            buttonRewind.isSelected = behindLive
            buttonRewind.contentDescription = getString(
                if (behindLive) R.string.description_btn_go_live else R.string.description_btn_rewind
            )
        } else {
            buttonRewind.isSelected = false
        }
    }

    private fun fullUpdate() {
        if (PlayerServiceUtil.isPlaying()) {
            buttonPlay.setImageResource(R.drawable.ic_pause_circle)
            buttonPlay.contentDescription = resources.getString(R.string.detail_pause)
        } else {
            buttonPlay.setImageResource(R.drawable.ic_play_circle)
            buttonPlay.contentDescription = resources.getString(R.string.detail_play)
        }

        updateRewindButton()

        val ctx = context ?: return
        val station = Utils.getCurrentOrLastStation(ctx)
        val stationName = station?.Name ?: ""

        textViewStationName.text = stationName

        val liveInfo = PlayerServiceUtil.getMetadataLive()
        val streamTitle = liveInfo.title
        if (!streamTitle.isNullOrEmpty()) {
            textViewLiveInfo.visibility = View.VISIBLE
            textViewLiveInfo.text = streamTitle
            textViewStationName.gravity = Gravity.BOTTOM
        } else {
            textViewLiveInfo.visibility = View.GONE
            textViewStationName.gravity = Gravity.CENTER_VERTICAL
        }

        textViewLiveInfoBig.text = stationName

        if (!Utils.shouldLoadIcons(ctx)) {
            imageViewIcon.visibility = View.GONE
        } else if (station != null && station.hasIcon()) {
            imageViewIcon.visibility = View.VISIBLE
            PlayerServiceUtil.getStationIcon(imageViewIcon, station.IconUrl)
        } else {
            imageViewIcon.visibility = View.VISIBLE
            imageViewIcon.setImageResource(R.drawable.ic_launcher)
        }

        if (role == Role.PLAYER) {
            buttonPlay.visibility = View.VISIBLE
            buttonMore.visibility = View.GONE

            textViewStationName.visibility = View.VISIBLE
            textViewLiveInfoBig.visibility = View.GONE
        } else if (role == Role.HEADER) {
            buttonPlay.visibility = View.GONE
            buttonMore.visibility = View.VISIBLE

            textViewLiveInfo.visibility = View.GONE
            textViewStationName.visibility = View.GONE
            textViewLiveInfoBig.visibility = View.VISIBLE
        }
    }

    private fun showPlayerMenu(currentStation: DataRadioStation, @Suppress("UNUSED_PARAMETER") stationIsInFavourites: Boolean) {
        val dropDownMenu = PopupMenu(context, buttonMore)
        dropDownMenu.menuInflater.inflate(R.menu.menu_player, dropDownMenu.menu)
        dropDownMenu.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_homepage -> StationActions.showWebLinks(requireActivity(), currentStation)
                R.id.action_share -> StationActions.share(requireContext(), currentStation)
                R.id.action_set_alarm -> StationActions.setAsAlarm(requireActivity(), currentStation)
                R.id.action_delete_stream_history -> trackHistoryRepository.deleteHistory()
            }
            true
        }

        dropDownMenu.show()
    }

    inner class LifecycleCallbacks : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

        override fun onActivityStarted(activity: Activity) {
            if (context == null) {
                return
            }
            tryPlayAtStart()
        }

        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    companion object {
        private const val REWIND_STEP_MS = 15000L
    }
}
