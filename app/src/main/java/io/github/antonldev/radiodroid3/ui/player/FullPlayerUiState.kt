package io.github.antonldev.radiodroid3.ui.player

import io.github.antonldev.radiodroid3.history.TrackHistoryEntry
import io.github.antonldev.radiodroid3.recording.DataRecording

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
