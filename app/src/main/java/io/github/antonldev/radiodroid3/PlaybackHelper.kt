package io.github.antonldev.radiodroid3

import android.content.Context
import androidx.fragment.app.FragmentManager
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.players.PlayStationTask
import io.github.antonldev.radiodroid3.players.selector.PlayerSelectorDialog
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.service.ConnectivityChecker
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation

/**
 * Coordinates station playback routing (in-app, Cast, MPD, external) and metered-connection warnings.
 */
object PlaybackHelper {
    @JvmStatic
    fun getCurrentOrLastStation(ctx: Context): DataRadioStation? {
        var station = PlayerServiceUtil.getCurrentStation()
        if (station == null) {
            val radioDroidApp = ctx.applicationContext as RadioDroidApp
            station = radioDroidApp.historyManager.getFirst()
        }
        return station
    }

    @JvmStatic
    fun showMpdServersDialog(
        radioDroidApp: RadioDroidApp,
        fragmentManager: FragmentManager,
        station: DataRadioStation?
    ) {
        val oldFragment = fragmentManager.findFragmentByTag(PlayerSelectorDialog.FRAGMENT_TAG)
        if (oldFragment != null && oldFragment.isVisible) {
            return
        }

        if (station != null) {
            val playerSelectorDialogFragment =
                PlayerSelectorDialog(radioDroidApp.mpdClient, station)
            playerSelectorDialogFragment.show(fragmentManager, PlayerSelectorDialog.FRAGMENT_TAG)
        }
    }

    @JvmStatic
    fun showPlaySelection(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        fragmentManager: FragmentManager
    ) {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp)
        val externalAvailable = sharedPref.getBoolean("play_external", false)
        val castHandler = radioDroidApp.castHandler
        val castAvailable = castHandler.isCastSessionAvailable
        val mpdAvailable = radioDroidApp.mpdClient.isMpdEnabled

        if (castAvailable && !externalAvailable && !mpdAvailable) {
            PlayStationTask(
                station,
                radioDroidApp.applicationContext,
                { url -> castHandler.playRemote(station.name, url, station.iconUrl) },
                null
            ).execute()
        } else if (externalAvailable || mpdAvailable) {
            showMpdServersDialog(radioDroidApp, fragmentManager, station)
        } else {
            playAndWarnIfMetered(radioDroidApp, station, PlayerType.RADIODROID) {
                play(radioDroidApp, station)
            }
        }
    }

    @JvmStatic
    fun playAndWarnIfMetered(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        playerType: PlayerType,
        playFunc: Runnable
    ) {
        playAndWarnIfMetered(radioDroidApp, station, playerType, playFunc) { station1, playerType1 ->
            PlayerServiceUtil.setStation(station1)
            PlayerServiceUtil.warnAboutMeteredConnection(playerType1)
        }
    }

    @JvmStatic
    fun playAndWarnIfMetered(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        playerType: PlayerType,
        playFunc: Runnable,
        warningCallback: Utils.MeteredWarningCallback
    ) {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp)
        val warnOnMetered = sharedPref.getBoolean("warn_no_wifi", false)

        val isMetered = ConnectivityChecker.getCurrentConnectionType(radioDroidApp) ==
            ConnectivityChecker.ConnectionType.METERED
        if (warnOnMetered && isMetered) {
            warningCallback.warn(station, playerType)
        } else {
            playFunc.run()
        }
    }

    @JvmStatic
    fun play(station: DataRadioStation) {
        PlayerServiceUtil.play(station)
    }

    @JvmStatic
    fun play(@Suppress("UNUSED_PARAMETER") radioDroidApp: RadioDroidApp, station: DataRadioStation) {
        PlayerServiceUtil.play(station)
    }
}
