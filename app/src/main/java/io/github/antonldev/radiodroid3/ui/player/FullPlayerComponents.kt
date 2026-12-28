package io.github.antonldev.radiodroid3.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.CountryFlagsLoader
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper
import io.github.antonldev.radiodroid3.ui.components.StationArtworkBox
import io.github.antonldev.radiodroid3.ui.components.showMaterialConfirmDialog
import io.github.antonldev.radiodroid3.ui.driving.DrivingModeActivity
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FullPlayerTopPager(
    state: FullPlayerUiState,
    topPagerState: PagerState,
    onTagClick: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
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
            FullPlayerArtPage(artUrl = state.artUrl, forceFreshArt = state.forceFreshArt)
        } else {
            FullPlayerInfoPage(
                countryCode = state.countryCode,
                stationDescription = state.stationDescription,
                tags = state.tags,
                onTagClick = onTagClick
            )
        }
    }
}

@Composable
private fun FullPlayerArtPage(artUrl: String?, forceFreshArt: Boolean) {
    ElevatedCard(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            StationArtworkBox(
                url = artUrl,
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(14.dp)),
                useThumbnail = false,
                forceFresh = forceFreshArt,
                defaultScaleType = ImageView.ScaleType.FIT_CENTER
            )
        }
    }
}

private const val MAX_INFO_TAGS = 8

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullPlayerInfoPage(
    countryCode: String?,
    stationDescription: String,
    tags: List<String>,
    onTagClick: (String) -> Unit
) {
    val context = LocalContext.current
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
                val flag = remember(countryCode) {
                    CountryFlagsLoader.instance.getFlag(context, countryCode)
                }
                if (flag != null) {
                    AndroidView(
                        modifier = Modifier.size(24.dp),
                        factory = { ImageView(it) },
                        update = { it.setImageDrawable(flag) }
                    )
                }
                Text(
                    text = stationDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tags.take(MAX_INFO_TAGS).forEach { tag ->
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

@Composable
internal fun FullPlayerPlaybackControls(
    state: FullPlayerUiState,
    onPrev: () -> Unit,
    onRewind: () -> Unit,
    onPlayPause: () -> Unit,
    onRecord: () -> Unit,
    onNext: () -> Unit,
    onToggleFavourite: () -> Unit
) {
    val view = LocalView.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(onClick = {
            HapticHelper.performClick(view, HapticCategory.PLAYER)
            onPrev()
        }) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous_24dp),
                contentDescription = stringResource(R.string.description_btn_skip_to_previous)
            )
        }

        if (state.showRewind) {
            FullPlayerRewindButton(isBehindLive = state.isBehindLive, onRewind = onRewind)
        }

        FilledIconButton(
            onClick = {
                HapticHelper.performClick(view, HapticCategory.PLAYER)
                onPlayPause()
            },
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

        FullPlayerRecordButton(
            isPlaying = state.isPlaying,
            isRecording = state.isRecording,
            storagePermissionsDenied = state.storagePermissionsDenied,
            onRecord = onRecord
        )

        FilledTonalIconButton(onClick = {
            HapticHelper.performClick(view, HapticCategory.PLAYER)
            onNext()
        }) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next_24dp),
                contentDescription = stringResource(R.string.description_btn_skip_to_next)
            )
        }

        IconButton(onClick = {
            HapticHelper.performTick(view, HapticCategory.FAVORITE)
            onToggleFavourite()
        }) {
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
}

@Composable
private fun FullPlayerRewindButton(isBehindLive: Boolean, onRewind: () -> Unit) {
    FilledTonalIconButton(
        onClick = onRewind,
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
private fun FullPlayerRecordButton(
    isPlaying: Boolean,
    isRecording: Boolean,
    storagePermissionsDenied: Boolean,
    onRecord: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onRecord,
        enabled = isPlaying,
        colors = if (isRecording) {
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
                if (isRecording) R.drawable.ic_stop_recording else R.drawable.ic_start_recording
            ),
            contentDescription = stringResource(
                when {
                    isRecording -> R.string.detail_stop
                    !storagePermissionsDenied -> R.string.image_button_record
                    else -> R.string.image_button_record_request_permission
                }
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FullPlayerActionChips(
    title: String,
    onOpenEqualizer: () -> Unit,
    onOpenSearchPicker: (String) -> Unit
) {
    val context = LocalContext.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        AssistChip(
            onClick = onOpenEqualizer,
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
        if (title.isNotBlank()) {
            AssistChip(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Track Info", title))
                    Toast.makeText(context, "Copied: $title", Toast.LENGTH_SHORT).show()
                },
                label = { Text("Copy track") }
            )
            MusicSearchChip(title = title, onOpenSearchPicker = onOpenSearchPicker)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MusicSearchChip(
    title: String,
    onOpenSearchPicker: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        PreferenceManager.getDefaultSharedPreferences(context)
    }
    var selectedProviderId by remember(prefs) {
        mutableStateOf(prefs.getString("music_search_provider", "ask"))
    }
    DisposableEffect(prefs) {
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
                    openMusicSearch(context, title, resolvedProvider.first.id)
                },
                onLongClick = {
                    showMaterialConfirmDialog(
                        context = context,
                        title = "Change music search app?",
                        message = "Currently using ${resolvedProvider.first.label}. " +
                            "Choose another app?",
                        confirmText = "Change",
                        cancelText = cancelLabel
                    ) {
                        onOpenSearchPicker(title)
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
