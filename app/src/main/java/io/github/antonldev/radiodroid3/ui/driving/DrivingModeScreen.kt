package io.github.antonldev.radiodroid3.ui.driving

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.ui.components.StationArtworkBox

private const val PLAY_BUTTON_WEIGHT = 1.4f
private const val SIDE_BUTTON_WEIGHT = 1f

internal data class DrivingModeUiState(
    val station: DataRadioStation? = null,
    val trackTitle: String = "",
    val isPlaying: Boolean = false,
    val isFavourite: Boolean = false,
    val favourites: List<DataRadioStation> = emptyList()
)

@Composable
internal fun DrivingModeScreen(
    state: DrivingModeUiState,
    onExit: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSelectFavourite: (DataRadioStation) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            DrivingTopBar(
                isFavourite = state.isFavourite,
                hasStation = state.station != null,
                onToggleFavourite = onToggleFavourite,
                onExit = onExit
            )

            DrivingHeroCard(
                station = state.station,
                trackTitle = state.trackTitle
            )

            DrivingTransportRow(
                isPlaying = state.isPlaying,
                hasStation = state.station != null,
                onPrev = onPrev,
                onPlayPause = onPlayPause,
                onNext = onNext
            )

            if (state.favourites.isNotEmpty()) {
                DrivingFavouritesStrip(
                    favourites = state.favourites,
                    currentUuid = state.station?.StationUuid,
                    onSelectFavourite = onSelectFavourite
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun DrivingTopBar(
    isFavourite: Boolean,
    hasStation: Boolean,
    onToggleFavourite: () -> Unit,
    onExit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_directions_car_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = stringResource(R.string.action_driving_mode),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(
                onClick = onToggleFavourite,
                enabled = hasStation,
                modifier = Modifier.size(48.dp),
                colors = if (isFavourite) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                }
            ) {
                Icon(
                    painter = painterResource(
                        if (isFavourite) R.drawable.ic_star_24dp else R.drawable.ic_star_border_24dp
                    ),
                    contentDescription = stringResource(
                        if (isFavourite) R.string.detail_unstar else R.string.detail_star
                    )
                )
            }
            FilledTonalButton(
                onClick = onExit,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.driving_mode_exit),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun DrivingHeroCard(
    station: DataRadioStation?,
    trackTitle: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StationArtworkBox(
                url = if (station?.hasIcon() == true) station.IconUrl else null,
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(20.dp)),
                enableReset = true
            )
            Text(
                text = station?.Name ?: stringResource(R.string.driving_mode_no_station),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = trackTitle.ifBlank {
                station?.Country?.trim().orEmpty()
            }
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DrivingTransportRow(
    isPlaying: Boolean,
    hasStation: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onPrev,
            modifier = Modifier
                .weight(SIDE_BUTTON_WEIGHT)
                .height(88.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous_24dp),
                contentDescription = stringResource(R.string.description_btn_skip_to_previous),
                modifier = Modifier.size(36.dp)
            )
        }
        Button(
            onClick = onPlayPause,
            enabled = hasStation,
            modifier = Modifier
                .weight(PLAY_BUTTON_WEIGHT)
                .height(96.dp),
            shape = RoundedCornerShape(28.dp)
        ) {
            Icon(
                painter = painterResource(
                    if (isPlaying) R.drawable.ic_pause_circle else R.drawable.ic_play_circle
                ),
                contentDescription = stringResource(
                    if (isPlaying) R.string.detail_pause else R.string.detail_play
                ),
                modifier = Modifier.size(48.dp)
            )
        }
        FilledTonalButton(
            onClick = onNext,
            modifier = Modifier
                .weight(SIDE_BUTTON_WEIGHT)
                .height(88.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next_24dp),
                contentDescription = stringResource(R.string.description_btn_skip_to_next),
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
private fun DrivingFavouritesStrip(
    favourites: List<DataRadioStation>,
    currentUuid: String?,
    onSelectFavourite: (DataRadioStation) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.driving_mode_favourites),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            items(favourites, key = { it.StationUuid }) { station ->
                val selected = station.StationUuid == currentUuid
                FilledTonalButton(
                    onClick = { onSelectFavourite(station) },
                    modifier = Modifier.height(60.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = if (selected) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    }
                ) {
                    StationArtworkBox(
                        url = if (station.hasIcon()) station.IconUrl else null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        useThumbnail = false,
                        enableReset = true,
                        fallbackBackground = Color.Transparent,
                        fillBounds = true
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = station.Name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
