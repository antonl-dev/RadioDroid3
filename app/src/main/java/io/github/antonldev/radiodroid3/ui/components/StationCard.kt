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
import androidx.compose.runtime.LaunchedEffect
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
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.HapticHelper
import io.github.antonldev.radiodroid3.utils.ImageLoader

internal fun isStationOrVariantCurrent(
    currentStationUuid: String?,
    primary: DataRadioStation,
    variants: List<DataRadioStation>
): Boolean {
    if (currentStationUuid == null) return false
    return currentStationUuid == primary.stationUuid ||
        variants.any { it.stationUuid == currentStationUuid }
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
    val historyManager = app?.historyManager
    val favouriteFolders = app?.favouriteFolders
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context.applicationContext) }
    val useCircularIcons = remember(prefs) { prefs.getBoolean("circular_icons", false) }
    val shouldLoadIcons = remember(context) { Utils.shouldLoadIcons(context) }

    val currentStationUuid by PlayerServiceUtil.currentStationUuidFlow.collectAsState()
    val isCurrent = isStationOrVariantCurrent(currentStationUuid, station, variants)

    var infoExpanded by remember(station.stationUuid) { mutableStateOf(false) }
    var showCustomIconDialog by remember(station.stationUuid) { mutableStateOf(false) }
    var showFolderDialog by remember(station.stationUuid) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val favouriteUuids by favouriteManager?.stationUuidsFlow?.collectAsState()
        ?: remember { mutableStateOf(emptySet()) }
    val starred = isFavourite ?: (station.stationUuid in favouriteUuids)
    val displayStation = rememberDisplayStation(station, starred, favouriteManager)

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
                    if (HapticHelper.isMasterEnabled(context)) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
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
        StationRowCardBody(
            station = displayStation,
            activity = activity,
            isCurrent = isCurrent,
            starred = starred,
            infoExpanded = infoExpanded,
            shouldLoadIcons = shouldLoadIcons,
            useCircularIcons = useCircularIcons,
            animationsEnabled = animationsEnabled,
            canChangeIcon = starred && favouriteManager != null,
            variants = variants,
            onFavouriteToggled = onFavouriteToggled,
            onToggleInfo = { infoExpanded = !infoExpanded },
            onOpenCustomIcon = { showCustomIconDialog = true },
            onOpenFolder = if (starred && favouriteFolders != null) ({ showFolderDialog = true }) else null,
            onSelectVariant = onSelectVariant
        )
    }

    StationRowCardDialogs(
        stationUuid = displayStation.stationUuid,
        initialIconUrl = displayStation.iconUrl,
        showCustomIconDialog = showCustomIconDialog,
        showFolderDialog = showFolderDialog,
        favouriteManager = favouriteManager,
        historyManager = historyManager,
        favouriteFolders = favouriteFolders,
        onDismissCustomIcon = { showCustomIconDialog = false },
        onDismissFolder = { showFolderDialog = false }
    )
}

@Composable
private fun StationRowCardDialogs(
    stationUuid: String,
    initialIconUrl: String,
    showCustomIconDialog: Boolean,
    showFolderDialog: Boolean,
    favouriteManager: io.github.antonldev.radiodroid3.FavouriteManager?,
    historyManager: io.github.antonldev.radiodroid3.HistoryManager?,
    favouriteFolders: io.github.antonldev.radiodroid3.FavouriteFolders?,
    onDismissCustomIcon: () -> Unit,
    onDismissFolder: () -> Unit
) {
    if (showCustomIconDialog && favouriteManager != null) {
        CustomIconDialog(
            stationUuid = stationUuid,
            initialIconUrl = initialIconUrl,
            onDismiss = onDismissCustomIcon,
            onSave = { newIconUrl ->
                applyCustomStationIcon(
                    favouriteManager = favouriteManager,
                    stationUuid = stationUuid,
                    newIconUrl = newIconUrl,
                    historyManager = historyManager
                )
                onDismissCustomIcon()
            }
        )
    }

    if (showFolderDialog && favouriteFolders != null) {
        val foldersState by favouriteFolders.state.collectAsState()
        FolderAssignDialog(
            folders = foldersState.folders,
            currentFolder = foldersState.assignments[stationUuid],
            onDismiss = onDismissFolder,
            onAssign = { folder ->
                favouriteFolders.assignStation(stationUuid, folder)
                onDismissFolder()
            }
        )
    }
}

@Composable
private fun rememberDisplayStation(
    station: DataRadioStation,
    starred: Boolean,
    favouriteManager: io.github.antonldev.radiodroid3.FavouriteManager?
): DataRadioStation {
    val favouriteStations by favouriteManager?.stationsFlow?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) }
    return remember(station, starred, favouriteStations) {
        val favIconUrl = if (starred) {
            favouriteStations.firstOrNull { it.stationUuid == station.stationUuid }?.iconUrl
        } else {
            null
        }
        if (favIconUrl != null && favIconUrl != station.iconUrl) {
            station.copyWithIconUrl(favIconUrl)
        } else {
            station
        }
    }
}

@Composable
private fun StationRowCardBody(
    station: DataRadioStation,
    activity: FragmentActivity?,
    isCurrent: Boolean,
    starred: Boolean,
    infoExpanded: Boolean,
    shouldLoadIcons: Boolean,
    useCircularIcons: Boolean,
    animationsEnabled: Boolean,
    canChangeIcon: Boolean,
    variants: List<DataRadioStation>,
    onFavouriteToggled: (() -> Unit)?,
    onToggleInfo: () -> Unit,
    onOpenCustomIcon: () -> Unit,
    onOpenFolder: (() -> Unit)?,
    onSelectVariant: ((DataRadioStation) -> Unit)?
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StationRowHeaderContent(
                station = station,
                isCurrent = isCurrent,
                infoExpanded = infoExpanded,
                shouldLoadIcons = shouldLoadIcons,
                useCircularIcons = useCircularIcons,
                modifier = Modifier.weight(1f)
            )
            if (variants.size > 1 && onSelectVariant != null) {
                StationVariantsMenu(variants = variants, onSelectVariant = onSelectVariant)
            }
            StationOverflowMenu(
                station = station,
                activity = activity,
                starred = starred,
                infoExpanded = infoExpanded,
                canChangeIcon = canChangeIcon,
                onFavouriteToggled = onFavouriteToggled,
                onToggleInfo = onToggleInfo,
                onOpenCustomIcon = onOpenCustomIcon,
                onOpenFolder = onOpenFolder
            )
        }
        StationExpandableDetails(
            station = station,
            infoExpanded = infoExpanded,
            animationsEnabled = animationsEnabled,
            activity = activity
        )
    }
}

@Composable
private fun StationRowHeaderContent(
    station: DataRadioStation,
    isCurrent: Boolean,
    infoExpanded: Boolean,
    shouldLoadIcons: Boolean,
    useCircularIcons: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (shouldLoadIcons) {
        val iconShape = if (useCircularIcons) CircleShape else RoundedCornerShape(10.dp)
        StationArtworkBox(
            url = if (station.hasIcon()) station.iconUrl else null,
            modifier = Modifier
                .size(42.dp)
                .clip(iconShape),
            useThumbnail = true,
            enableReset = true
        )
    }

    Column(modifier = modifier) {
        Text(
            text = station.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            color = if (station.working) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.error
            },
            maxLines = if (infoExpanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis
        )
        val details = remember(station.stationUuid, station.country, station.bitrate, station.codec) {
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
}

@Composable
private fun StationVariantsMenu(
    variants: List<DataRadioStation>,
    onSelectVariant: (DataRadioStation) -> Unit
) {
    var variantsExpanded by remember { mutableStateOf(false) }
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
                    if (variant.bitrate > 0) append("${variant.bitrate} kbps") else append("Auto")
                    if (variant.codec.isNotBlank() && !variant.codec.equals("UNKNOWN", ignoreCase = true)) {
                        append(" • ${variant.codec}")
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

@Composable
private fun StationOverflowMenu(
    station: DataRadioStation,
    activity: FragmentActivity?,
    starred: Boolean,
    infoExpanded: Boolean,
    canChangeIcon: Boolean,
    onFavouriteToggled: (() -> Unit)?,
    onToggleInfo: () -> Unit,
    onOpenCustomIcon: () -> Unit,
    onOpenFolder: (() -> Unit)?
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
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
            val dismissAnd: (() -> Unit) -> () -> Unit = { action ->
                {
                    menuExpanded = false
                    action()
                }
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.context_menu_play_in_radiodroid)) },
                onClick = dismissAnd { StationActions.playInRadioDroid(context, station) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.context_menu_play_in_external_player)) },
                onClick = dismissAnd {
                    @Suppress("DEPRECATION")
                    PlayStationTask.playExternal(station, context).execute()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (starred) R.string.detail_unstar else R.string.detail_star)) },
                onClick = dismissAnd {
                    if (starred) {
                        StationActions.removeFromFavourites(context, null, station)
                    } else {
                        StationActions.markAsFavourite(context, station)
                    }
                    onFavouriteToggled?.invoke()
                }
            )
            if (canChangeIcon) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.context_menu_change_icon)) },
                    onClick = dismissAnd(onOpenCustomIcon)
                )
            }
            if (onOpenFolder != null) {
                DropdownMenuItem(
                    text = { Text("Move to folder") },
                    onClick = dismissAnd(onOpenFolder)
                )
            }
            if (activity != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.context_menu_add_alarm)) },
                    onClick = dismissAnd { StationActions.setAsAlarm(activity, station) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.context_menu_visit_homepage)) },
                    onClick = dismissAnd { StationActions.showWebLinks(activity, station) }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(stringResource(if (infoExpanded) R.string.station_info_hide else R.string.station_info_show))
                },
                onClick = dismissAnd(onToggleInfo)
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.context_menu_share)) },
                onClick = dismissAnd { StationActions.share(context, station) }
            )
        }
    }
}

@Composable
private fun StationExpandableDetails(
    station: DataRadioStation,
    infoExpanded: Boolean,
    animationsEnabled: Boolean,
    activity: FragmentActivity?
) {
    val openWebsiteAction: (() -> Unit)? = remember(activity, station.stationUuid, station.homePageUrl) {
        if (activity != null && station.homePageUrl.isNotBlank()) {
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
            StationExpandedDetails(station = station, onOpenWebsite = openWebsiteAction)
        }
    } else if (infoExpanded) {
        StationExpandedDetails(station = station, onOpenWebsite = openWebsiteAction)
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
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart ||
            dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd
        ) {
            // Reset before onDismiss() removes the item so rememberSaveable restores Settled on Undo.
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            onDismiss()
        }
    }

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
