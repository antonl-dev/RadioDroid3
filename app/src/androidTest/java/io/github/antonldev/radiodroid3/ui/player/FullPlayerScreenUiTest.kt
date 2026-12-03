package io.github.antonldev.radiodroid3.ui.player

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.antonldev.radiodroid3.history.TrackHistoryEntry
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import org.junit.Rule
import org.junit.Test

class FullPlayerScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fullPlayer_switchesBetweenTopAndBottomTabs() {
        val state = FullPlayerUiState(
            currentStationUuid = "uuid-1",
            title = "SomaFM Groove Salad",
            stationDescription = "Ambient/downtempo beats",
            countryCode = "US",
            tags = listOf("ambient", "chill"),
            timePlayed = "01:23",
            networkUsage = "1.2 MB (128 kbps)",
            timeCached = "00:15",
            isPlaying = true,
            historyEntries = listOf(
                TrackHistoryEntry().apply {
                    stationUuid = "uuid-1"
                    artist = "DJ Maretimo"
                    track = "Texmex 3.0"
                }
            )
        )

        composeRule.setContent {
            RadioDroidTheme(darkTheme = false, dynamicColor = false) {
                FullPlayerScreen(
                    state = state,
                    scrollState = rememberScrollState(),
                    requestedBottomTab = 0,
                    onPlayPause = {},
                    onPrev = {},
                    onNext = {},
                    onRewind = {},
                    onRecord = {},
                    onToggleFavourite = {},
                    onOpenRecording = {}
                )
            }
        }

        composeRule.onNodeWithText("SomaFM Groove Salad").assertIsDisplayed()
        composeRule.onNodeWithText("Texmex 3.0").assertIsDisplayed()

        // Switch top tab from Album art -> Info
        composeRule.onNodeWithText("Info").performClick()
        composeRule.onNodeWithText("Ambient/downtempo beats").assertIsDisplayed()

        // Switch bottom tab from Track history -> Recordings
        composeRule.onNodeWithText("Recordings").performClick()
        composeRule.onNodeWithText("No recordings yet").assertIsDisplayed()
    }
}
