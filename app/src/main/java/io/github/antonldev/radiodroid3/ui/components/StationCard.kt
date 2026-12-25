package io.github.antonldev.radiodroid3.ui.components

import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayStationTask
import io.github.antonldev.radiodroid3.service.PlayerEvents
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.ImageLoader

internal fun isStationOrVariantCurrent(
    currentStationUuid: String?,
    primary: DataRadioStation,
    variants: List<DataRadioStation>
): Boolean {
    if (currentStationUuid == null) return false
    return currentStationUuid == primary.StationUuid ||
        variants.any { it.StationUuid == currentStationUuid }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StationRowCard(
    station: DataRadioStation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavourite: Boolean? = null,
    onFavouriteToggled: (() -> Unit)? = null,
    variants: List<DataRadioStation> = emptyList(),
    onSelectVariant: ((DataRadioStation) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val app = context.applicationContext as? RadioDroidApp
    val favouriteManager = app?.favouriteManager
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context.applicationContext) }
    val useCircularIcons = remember(prefs) { prefs.getBoolean("circular_icons", false) }
    val shouldLoadIcons = remember(context) { Utils.shouldLoadIcons(context) }

    val currentStationUuid by PlayerServiceUtil.currentStationUuidFlow.collectAsState()
    val isCurrent = isStationOrVariantCurrent(currentStationUuid, station, variants)

    var menuExpanded by remember { mutableStateOf(false) }
    var variantsExpanded by remember { mutableStateOf(false) }
    var infoExpanded by remember(station.StationUuid) { mutableStateOf(false) }
    var showCustomIconDialog by remember(station.StationUuid) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val favouriteUuids by favouriteManager?.stationUuidsFlow?.collectAsState()
        ?: remember { mutableStateOf(emptySet()) }
    val starred = isFavourite ?: (station.StationUuid in favouriteUuids)

    val isLowMemory = remember(context) { DevicePerformance.isLowMemoryDevice(context) }
    val animationsEnabled = remember(context) { DevicePerformance.isFadeEnabled(context) }
    val cardElevation = if (isLowMemory) {
        CardDefaults.elevatedCardElevation(defaultElevation = 0.dp)
    } else {
        CardDefaults.elevatedCardElevation()
    }

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    infoExpanded = !infoExpanded
                }
            ),
        shape = RoundedCornerShape(16.dp),
        elevation = cardElevation,
        colors = if (isCurrent) {
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        } else {
            CardDefaults.elevatedCardColors()
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (shouldLoadIcons) {
                    val iconShape = if (useCircularIcons) CircleShape else RoundedCornerShape(10.dp)
                    StationArtworkBox(
                        url = if (station.hasIcon()) station.IconUrl else null,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(iconShape),
                        useThumbnail = true,
                        enableReset = true
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = station.Name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = if (station.Working) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = if (infoExpanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val details = remember(station.StationUuid, station.Country, station.Bitrate, station.Codec) {
                        station.getShortDetails(context)
                    }
                    if (details.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (infoExpanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

            if (variants.size > 1 && onSelectVariant != null) {
                Box {
                    Surface(
                        onClick = { variantsExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${variants.size}×",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = variantsExpanded,
                        onDismissRequest = { variantsExpanded = false }
                    ) {
                        variants.forEach { variant ->
                            val label = buildString {
                                if (variant.Bitrate > 0) append("${variant.Bitrate} kbps") else append("Auto")
                                if (variant.Codec.isNotBlank() && !variant.Codec.equals("UNKNOWN", ignoreCase = true)) {
                                    append(" • ${variant.Codec}")
                                }
                            }
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    variantsExpanded = false
                                    onSelectVariant(variant)
                                }
                            )
                        }
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert_black_24dp),
                        contentDescription = stringResource(R.string.image_button_more),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.context_menu_play_in_radiodroid)) },
                        onClick = {
                            menuExpanded = false
                            StationActions.playInRadioDroid(context, station)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.context_menu_play_in_external_player)) },
                        onClick = {
                            menuExpanded = false
                            @Suppress("DEPRECATION")
                            PlayStationTask.playExternal(station, context).execute()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (starred) R.string.detail_unstar else R.string.detail_star
                                )
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            if (starred) {
                                StationActions.removeFromFavourites(context, null, station)
                            } else {
                                StationActions.markAsFavourite(context, station)
                            }
                            onFavouriteToggled?.invoke()
                        }
                    )
                    if (starred && favouriteManager != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.context_menu_change_icon)) },
                            onClick = {
                                menuExpanded = false
                                showCustomIconDialog = true
                            }
                        )
                    }
                    if (activity != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.context_menu_add_alarm)) },
                            onClick = {
                                menuExpanded = false
                                StationActions.setAsAlarm(activity, station)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.context_menu_visit_homepage)) },
                            onClick = {
                                menuExpanded = false
                                StationActions.showWebLinks(activity, station)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (infoExpanded) R.string.station_info_hide else R.string.station_info_show
                                )
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            infoExpanded = !infoExpanded
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.context_menu_share)) },
                        onClick = {
                            menuExpanded = false
                            StationActions.share(context, station)
                        }
                    )
                }
            }
        }

            val openWebsiteAction: (() -> Unit)? = remember(activity, station.StationUuid, station.HomePageUrl) {
                if (activity != null && station.HomePageUrl.isNotBlank()) {
                    { StationActions.showWebLinks(activity, station) }
                } else {
                    null
                }
            }
            if (animationsEnabled) {
                AnimatedVisibility(
                    visible = infoExpanded,
                    enter = fadeIn(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                        expandVertically(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)),
                    exit = fadeOut(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)) +
                        shrinkVertically(animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing))
                ) {
                    StationExpandedDetails(
                        station = station,
                        onOpenWebsite = openWebsiteAction
                    )
                }
            } else if (infoExpanded) {
                StationExpandedDetails(
                    station = station,
                    onOpenWebsite = openWebsiteAction
                )
            }
        }
    }

    if (showCustomIconDialog && favouriteManager != null) {
        CustomIconDialog(
            stationUuid = station.StationUuid,
            initialIconUrl = station.IconUrl,
            onDismiss = { showCustomIconDialog = false },
            onSave = { newIconUrl ->
                favouriteManager.updateStationIcon(station.StationUuid, newIconUrl)
                val playingStation = PlayerServiceUtil.getCurrentStation()
                if (playingStation?.StationUuid == station.StationUuid) {
                    playingStation.IconUrl = newIconUrl
                    PlayerEvents.notifyMetaUpdate()
                }
                showCustomIconDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableStationRowCard(
    station: DataRadioStation,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isFavourite: Boolean? = null,
    onFavouriteToggled: (() -> Unit)? = null
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                onDismiss()
                true
            } else {
                false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_black_24dp),
                        contentDescription = stringResource(R.string.image_button_delete),
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    ) {
        StationRowCard(
            station = station,
            onClick = onClick,
            isFavourite = isFavourite,
            onFavouriteToggled = onFavouriteToggled
        )
    }
}
