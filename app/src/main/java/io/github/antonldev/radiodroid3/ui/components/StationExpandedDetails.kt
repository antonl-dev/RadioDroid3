package io.github.antonldev.radiodroid3.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.station.DataRadioStation

private const val MAX_EXPANDED_TAGS = 8
private const val LABEL_WEIGHT = 0.28f
private const val VALUE_WEIGHT = 0.72f
private const val DIVIDER_ALPHA = 0.6f

@Composable
internal fun StationExpandedDetails(
    station: DataRadioStation,
    onOpenWebsite: (() -> Unit)?
) {
    val context = LocalContext.current
    val location = remember(station.country, station.state) {
        listOf(station.country.trim(), station.state.trim())
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
    }
    val streamParts = remember(
        station.stationUuid,
        station.codec,
        station.bitrate,
        station.hls,
        station.working,
        station.deletedOnServer
    ) {
        buildList {
            if (station.bitrate > 0) {
                add(context.getString(R.string.station_detail_bitrate, station.bitrate))
            }
            if (station.codec.isNotBlank() && !station.codec.equals("UNKNOWN", ignoreCase = true)) {
                add(station.codec.trim())
            }
            if (station.hls) add("HLS")
            if (station.deletedOnServer) {
                add(context.getString(R.string.station_detail_deleted_on_server))
            }
            if (!station.working) add(context.getString(R.string.station_detail_broken))
        }.joinToString(" • ")
    }
    val tags = remember(station.tagsAll) {
        station.tagsAll.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_EXPANDED_TAGS)
            .joinToString(", ")
    }
    val language = remember(station.language) { station.language.trim() }
    val website = remember(station.homePageUrl) { station.homePageUrl.trim() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA))
        if (location.isNotEmpty()) {
            StationInfoRow(label = stringResource(R.string.station_info_location), value = location)
        }
        if (language.isNotEmpty()) {
            StationInfoRow(label = stringResource(R.string.station_info_language), value = language)
        }
        if (streamParts.isNotEmpty()) {
            StationInfoRow(label = stringResource(R.string.station_info_stream), value = streamParts)
        }
        if (tags.isNotEmpty()) {
            StationInfoRow(label = stringResource(R.string.station_info_tags), value = tags)
        }
        if (station.clickCount > 0 || station.votes > 0) {
            StationInfoRow(
                label = stringResource(R.string.station_info_stats),
                value = stringResource(R.string.station_info_stats_value, station.clickCount, station.votes)
            )
        }
        if (website.isNotEmpty()) {
            StationInfoRow(
                label = stringResource(R.string.station_info_website),
                value = website,
                isLink = onOpenWebsite != null,
                onClick = onOpenWebsite
            )
        }
    }
}

@Composable
private fun StationInfoRow(
    label: String,
    value: String,
    isLink: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(LABEL_WEIGHT)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (isLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(VALUE_WEIGHT)
        )
    }
}
