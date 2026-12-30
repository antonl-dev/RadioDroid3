package io.github.antonldev.radiodroid3.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.utils.DevicePerformance

@Immutable
data class StationRowListConfig(
    val currentStationUuid: String? = null,
    val favouriteUuids: Set<String> = emptySet(),
    val favouriteIconUrls: Map<String, String> = emptyMap(),
    val shouldLoadIcons: Boolean = true,
    val useCircularIcons: Boolean = false,
    val isLowMemory: Boolean = false,
    val animationsEnabled: Boolean = true
)

val LocalStationRowListConfig = compositionLocalOf<StationRowListConfig?> { null }

/**
 * Collects shared list-level preferences and player/favourite state once per list
 * instead of repeating flow subscriptions and SharedPreferences lookups per row.
 */
@Composable
fun rememberStationRowListConfig(): StationRowListConfig {
    val context = LocalContext.current
    val app = context.applicationContext as? RadioDroidApp
    val favouriteManager = app?.favouriteManager
    val prefs = remember(context) { PreferenceManager.getDefaultSharedPreferences(context.applicationContext) }
    val useCircularIcons = remember(prefs) { prefs.getBoolean("circular_icons", false) }
    val shouldLoadIcons = remember(context) { Utils.shouldLoadIcons(context) }
    val isLowMemory = remember(context) { DevicePerformance.isLowMemoryDevice(context) }
    val animationsEnabled = remember(context) { DevicePerformance.isFadeEnabled(context) }

    val currentStationUuid by PlayerServiceUtil.currentStationUuidFlow.collectAsState()
    val favouriteUuids by favouriteManager?.stationUuidsFlow?.collectAsState()
        ?: remember { mutableStateOf(emptySet()) }
    val favouriteStations by favouriteManager?.stationsFlow?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) }
    val favouriteIconUrls = remember(favouriteStations) {
        buildMap(favouriteStations.size) {
            for (fav in favouriteStations) {
                if (fav.iconUrl.isNotBlank()) {
                    put(fav.stationUuid, fav.iconUrl)
                }
            }
        }
    }

    return remember(
        currentStationUuid,
        favouriteUuids,
        favouriteIconUrls,
        shouldLoadIcons,
        useCircularIcons,
        isLowMemory,
        animationsEnabled
    ) {
        StationRowListConfig(
            currentStationUuid = currentStationUuid,
            favouriteUuids = favouriteUuids,
            favouriteIconUrls = favouriteIconUrls,
            shouldLoadIcons = shouldLoadIcons,
            useCircularIcons = useCircularIcons,
            isLowMemory = isLowMemory,
            animationsEnabled = animationsEnabled
        )
    }
}
