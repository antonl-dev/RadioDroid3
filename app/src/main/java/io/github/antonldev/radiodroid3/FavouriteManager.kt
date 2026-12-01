package io.github.antonldev.radiodroid3

import android.annotation.TargetApi
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Build
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import io.github.antonldev.radiodroid3.station.DataRadioStation
import kotlin.math.min

class FavouriteManager(ctx: Context) : StationSaveManager(ctx) {

    init {
        setStationStatusListener { station, _ ->
            val local = Intent().apply {
                action = DataRadioStation.RADIO_STATION_LOCAL_INFO_CHAGED
                putExtra(DataRadioStation.RADIO_STATION_UUID, station.StationUuid)
            }
            LocalBroadcastManager.getInstance(ctx).sendBroadcast(local)
        }
    }

    override fun getSaveId(): String = "favourites"

    override fun add(station: DataRadioStation) {
        if (!has(station.StationUuid)) {
            super.add(station)
        }
    }

    override fun restore(station: DataRadioStation, pos: Int) {
        if (!has(station.StationUuid)) {
            super.restore(station, pos)
        }
    }

    override fun Load() {
        super.Load()
        updateShortcuts()
    }

    override fun Save() {
        super.Save()
        updateShortcuts()
    }

    fun updateShortcuts() {
        if (Build.VERSION.SDK_INT >= 25 && !BuildConfig.IS_TESTING) {
            val number = min(listStations.size, ActivityMain.MAX_DYNAMIC_LAUNCHER_SHORTCUTS)
            val setDynamicAppLauncherShortcuts = SetDynamicAppLauncherShortcuts(number)
            for (i in 0 until number) {
                listStations[i].prepareShortcut(context, setDynamicAppLauncherShortcuts)
            }
        }
    }

    @TargetApi(25)
    inner class SetDynamicAppLauncherShortcuts(private val expectedNumber: Int) : DataRadioStation.ShortcutReadyListener {
        private val shortcuts = ArrayList<ShortcutInfo>(expectedNumber)

        override fun onShortcutReadyListener(shortcut: ShortcutInfo) {
            shortcuts.add(shortcut)
            if (shortcuts.size >= expectedNumber) {
                val shortcutManager = context.applicationContext.getSystemService(ShortcutManager::class.java)
                shortcutManager?.removeAllDynamicShortcuts()
                shortcutManager?.dynamicShortcuts = shortcuts
            }
        }
    }
}
