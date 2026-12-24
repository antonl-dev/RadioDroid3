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

    fun resolveGroupClick(
        context: Context,
        group: StationGroup,
        pos: Int
    ): StationGroupClickAction {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val saveData = prefs.getBoolean("data_saver_auto_bitrate", true)
        val isRestricted = ConnectivityChecker.isDataSaverActive(context) ||
            ConnectivityChecker.getCurrentConnectionType(context) == ConnectivityChecker.ConnectionType.METERED

        if (!saveData || !isRestricted) {
            return StationGroupClickAction.Play(group.primary, pos)
        }

        val maxBitrate = prefs.getString("data_saver_max_bitrate", "128")?.toIntOrNull() ?: 128
        if (group.primary.Bitrate in 1..maxBitrate) {
            return StationGroupClickAction.Play(group.primary, pos)
        }

        val lowerVariant = StationAggregator.selectVariantForLimit(group.variants, maxBitrate)
        return if (lowerVariant != null) {
            Toast.makeText(
                context,
                "Data Saver: switched to ${lowerVariant.Bitrate} kbps",
                Toast.LENGTH_SHORT
            ).show()
            StationGroupClickAction.Play(lowerVariant, pos)
        } else if (group.primary.Bitrate > maxBitrate &&
            prefs.getBoolean(PREF_DATA_SAVER_WARN_HIGH_BITRATE, true)
        ) {
            val mbPerHour = (group.primary.Bitrate * 3600) / 8 / 1024
            StationGroupClickAction.PromptHighBitrate(
                FragmentStations.HighBitratePrompt(group.primary, pos, mbPerHour)
            )
        } else {
            StationGroupClickAction.Play(group.primary, pos)
        }
    }
}
