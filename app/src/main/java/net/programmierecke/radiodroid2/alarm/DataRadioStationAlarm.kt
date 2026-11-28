package net.programmierecke.radiodroid2.alarm

import net.programmierecke.radiodroid2.station.DataRadioStation

class DataRadioStationAlarm {
    @JvmField var station: DataRadioStation? = null
    @JvmField var id: Int = 0
    @JvmField var hour: Int = 0
    @JvmField var minute: Int = 0
    @JvmField var repeating: Boolean = false
    @JvmField var weekDays: ArrayList<Int>? = null
    @JvmField var enabled: Boolean = false
}
