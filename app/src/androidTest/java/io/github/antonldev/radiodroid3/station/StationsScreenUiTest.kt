package io.github.antonldev.radiodroid3.station

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StationsScreenUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleStation(
        uuid: String,
        name: String,
        bitrate: Int,
        codec: String,
        tags: String,
        url: String
    ) = DataRadioStation().apply {
        this.stationUuid = uuid
        this.name = name
        this.bitrate = bitrate
        this.codec = codec
        this.countryCode = "US"
        this.tagsAll = tags
        this.streamUrl = url
        this.working = true
    }

    @Test
    fun stationsScreen_filtersByGenreAndOpens2xVariantMenu() {
        val jazzPrimary = sampleStation(
            uuid = "1",
            name = "Jazz 24",
            bitrate = 320,
            codec = "MP3",
            tags = "jazz",
            url = "https://example.com/jazz320.mp3"
        )
        val jazzAlt = sampleStation(
            uuid = "2",
            name = "Jazz 24 128k",
            bitrate = 128,
            codec = "AAC",
            tags = "jazz",
            url = "https://example.com/jazz128.aac"
        )
        val rockStation = sampleStation(
            uuid = "3",
            name = "Classic Rock FM",
            bitrate = 192,
            codec = "MP3",
            tags = "rock",
            url = "https://example.com/rock.mp3"
        )

        var selectedVariantUuid: String? = null

        composeRule.setContent {
            var query by remember { mutableStateOf("") }
            RadioDroidTheme(darkTheme = false, dynamicColor = false) {
                StationsScreen(
                    stations = listOf(jazzPrimary, jazzAlt, rockStation),
                    isRefreshing = false,
                    hasError = false,
                    highBitratePrompt = null,
                    searchEnabled = true,
                    searchQuery = query,
                    hasSearched = true,
                    focusSearchRequest = 0,
                    onSearchQueryChange = { query = it },
                    onSearchSubmit = {},
                    onDismissHighBitrate = {},
                    onConfirmHighBitrate = { _, _ -> },
                    onRefresh = {},
                    onRetry = {},
                    onGroupClick = { _, _ -> },
                    onStationClick = { station, _ -> selectedVariantUuid = station.stationUuid }
                )
            }
        }

        composeRule.onNodeWithText("Jazz 24").assertIsDisplayed()
        composeRule.onNodeWithText("Classic Rock FM").assertIsDisplayed()

        // Filter by genre "jazz" -> "Classic Rock FM" disappears
        composeRule.onNodeWithText("Genre").performClick()
        composeRule.onNodeWithText("jazz").performClick()
        composeRule.onNodeWithText("Classic Rock FM").assertDoesNotExist()

        // Tap 2× badge and pick the 128 kbps AAC variant
        composeRule.onNodeWithText("2×").performClick()
        composeRule.onNodeWithText("128 kbps • AAC").performClick()
        assertEquals("2", selectedVariantUuid)

        // Type into the search bar
        composeRule.onNodeWithText("Search").performTextInput("Groove")
        composeRule.onNodeWithText("Groove").assertIsDisplayed()
    }
}
