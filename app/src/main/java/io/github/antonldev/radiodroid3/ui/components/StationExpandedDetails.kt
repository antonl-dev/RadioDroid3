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
    val location = remember(station.Country, station.State) {
        listOf(station.Country.trim(), station.State.trim())
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
    }
    val streamParts = remember(
        station.StationUuid,
        station.Codec,
        station.Bitrate,
        station.Hls,
        station.Working,
        station.DeletedOnServer
    ) {
        buildList {
            if (station.Bitrate > 0) {
                add(context.getString(R.string.station_detail_bitrate, station.Bitrate))
            }
            if (station.Codec.isNotBlank() && !station.Codec.equals("UNKNOWN", ignoreCase = true)) {
                add(station.Codec.trim())
            }
            if (station.Hls) add("HLS")
            if (station.DeletedOnServer) {
                add(context.getString(R.string.station_detail_deleted_on_server))
            }
            if (!station.Working) add(context.getString(R.string.station_detail_broken))
        }.joinToString(" • ")
    }
    val tags = remember(station.TagsAll) {
        station.TagsAll.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_EXPANDED_TAGS)
            .joinToString(", ")
    }
    val language = remember(station.Language) { station.Language.trim() }
    val website = remember(station.HomePageUrl) { station.HomePageUrl.trim() }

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
        if (station.ClickCount > 0 || station.Votes > 0) {
            StationInfoRow(
                label = stringResource(R.string.station_info_stats),
                value = stringResource(R.string.station_info_stats_value, station.ClickCount, station.Votes)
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
