package io.github.antonldev.radiodroid3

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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import io.github.antonldev.radiodroid3.history.TrackHistoryRepository
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.service.PauseReason
import io.github.antonldev.radiodroid3.service.PlayerEvents
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.ui.components.StationArtworkBox
import io.github.antonldev.radiodroid3.ui.components.rememberShimmerBrush
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper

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
        val isBuffering: Boolean = false,
        val showRewind: Boolean = false,
        val isBehindLive: Boolean = false,
        val role: Role = Role.PLAYER,
        val shouldLoadIcons: Boolean = true,
        val useCircularIcons: Boolean = false
    )

    private val uiState = MutableStateFlow(MiniPlayerUiState())
    private lateinit var trackHistoryRepository: TrackHistoryRepository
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

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    PlayerEvents.stateChanges.collect { fullUpdate() }
                }
                launch {
                    PlayerEvents.metaUpdates.collect { fullUpdate() }
                }
                launch {
                    PlayerEvents.serviceBound.collect { tryPlayAtStart() }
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
                        isBuffering = state.isBuffering,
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
                            }, PLAY_STATE_REFRESH_DELAY_MS)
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
        fullUpdate()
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
                    sharedPreferences.getString("auto_off_timeout", DEFAULT_AUTO_OFF_MINUTES.toString())?.toInt()
                        ?: DEFAULT_AUTO_OFF_MINUTES
                } catch (_: Exception) {
                    DEFAULT_AUTO_OFF_MINUTES
                }
                PlayerServiceUtil.addTimer(timeout * SECONDS_PER_MINUTE)
            }
            playLastFromHistory()
        }
    }

    private fun fullUpdate() {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx.applicationContext)
        val prefRewind = prefs.getBoolean("show_rewind_in_mini_player", false)
        val isPlaying = PlayerServiceUtil.isPlaying()
        val isBuffering = PlayerServiceUtil.getPlayerState() == PlayState.PrePlaying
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
                stationName = station?.name ?: "",
                streamTitle = liveInfo.title,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                showRewind = showRewind,
                isBehindLive = behindLive,
                role = role,
                shouldLoadIcons = Utils.shouldLoadIcons(ctx),
                useCircularIcons = prefs.getBoolean("circular_icons", false)
            )
        }
    }

    inner class LifecycleCallbacks : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            // No-op
        }

        override fun onActivityStarted(activity: Activity) {
            if (context == null) return
            tryPlayAtStart()
        }

        override fun onActivityResumed(activity: Activity) {
            // No-op
        }
        override fun onActivityPaused(activity: Activity) {
            // No-op
        }
        override fun onActivityStopped(activity: Activity) {
            // No-op
        }
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
            // No-op
        }
        override fun onActivityDestroyed(activity: Activity) {
            // No-op
        }
    }

    companion object {
        private const val REWIND_STEP_MS = 15000L
        private const val PLAY_STATE_REFRESH_DELAY_MS = 200L
        private const val DEFAULT_AUTO_OFF_MINUTES = 10
        private const val SECONDS_PER_MINUTE = 60
    }
}

@Composable
private fun MiniPlayerBar(
    station: DataRadioStation?,
    stationName: String,
    streamTitle: String,
    isPlaying: Boolean,
    isBuffering: Boolean,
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
    val shimmerEnabled = remember(context) { DevicePerformance.isShimmerEnabled(context) }
    val fadeEnabled = remember(context) { DevicePerformance.isFadeEnabled(context) }
    val shimmerBrush = if (shimmerEnabled && isBuffering) {
        rememberShimmerBrush(
            baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
        )
    } else {
        null
    }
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
                    MiniPlayerArtwork(station = station, useCircularIcons = useCircularIcons)
                }

                MiniPlayerTitleColumn(
                    stationName = stationName,
                    streamTitle = streamTitle,
                    role = role,
                    shimmerBrush = shimmerBrush,
                    fadeEnabled = fadeEnabled,
                    modifier = Modifier.weight(1f)
                )

                if (showRewind) {
                    MiniPlayerRewindButton(isBehindLive = isBehindLive, onRewindClick = onRewindClick)
                }

                if (role == FragmentPlayerSmall.Role.PLAYER) {
                    val view = LocalView.current
                    FilledTonalIconButton(onClick = {
                        HapticHelper.performClick(view, HapticCategory.PLAYER)
                        onPlayPause()
                    }) {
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
                    MiniPlayerHeaderActions(
                        station = station,
                        menuExpanded = menuExpanded,
                        onMenuExpandedChange = { menuExpanded = it },
                        onToggleExpand = onToggleExpand,
                        onShowHomepage = onShowHomepage,
                        onShare = onShare,
                        onSetAlarm = onSetAlarm,
                        onDeleteHistory = onDeleteHistory
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerArtwork(station: DataRadioStation?, useCircularIcons: Boolean) {
    val shape = if (useCircularIcons) CircleShape else RoundedCornerShape(10.dp)
    StationArtworkBox(
        url = if (station != null && station.hasIcon()) station.iconUrl else null,
        modifier = Modifier
            .size(40.dp)
            .clip(shape),
        useThumbnail = true,
        fallbackBackground = if (useCircularIcons) {
            Color.Black
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    )
}

@Composable
private fun MiniPlayerTitleColumn(
    stationName: String,
    streamTitle: String,
    role: FragmentPlayerSmall.Role,
    shimmerBrush: androidx.compose.ui.graphics.Brush?,
    fadeEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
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
        if (role == FragmentPlayerSmall.Role.PLAYER) {
            val subtitleTarget = when {
                streamTitle.isNotEmpty() -> streamTitle
                shimmerBrush != null -> "__shimmer__"
                else -> ""
            }
            Crossfade(
                targetState = subtitleTarget,
                animationSpec = tween(durationMillis = if (fadeEnabled) 220 else 1),
                label = "miniSubtitleFade"
            ) { target ->
                when {
                    target == "__shimmer__" && shimmerBrush != null -> {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .width(120.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(shimmerBrush)
                        )
                    }
                    target.isNotEmpty() -> {
                        Text(
                            text = target,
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
}

@Composable
private fun MiniPlayerRewindButton(isBehindLive: Boolean, onRewindClick: () -> Unit) {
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

@Composable
private fun MiniPlayerHeaderActions(
    station: DataRadioStation?,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onToggleExpand: () -> Unit,
    onShowHomepage: (DataRadioStation) -> Unit,
    onShare: (DataRadioStation) -> Unit,
    onSetAlarm: (DataRadioStation) -> Unit,
    onDeleteHistory: () -> Unit
) {
    val context = LocalContext.current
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
                onMenuExpandedChange(true)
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
                onDismissRequest = { onMenuExpandedChange(false) }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_station_visit_website)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onShowHomepage(current)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.detail_share)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onShare(current)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_alarm)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onSetAlarm(current)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete_history)) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onDeleteHistory()
                    }
                )
            }
        }
    }
}
