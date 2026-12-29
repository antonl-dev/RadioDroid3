package io.github.antonldev.radiodroid3

import android.annotation.TargetApi
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Build
import io.github.antonldev.radiodroid3.station.DataRadioStation
import kotlin.math.min

class FavouriteManager(
    ctx: Context,
    store: StationStore = PreferencesStationStore(ctx, "favourites")
) : StationSaveManager(ctx, store) {

    override fun add(station: DataRadioStation) {
        if (!has(station.stationUuid)) {
            super.add(station)
        }
    }

    override fun addMultiple(stations: List<DataRadioStation>) {
        val seen = HashSet<String>()
        val unique = stations.filter { station ->
            val uuid = station.stationUuid
            uuid.isBlank() || (!has(uuid) && seen.add(uuid))
        }
        if (unique.isNotEmpty()) {
            super.addMultiple(unique)
        }
    }

    override fun restore(station: DataRadioStation, pos: Int) {
        if (!has(station.stationUuid)) {
            super.restore(station, pos)
        }
    }

    override fun load() {
        super.load()
        val seen = HashSet<String>()
        val before = listStations.size
        listStations.removeAll { station ->
            val uuid = station.stationUuid
            uuid.isNotBlank() && !seen.add(uuid)
        }
        if (listStations.size != before) {
            save()
            notifyStationsChanged()
        }
        updateShortcuts()
    }

    override fun save() {
        super.save()
        updateShortcuts()
    }

    fun updateShortcuts() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1 && !BuildConfig.IS_TESTING) {
            val number = min(listStations.size, ActivityMain.MAX_DYNAMIC_LAUNCHER_SHORTCUTS)
            val setDynamicAppLauncherShortcuts = SetDynamicAppLauncherShortcuts(number)
            for (i in 0 until number) {
                listStations[i].prepareShortcut(context, setDynamicAppLauncherShortcuts)
            }
        }
    }

    @TargetApi(25)
    inner class SetDynamicAppLauncherShortcuts(
        private val expectedNumber: Int
    ) : DataRadioStation.ShortcutReadyListener {
        private val shortcuts = ArrayList<ShortcutInfo>(expectedNumber)

        override fun onShortcutReadyListener(shortcutInfo: ShortcutInfo) {
            shortcuts.add(shortcutInfo)
            if (shortcuts.size >= expectedNumber) {
                val shortcutManager = context.applicationContext.getSystemService(ShortcutManager::class.java)
                shortcutManager?.removeAllDynamicShortcuts()
                shortcutManager?.dynamicShortcuts = shortcuts
            }
        }
    }
}
