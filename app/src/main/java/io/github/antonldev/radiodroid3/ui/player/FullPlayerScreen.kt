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
            FullPlayerHeaderAndStats(
                state = state,
                topPagerState = topPagerState,
                shimmerBrush = shimmerBrush,
                fadeEnabled = fadeEnabled,
                onTagClick = onTagClick
            )

            FullPlayerPlaybackControls(
                state = state,
                onPrev = onPrev,
                onRewind = onRewind,
                onPlayPause = onPlayPause,
                onRecord = onRecord,
                onNext = onNext,
                onToggleFavourite = onToggleFavourite
            )

            FullPlayerActionChips(
                title = state.title,
                onOpenEqualizer = { showEqualizer = true },
                onOpenSearchPicker = { searchPickerQuery = it }
            )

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

            FullPlayerBottomPager(
                state = state,
                bottomPagerState = bottomPagerState,
                onOpenRecording = onOpenRecording
            )
        }
    }
}

private const val NETWORK_STAT_CHIP_WEIGHT = 1.4f

@Composable
private fun FullPlayerHeaderAndStats(
    state: FullPlayerUiState,
    topPagerState: androidx.compose.foundation.pager.PagerState,
    shimmerBrush: androidx.compose.ui.graphics.Brush?,
    fadeEnabled: Boolean,
    onTagClick: (String) -> Unit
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

    FullPlayerTopPager(state = state, topPagerState = topPagerState, onTagClick = onTagClick)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatChip(label = state.timePlayed, modifier = Modifier.weight(1f))
        if (state.networkUsage.isNotEmpty()) {
            StatChip(label = state.networkUsage, modifier = Modifier.weight(NETWORK_STAT_CHIP_WEIGHT))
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
}

@Composable
private fun FullPlayerBottomPager(
    state: FullPlayerUiState,
    bottomPagerState: androidx.compose.foundation.pager.PagerState,
    onOpenRecording: (DataRecording) -> Unit
) {
    val scope = rememberCoroutineScope()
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
