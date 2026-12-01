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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import net.programmierecke.radiodroid2.history.TrackHistoryRepository
import net.programmierecke.radiodroid2.service.PauseReason
import net.programmierecke.radiodroid2.service.PlayerService
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.station.StationActions
import net.programmierecke.radiodroid2.ui.theme.RadioDroidTheme

class FragmentPlayerSmall : Fragment() {
    enum class Role {
        HEADER,
        PLAYER
    }

    fun interface Callback {
        fun onToggle()
    }

    private data class MiniPlayerUiState(
        val station: DataRadioStation? = null,
        val stationName: String = "",
        val streamTitle: String = "",
        val isPlaying: Boolean = false,
        val showRewind: Boolean = false,
        val isBehindLive: Boolean = false,
        val role: Role = Role.PLAYER,
        val shouldLoadIcons: Boolean = true,
        val useCircularIcons: Boolean = false
    )

    private val uiState = MutableStateFlow(MiniPlayerUiState())
    private lateinit var trackHistoryRepository: TrackHistoryRepository
    private lateinit var updateUIReceiver: BroadcastReceiver
    private var callback: Callback? = null
    private var role = Role.PLAYER
    private var firstPlayAttempted = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val radioDroidApp = requireActivity().application as RadioDroidApp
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

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state by uiState.collectAsStateWithLifecycle()
                    MiniPlayerBar(
                        station = state.station,
                        stationName = state.stationName,
                        streamTitle = state.streamTitle,
                        isPlaying = state.isPlaying,
                        showRewind = state.showRewind,
                        isBehindLive = state.isBehindLive,
                        role = state.role,
                        shouldLoadIcons = state.shouldLoadIcons,
                        useCircularIcons = state.useCircularIcons,
                        onToggleExpand = { callback?.onToggle() },
                        onPlayPause = {
                            if (PlayerServiceUtil.isPlaying()) {
                                if (PlayerServiceUtil.isRecording()) {
                                    PlayerServiceUtil.stopRecording()
                                }
                                PlayerServiceUtil.pause(PauseReason.USER)
                            } else {
                                playLastFromHistory()
                            }
                        },
                        onRewindClick = {
                            if (PlayerServiceUtil.isBehindLive()) {
                                PlayerServiceUtil.seekToLive()
                            } else {
                                PlayerServiceUtil.seekBackward(REWIND_STEP_MS)
                            }
                            Handler(Looper.getMainLooper()).postDelayed({
                                if (isAdded) fullUpdate()
                            }, 200)
                        },
                        onShowHomepage = { station ->
                            StationActions.showWebLinks(requireActivity(), station)
                        },
                        onShare = { station ->
                            StationActions.share(requireContext(), station)
                        },
                        onSetAlarm = { station ->
                            StationActions.setAsAlarm(requireActivity(), station)
                        },
                        onDeleteHistory = {
                            trackHistoryRepository.deleteHistory()
                        }
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().application.registerActivityLifecycleCallbacks(LifecycleCallbacks())
        tryPlayAtStart()
        fullUpdate()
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
        uiState.update { it.copy(role = role) }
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

    private fun fullUpdate() {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx.applicationContext)
        val prefRewind = prefs.getBoolean("show_rewind_in_mini_player", false)
        val isPlaying = PlayerServiceUtil.isPlaying()
        val showRewind = prefRewind &&
            isPlaying &&
            !Utils.isRunningOnTV(ctx) &&
            PlayerServiceUtil.canSeekBackward()
        val behindLive = if (showRewind) PlayerServiceUtil.isBehindLive() else false

        val station = Utils.getCurrentOrLastStation(ctx)
        val liveInfo = PlayerServiceUtil.getMetadataLive()

        uiState.update {
            it.copy(
                station = station,
                stationName = station?.Name ?: "",
                streamTitle = liveInfo.title,
                isPlaying = isPlaying,
                showRewind = showRewind,
                isBehindLive = behindLive,
                role = role,
                shouldLoadIcons = Utils.shouldLoadIcons(ctx),
                useCircularIcons = prefs.getBoolean("circular_icons", false)
            )
        }
    }

    inner class LifecycleCallbacks : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

        override fun onActivityStarted(activity: Activity) {
            if (context == null) return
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

@Composable
private fun MiniPlayerBar(
    station: DataRadioStation?,
    stationName: String,
    streamTitle: String,
    isPlaying: Boolean,
    showRewind: Boolean,
    isBehindLive: Boolean,
    role: FragmentPlayerSmall.Role,
    shouldLoadIcons: Boolean,
    useCircularIcons: Boolean,
    onToggleExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onRewindClick: () -> Unit,
    onShowHomepage: (DataRadioStation) -> Unit,
    onShare: (DataRadioStation) -> Unit,
    onSetAlarm: (DataRadioStation) -> Unit,
    onDeleteHistory: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onToggleExpand),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (shouldLoadIcons) {
                    val shape = if (useCircularIcons) CircleShape else RoundedCornerShape(10.dp)
                    AndroidView(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(shape)
                            .let { mod ->
                                if (useCircularIcons) mod.background(Color.Black) else mod
                            },
                        factory = { ctx ->
                            ImageView(ctx).apply {
                                scaleType = ImageView.ScaleType.CENTER_CROP
                            }
                        },
                        update = { iv ->
                            if (station != null && station.hasIcon()) {
                                PlayerServiceUtil.getStationIcon(iv, station.IconUrl)
                            } else {
                                iv.setImageResource(R.drawable.ic_launcher)
                            }
                        }
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = stationName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (role == FragmentPlayerSmall.Role.PLAYER && streamTitle.isNotEmpty()) {
                        Text(
                            text = streamTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (showRewind) {
                    FilledTonalIconButton(
                        onClick = onRewindClick,
                        colors = if (isBehindLive) {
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
                                if (isBehindLive) R.string.description_btn_go_live else R.string.description_btn_rewind
                            )
                        )
                    }
                }

                if (role == FragmentPlayerSmall.Role.PLAYER) {
                    FilledTonalIconButton(onClick = onPlayPause) {
                        Icon(
                            painter = painterResource(
                                if (isPlaying) R.drawable.ic_pause_circle else R.drawable.ic_play_circle
                            ),
                            contentDescription = stringResource(
                                if (isPlaying) R.string.detail_pause else R.string.detail_play
                            ),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                } else {
                    IconButton(onClick = onToggleExpand) {
                        Icon(
                            painter = painterResource(R.drawable.ic_expand_more_black_24dp),
                            contentDescription = "Collapse",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = {
                            if (Utils.getCurrentOrLastStation(context) != null) {
                                menuExpanded = true
                            }
                        }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_more_vert_black_24dp),
                                contentDescription = stringResource(R.string.image_button_more),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val current = station ?: Utils.getCurrentOrLastStation(context)
                        if (current != null) {
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_station_visit_website)) },
                                    onClick = {
                                        menuExpanded = false
                                        onShowHomepage(current)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.detail_share)) },
                                    onClick = {
                                        menuExpanded = false
                                        onShare(current)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_alarm)) },
                                    onClick = {
                                        menuExpanded = false
                                        onSetAlarm(current)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_delete_history)) },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteHistory()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
