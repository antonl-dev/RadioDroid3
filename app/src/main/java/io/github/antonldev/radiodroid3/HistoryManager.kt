package io.github.antonldev.radiodroid3

import android.content.Context
import io.github.antonldev.radiodroid3.station.DataRadioStation

class HistoryManager(ctx: Context) : StationSaveManager(ctx, PreferencesStationStore(ctx, "history")) {

    override fun add(station: DataRadioStation) {
        val stationFromHistory = getById(station.stationUuid)
        if (stationFromHistory != null) {
            listStations.remove(stationFromHistory)
            listStations.add(0, stationFromHistory)
            save()
            notifyStationsChanged()
            return
        }

        cutList(MAXSIZE - 1)
        super.addFront(station)
    }

    private fun cutList(count: Int) {
        if (listStations.size > count) {
            listStations = listStations.subList(0, count)
        }
    }

    companion object {
        private const val MAXSIZE = 25
    }
}
