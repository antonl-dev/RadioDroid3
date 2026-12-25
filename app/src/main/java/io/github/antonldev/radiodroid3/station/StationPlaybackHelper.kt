package io.github.antonldev.radiodroid3.station

import android.content.Context
import android.widget.Toast
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.service.ConnectivityChecker

internal sealed class StationGroupClickAction {
    data class Play(val station: DataRadioStation, val pos: Int) : StationGroupClickAction()
    data class PromptHighBitrate(val prompt: FragmentStations.HighBitratePrompt) : StationGroupClickAction()
}

internal object StationPlaybackHelper {
    const val PREF_DATA_SAVER_WARN_HIGH_BITRATE = "data_saver_warn_high_bitrate"
    private const val DEFAULT_MAX_BITRATE_KBPS = 128
    private const val SECONDS_PER_HOUR = 3600
    private const val BITS_PER_BYTE = 8
    private const val KILOBITS_PER_MEGABIT = 1024

    fun resolveGroupClick(
        context: Context,
        group: StationGroup,
        pos: Int
    ): StationGroupClickAction {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val saveData = prefs.getBoolean("data_saver_auto_bitrate", true)
        val isRestricted = ConnectivityChecker.isDataSaverActive(context) ||
            ConnectivityChecker.getCurrentConnectionType(context) == ConnectivityChecker.ConnectionType.METERED

        val maxBitrate = prefs.getString("data_saver_max_bitrate", DEFAULT_MAX_BITRATE_KBPS.toString())
            ?.toIntOrNull() ?: DEFAULT_MAX_BITRATE_KBPS
        val lowerVariant = if (saveData && isRestricted && group.primary.Bitrate !in 1..maxBitrate) {
            StationAggregator.selectVariantForLimit(group.variants, maxBitrate)
        } else {
            null
        }

        return when {
            !saveData || !isRestricted || group.primary.Bitrate in 1..maxBitrate ->
                StationGroupClickAction.Play(group.primary, pos)
            lowerVariant != null -> {
                Toast.makeText(
                    context,
                    "Data Saver: switched to ${lowerVariant.Bitrate} kbps",
                    Toast.LENGTH_SHORT
                ).show()
                StationGroupClickAction.Play(lowerVariant, pos)
            }
            group.primary.Bitrate > maxBitrate &&
                prefs.getBoolean(PREF_DATA_SAVER_WARN_HIGH_BITRATE, true) -> {
                val mbPerHour = (group.primary.Bitrate * SECONDS_PER_HOUR) / BITS_PER_BYTE / KILOBITS_PER_MEGABIT
                StationGroupClickAction.PromptHighBitrate(
                    FragmentStations.HighBitratePrompt(group.primary, pos, mbPerHour)
                )
            }
            else -> StationGroupClickAction.Play(group.primary, pos)
        }
    }
}
