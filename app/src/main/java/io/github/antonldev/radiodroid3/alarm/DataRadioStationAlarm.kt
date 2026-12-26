package io.github.antonldev.radiodroid3.alarm

import io.github.antonldev.radiodroid3.station.DataRadioStation

class DataRadioStationAlarm {
    @JvmField var station: DataRadioStation? = null
    @JvmField var id: Int = 0
    @JvmField var hour: Int = 0
    @JvmField var minute: Int = 0
    @JvmField var repeating: Boolean = false
    @JvmField var weekDays: ArrayList<Int>? = null
    @JvmField var enabled: Boolean = false

    /** Returns a shallow copy with a cloned [weekDays] list so StateFlow detects updates. */
    fun copy(): DataRadioStationAlarm = DataRadioStationAlarm().also { copy ->
        copy.station = station
        copy.id = id
        copy.hour = hour
        copy.minute = minute
        copy.repeating = repeating
        copy.weekDays = weekDays?.let { ArrayList(it) }
        copy.enabled = enabled
    }
}
