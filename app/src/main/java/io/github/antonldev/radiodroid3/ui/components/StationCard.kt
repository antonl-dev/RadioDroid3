package io.github.antonldev.radiodroid3.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.ImageView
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.players.PlayStationTask
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.StationActions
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

    var currentStationUuid by remember {
        mutableStateOf(PlayerServiceUtil.getCurrentStation()?.StationUuid)
    }
    DisposableEffect(context) {
        val lbm = LocalBroadcastManager.getInstance(context)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                currentStationUuid = PlayerServiceUtil.getCurrentStation()?.StationUuid
            }
        }
        val filter = IntentFilter().apply {
            addAction(PlayerService.PLAYER_SERVICE_META_UPDATE)
            addAction(PlayerService.PLAYER_SERVICE_STATE_CHANGE)
        }
        lbm.registerReceiver(receiver, filter)
        onDispose { lbm.unregisterReceiver(receiver) }
    }
    val isCurrent = isStationOrVariantCurrent(currentStationUuid, station, variants)

    var menuExpanded by remember { mutableStateOf(false) }
    var variantsExpanded by remember { mutableStateOf(false) }
    val favouriteUuids by favouriteManager?.stationUuidsFlow?.collectAsState()
        ?: remember { mutableStateOf(emptySet()) }
    val starred = isFavourite ?: (station.StationUuid in favouriteUuids)

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = if (isCurrent) {
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        } else {
            CardDefaults.elevatedCardColors()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (shouldLoadIcons) {
                val iconShape = if (useCircularIcons) CircleShape else RoundedCornerShape(12.dp)
                AndroidView(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(iconShape),
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                        }
                    },
                    update = { iv ->
                        if (station.hasIcon()) {
                            ImageLoader.loadImage(context, station.IconUrl, iv)
                        } else {
                            iv.setImageResource(R.drawable.ic_launcher)
                        }
                    }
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
                    maxLines = 1,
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
                        maxLines = 1,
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
                        text = { Text(stringResource(R.string.context_menu_share)) },
                        onClick = {
                            menuExpanded = false
                            StationActions.share(context, station)
                        }
                    )
                }
            }
        }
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
