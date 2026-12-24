package io.github.antonldev.radiodroid3.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.preference.PreferenceManager
import kotlinx.coroutines.launch
import io.github.antonldev.radiodroid3.CountryFlagsLoader
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.history.TrackHistoryEntry
import io.github.antonldev.radiodroid3.history.TrackHistoryExporter
import io.github.antonldev.radiodroid3.recording.DataRecording
import io.github.antonldev.radiodroid3.ui.components.EmptyStateView
import io.github.antonldev.radiodroid3.ui.components.StationArtworkBox
import io.github.antonldev.radiodroid3.ui.components.rememberShimmerBrush
import io.github.antonldev.radiodroid3.ui.driving.DrivingModeActivity
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.ImageLoader

internal data class FullPlayerUiState(
    val currentStationUuid: String? = null,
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
    val isBuffering: Boolean = false,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FullPlayerScreen(
    state: FullPlayerUiState,
    scrollState: ScrollState,
    requestedBottomTab: Int,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onRewind: () -> Unit,
    onRecord: () -> Unit,
    onToggleFavourite: () -> Unit,
    onOpenRecording: (DataRecording) -> Unit,
    onTagClick: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val shimmerEnabled = remember(context) { DevicePerformance.isShimmerEnabled(context) }
    val fadeEnabled = remember(context) { DevicePerformance.isFadeEnabled(context) }
    val shimmerBrush = if (shimmerEnabled && state.isBuffering) {
        rememberShimmerBrush(
            baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            highlightColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
        )
    } else {
        null
    }
    val scope = rememberCoroutineScope()
    val topPagerState = rememberPagerState(pageCount = { 2 })
    val bottomPagerState = rememberPagerState(initialPage = requestedBottomTab, pageCount = { 2 })
    var showEqualizer by remember { mutableStateOf(false) }
    var searchPickerQuery by remember { mutableStateOf<String?>(null) }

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
            AnimatedVisibility(
                visible = shimmerBrush != null,
                enter = fadeIn(tween(durationMillis = if (fadeEnabled) 180 else 1)),
                exit = fadeOut(tween(durationMillis = if (fadeEnabled) 220 else 1))
            ) {
                if (shimmerBrush != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 80.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                }
            }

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
                    .height(128.dp)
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
                            StationArtworkBox(
                                url = state.artUrl,
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                                useThumbnail = false,
                                forceFresh = state.forceFreshArt,
                                defaultScaleType = ImageView.ScaleType.FIT_CENTER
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
                                            onClick = { onTagClick(tag) },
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
                                if (state.isBehindLive) {
                                    R.string.description_btn_go_live
                                } else {
                                    R.string.description_btn_rewind
                                }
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

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = { showEqualizer = true },
                    label = { Text(stringResource(R.string.settings_equalizer)) }
                )
                AssistChip(
                    onClick = { DrivingModeActivity.launch(context) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_directions_car_24dp),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.action_driving_mode)) }
                )
                if (state.title.isNotBlank()) {
                    AssistChip(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText("Track Info", state.title)
                            )
                            Toast.makeText(context, "Copied: ${state.title}", Toast.LENGTH_SHORT).show()
                        },
                        label = { Text("Copy track") }
                    )
                    val prefs = remember(context) {
                        PreferenceManager.getDefaultSharedPreferences(context)
                    }
                    var selectedProviderId by remember(prefs) {
                        mutableStateOf(prefs.getString("music_search_provider", "ask"))
                    }
                    androidx.compose.runtime.DisposableEffect(prefs) {
                        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                            if (key == "music_search_provider") {
                                selectedProviderId = prefs.getString("music_search_provider", "ask")
                            }
                        }
                        prefs.registerOnSharedPreferenceChangeListener(listener)
                        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
                    }
                    val resolvedProvider = remember(context, selectedProviderId) {
                        resolveDefaultMusicProvider(context, selectedProviderId)
                    }
                    val cancelLabel = stringResource(android.R.string.cancel)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .height(32.dp)
                            .combinedClickable(
                                onClick = {
                                    openMusicSearch(context, state.title, resolvedProvider.first.id)
                                },
                                onLongClick = {
                                    io.github.antonldev.radiodroid3.ui.components.showMaterialConfirmDialog(
                                        context = context,
                                        title = "Change music search app?",
                                        message = "Currently using ${resolvedProvider.first.label}. " +
                                            "Choose another app?",
                                        confirmText = "Change",
                                        cancelText = cancelLabel
                                    ) {
                                        searchPickerQuery = state.title
                                    }
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val iconDrawable = resolvedProvider.second
                            if (iconDrawable != null) {
                                AndroidView(
                                    modifier = Modifier.size(18.dp),
                                    factory = { ctx ->
                                        ImageView(ctx).apply {
                                            scaleType = ImageView.ScaleType.FIT_CENTER
                                        }
                                    },
                                    update = { iv -> iv.setImageDrawable(iconDrawable) }
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search_24dp),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = resolvedProvider.first.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (showEqualizer) {
                EqualizerBottomSheet(onDismiss = { showEqualizer = false })
            }

            searchPickerQuery?.let { query ->
                MusicSearchPickerDialog(
                    query = query,
                    onDismiss = { searchPickerQuery = null },
                    onSelect = { provider, setAsDefault ->
                        if (setAsDefault) {
                            PreferenceManager.getDefaultSharedPreferences(context)
                                .edit()
                                .putString("music_search_provider", provider.id)
                                .apply()
                        }
                        searchPickerQuery = null
                        openMusicSearch(context, query, provider.id)
                    }
                )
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
                    PlayerHistoryTab(
                        historyEntries = state.historyEntries,
                        currentStationUuid = state.currentStationUuid,
                        onExportCsv = { TrackHistoryExporter.toCsv(it) }
                    )
                } else {
                    PlayerRecordingsTab(
                        recordings = state.recordings,
                        onOpenRecording = onOpenRecording
                    )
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
